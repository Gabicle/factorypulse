param(
    [Parameter(Mandatory)][string]$OutputDirectory,
    [switch]$Profile
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$destination = [IO.Path]::GetFullPath($OutputDirectory)
if ($destination.StartsWith("$root\", [StringComparison]::OrdinalIgnoreCase) -or $destination -eq $root) {
    throw 'Choose an artifact directory outside the repository'
}
if (Test-Path -LiteralPath $destination) {
    throw 'Choose a new artifact directory'
}
New-Item -ItemType Directory -Path $destination | Out-Null
$ErrorActionPreference = 'Continue'
$version = (& java -version 2>&1) -join "`n"
$ErrorActionPreference = 'Stop'
if ($version -notmatch 'version "21\.') {
    throw 'Java 21 is required'
}
foreach ($option in @($env:JAVA_TOOL_OPTIONS, $env:JDK_JAVA_OPTIONS, $env:_JAVA_OPTIONS)) {
    if ($option -match 'TieredStopAtLevel') {
        throw 'Remove TieredStopAtLevel from the Java environment before benchmarking'
    }
}
Push-Location $root
try {
    $metadata = [ordered]@{
        revision = (git rev-parse HEAD)
        trackedChanges = @(git status --porcelain --untracked-files=no)
        java = $version
        os = [Environment]::OSVersion.VersionString
        logicalProcessors = [Environment]::ProcessorCount
        profile = [bool]$Profile
        forkHeap = @('-Xms256m', '-Xmx512m')
        startedUtc = [DateTime]::UtcNow.ToString('o')
    }
    $metadata | ConvertTo-Json | Set-Content -LiteralPath "$destination/environment.json"

    & .\mvnw.cmd -B -Pjmh test-compile dependency:build-classpath "-Dmdep.outputFile=$destination/classpath.txt" '-Dmdep.includeScope=test'
    if ($LASTEXITCODE) { throw 'Benchmark compilation failed' }
    $cp = "$root/target/classes;$root/target/test-classes;$((Get-Content -Raw -LiteralPath "$destination/classpath.txt").Trim())"
    $arguments = @('ProductionRiskBenchmark', '-rf', 'json', '-rff', 'risk.json', '-prof', 'gc')
    if ($Profile) {
        $jvmOptions = '-Xms256m -Xmx512m -XX:StartFlightRecording=settings=profile,filename=risk.jfr,dumponexit=true -Xlog:gc*:file=gc.log:time,level,tags'
        $arguments += @('-p', 'demandShape=shared', '-p', 'orderCount=300', '-f', '1', '-jvmArgsAppend', $jvmOptions)
    }
    Push-Location $destination
    try {
        & java -cp $cp org.openjdk.jmh.Main @arguments
        if ($LASTEXITCODE) { throw 'JMH failed' }
        $results = Get-Content -Raw -LiteralPath risk.json | ConvertFrom-Json
        if (!$results.Count) { throw 'JMH did not produce any results' }
        foreach ($result in $results) {
            $heap = @($result.jvmArgs | Where-Object { $_ -match '^-Xm[sx]' })
            if (($heap -join ' ') -ne ($metadata.forkHeap -join ' ')) {
                throw "Unexpected JMH fork heap for $($result.benchmark)"
            }
        }
        if ($Profile) {
            & jfr summary risk.jfr | Set-Content -LiteralPath jfr-summary.txt
            if ($LASTEXITCODE) { throw 'JFR summary failed' }
            & jfr print --json --events jdk.ExecutionSample,jdk.ObjectAllocationSample,jdk.JavaMonitorEnter,jdk.ThreadPark,jdk.CPULoad,jdk.GCHeapSummary,jdk.GCPhasePause risk.jfr |
                Set-Content -LiteralPath jfr-events.json
            if ($LASTEXITCODE) { throw 'JFR event extraction failed' }
        }
    } finally {
        Pop-Location
    }
} finally {
    Pop-Location
}
