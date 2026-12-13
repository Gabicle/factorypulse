param(
    [Parameter(Mandatory)][string]$OutputDirectory,
    [ValidateRange(1,100000)][int]$Records = 200,
    [ValidateRange(1,100)][int]$Delta = 10,
    [ValidateRange(1,20)][int]$Warmups = 2,
    [ValidateRange(2,20)][int]$Trials = 4,
    [ValidateSet('full','incremental')][string]$Mode = 'full',
    [ValidateRange(1,12)][int]$Partitions = 3,
    [ValidateRange(1,4)][int]$Concurrency = 1,
    [switch]$Profile
)
$ErrorActionPreference = 'Continue'
if ($Delta -gt $Records -or $Concurrency -gt $Partitions) {
    throw 'Delta must not exceed the record count and concurrency must not exceed partitions'
}
$root = Split-Path -Parent $PSScriptRoot
$work = [IO.Path]::GetFullPath($OutputDirectory)
if ($work.StartsWith("$root\", [StringComparison]::OrdinalIgnoreCase) -or $work -eq $root -or (Test-Path -LiteralPath $work)) {
    throw 'Use a new artifact directory outside the repository'
}
if (!(Test-Path -LiteralPath "$root/target/factorypulse-0.0.1-SNAPSHOT.jar")) {
    throw 'Package the application before starting the benchmark'
}
New-Item -ItemType Directory -Path $work | Out-Null
[IO.File]::WriteAllText("$work/.env", "# Benchmark credentials come from the isolated process environment.`n")
$project = 'fpwalk' + [guid]::NewGuid().ToString('N').Substring(0,8)

function New-LoopbackPort {
    $tcp = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, 0)
    $tcp.Start()
    try { return $tcp.LocalEndpoint.Port } finally { $tcp.Stop() }
}

$dbPort = New-LoopbackPort
$qualityPort = New-LoopbackPort
$brokerPort = New-LoopbackPort
$appPort = New-LoopbackPort
$simulatorPort = New-LoopbackPort
# Capture process settings before configuring the isolated services.
$originalEnvironment = @{}
foreach ($name in @(
    'POSTGRES_DB',
    'POSTGRES_USER',
    'POSTGRES_PASSWORD',
    'QUALITY_ADMIN_PASSWORD',
    'QUALITY_READER_PASSWORD',
    'SPRING_DATASOURCE_URL',
    'SPRING_DATASOURCE_USERNAME',
    'SPRING_DATASOURCE_PASSWORD',
    'FACTORYPULSE_QUALITY_DATASOURCE_JDBCURL',
    'FACTORYPULSE_QUALITY_DATASOURCE_PASSWORD',
    'FACTORYPULSE_MANUFACTURING_BASE_URL',
    'FACTORYPULSE_PROCUREMENT_SUPPLIER_KAFKA_ENABLED',
    'SPRING_KAFKA_BOOTSTRAP_SERVERS',
    'SERVER_PORT',
    'FACTORYPULSE_PROCUREMENT_SUPPLIER_KAFKA_PARTITIONS',
    'FACTORYPULSE_PROCUREMENT_SUPPLIER_KAFKA_CONCURRENCY',
    'MANUFACTURING_SYNC_MODE',
    'MANUFACTURING_PAGE_SIZE',
    'MANUFACTURING_SYNC_ENABLED',
    'MANUFACTURING_SOURCE_KEY',
    'FACTORYPULSE_RISK_REFRESH_ENABLED',
    'FACTORYPULSE_RISK_KAFKA_ENABLED'
)) {
    $originalEnvironment[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
}
try {
$env:POSTGRES_DB = 'factorypulse'
$env:POSTGRES_USER = 'factorypulse'
$env:POSTGRES_PASSWORD = [guid]::NewGuid().ToString('N')
$env:QUALITY_ADMIN_PASSWORD = [guid]::NewGuid().ToString('N')
$env:QUALITY_READER_PASSWORD = [guid]::NewGuid().ToString('N')
$env:SPRING_DATASOURCE_URL = "jdbc:postgresql://127.0.0.1:${dbPort}/factorypulse"
$env:SPRING_DATASOURCE_USERNAME = $env:POSTGRES_USER
$env:SPRING_DATASOURCE_PASSWORD = $env:POSTGRES_PASSWORD
$env:FACTORYPULSE_QUALITY_DATASOURCE_JDBCURL = "jdbc:postgresql://127.0.0.1:${qualityPort}/quality_source"
$env:FACTORYPULSE_QUALITY_DATASOURCE_PASSWORD = $env:QUALITY_READER_PASSWORD
$env:FACTORYPULSE_MANUFACTURING_BASE_URL = "http://127.0.0.1:$simulatorPort"
$env:FACTORYPULSE_PROCUREMENT_SUPPLIER_KAFKA_ENABLED = 'true'

$env:SPRING_KAFKA_BOOTSTRAP_SERVERS = "127.0.0.1:$brokerPort"
$env:SERVER_PORT = $appPort
$env:FACTORYPULSE_PROCUREMENT_SUPPLIER_KAFKA_PARTITIONS = $Partitions
$env:FACTORYPULSE_PROCUREMENT_SUPPLIER_KAFKA_CONCURRENCY = $Concurrency
$env:MANUFACTURING_SYNC_MODE = $Mode
$env:MANUFACTURING_PAGE_SIZE = '100'
$env:MANUFACTURING_SYNC_ENABLED = 'false'
$env:MANUFACTURING_SOURCE_KEY = 'performance-mes'
$env:FACTORYPULSE_RISK_REFRESH_ENABLED = 'false'
$env:FACTORYPULSE_RISK_KAFKA_ENABLED = 'false'

@"
services:
  postgres:
    ports: !override ["127.0.0.1:${dbPort}:5432"]
  quality-postgres:
    ports: !override ["127.0.0.1:${qualityPort}:5432"]
  kafka:
    ports: !override ["127.0.0.1:${brokerPort}:9092"]
    environment:
      KAFKA_ADVERTISED_LISTENERS: HOST://127.0.0.1:${brokerPort},INTERNAL://kafka:19092
"@ | Set-Content "$work/ports.yaml"

function Invoke-DemoCompose {
    & docker compose -p $project -f "$root/compose.yaml" -f "$work/ports.yaml" @args
    if ($LASTEXITCODE) { throw "Compose command failed for project $project" }
}
function Read-DemoDatabase([string]$sql) {
    Invoke-DemoCompose exec -T postgres psql -v ON_ERROR_STOP=1 -At -U factorypulse -d factorypulse -c $sql
}
function Wait-DemoCondition([scriptblock]$condition, [string]$message) {
    $deadline = (Get-Date).AddSeconds(65)
    do {
        if (& $condition) { return }
        Start-Sleep -Milliseconds 500
    } while ((Get-Date) -lt $deadline)
    throw $message
}
Write-Output "Isolated project $project, artifacts $work"
python "$root/simulator/generate_factorypulse_data.py" "$work/data" --count $Records --seed 42 --invalid-every 0 --start ([DateTime]::UtcNow.AddDays(10).ToString('yyyy-MM-dd'))
if ($LASTEXITCODE) { exit $LASTEXITCODE }

# Use the shipped HTTP simulator with an isolated port.
$simulatorSource = Get-Content "$root/simulator/ManufacturingSimulator.java" -Raw
$simulatorSource = $simulatorSource.Replace('8081', [string]$simulatorPort)
$simulatorSource | Set-Content "$work/ManufacturingSimulator.java"
$orders = @(Get-Content "$work/data/production-orders.json" -Raw | ConvertFrom-Json)
New-Item -ItemType Directory "$work/data/changes" | Out-Null
if ($Mode -eq 'incremental') {
    for ($index = 0; $index -lt $Records; $index++) {
        $orders[$index] | ConvertTo-Json -Compress | Set-Content -LiteralPath "$work/data/changes/$($index+1).json"
    }
}
$samples = [Collections.Generic.List[object]]::new()
$javaVersion = ((java -version 2>&1) -join "`n")
if ($javaVersion -notmatch 'version "21\.') { throw 'Java 21 is required' }
foreach ($option in @($env:JAVA_TOOL_OPTIONS, $env:JDK_JAVA_OPTIONS, $env:_JAVA_OPTIONS)) {
    if ($option -match 'TieredStopAtLevel') { throw 'Remove TieredStopAtLevel before benchmarking' }
}
$runtime = [ordered]@{
    revision = (git -C $root rev-parse HEAD)
    mode = $Mode
    records = $Records
    delta = $Delta
    seed = 42
    partitions = $Partitions
    concurrency = $Concurrency
    warmups = $Warmups
    trials = $Trials
    project = $project
    java = $javaVersion
}
$runtime | ConvertTo-Json | Set-Content -LiteralPath "$work/environment.json"
$sim = $null
$app = $null
try {
    Invoke-DemoCompose up -d --wait --wait-timeout 120
    $sim = Start-Process java -ArgumentList @('--add-modules','jdk.httpserver',"`"$work/ManufacturingSimulator.java`"","`"$work/data/production-orders.json`"") -WindowStyle Hidden -PassThru -RedirectStandardOutput "$work/simulator.log" -RedirectStandardError "$work/simulator-error.log"
    $javaArgs = @('-Xms256m', '-Xmx768m')
    if ($Profile) {
        $javaArgs += '-XX:StartFlightRecording=settings=profile,filename=application.jfr,dumponexit=true'
        $javaArgs += '-Xlog:gc*:file=gc.log:time,level,tags'
    }
    $javaArgs += @('-jar',"`"$root/target/factorypulse-0.0.1-SNAPSHOT.jar`"",
        '--spring.profiles.active=local,observability')
    $app = Start-Process java -ArgumentList $javaArgs -WorkingDirectory $work -WindowStyle Hidden -PassThru -RedirectStandardOutput "$work/app.log" -RedirectStandardError "$work/app-error.log"
    $api = "http://127.0.0.1:$appPort"
    Wait-DemoCondition {
        if ($app.HasExited -or $sim.HasExited) { throw "Application or simulator exited. See $work" }
        try {
            $null = Invoke-RestMethod "$api/api/production/risks" -TimeoutSec 3
            $null = Invoke-RestMethod "http://127.0.0.1:$simulatorPort/api/production-orders" -TimeoutSec 3
            return $true
        } catch { return $false }
    } 'Application or simulator did not start'
    & jcmd $app.Id VM.flags | Set-Content -LiteralPath "$work/jvm-flags.txt"
    $pages = if ($Mode -eq 'incremental') { [int][Math]::Ceiling($Records / 100.0) } else { 1 }
    for ($page = 0; $page -lt $pages; $page++) {
        $null = Invoke-RestMethod -Method Post "$api/api/manufacturing/synchronize"
    }
    $stock = Invoke-RestMethod -Method Post "$api/api/inventory/import" -ContentType 'text/csv' -InFile "$work/data/inventory.csv"
    $purchases = Invoke-RestMethod -Method Post "$api/api/procurement/import" -ContentType 'text/csv' -InFile "$work/data/purchase-orders.csv"
    if ($stock.applied -ne $Records -or $purchases.applied -ne $Records) { throw 'Fixture imports incomplete' }
    Get-Content "$work/data/bills-of-materials.jsonl" | ForEach-Object {
        $bill = $_ | ConvertFrom-Json
        $lines = ConvertTo-Json -InputObject $bill.lines -Compress
        $null = Invoke-RestMethod -Method Put "$api/api/production/bills-of-materials/$($bill.productId)" -ContentType 'application/json' -Body $lines
    }
    $sequence = $Records
    $supplierExpected = 0
    for ($trial = 1; $trial -le $Warmups + $Trials; $trial++) {
        for ($index = 0; $index -lt $Delta; $index++) {
            $orders[$index].revision++
            $orders[$index].units++
            $sequence++
            if ($Mode -eq 'incremental') {
                $orders[$index] | ConvertTo-Json -Compress | Set-Content -LiteralPath "$work/data/changes/$sequence.json"
            }
        }
        if ($Mode -eq 'full') {
            ConvertTo-Json -InputObject $orders -Compress | Set-Content -LiteralPath "$work/data/production-orders.json"
        }

        $timer = [Diagnostics.Stopwatch]::StartNew()
        $ingestion = Invoke-RestMethod -Method Post "$api/api/manufacturing/synchronize"
        $ingestTime = $timer.Elapsed.TotalMilliseconds
        if ($ingestion.applied -ne $Delta -or $ingestion.invalid -ne 0) { throw 'Ingestion result differs from the intended delta' }

        $timer.Restart()
        $risk = Invoke-RestMethod -Method Post "$api/api/production/risks/refresh"
        $riskTime = $timer.Elapsed.TotalMilliseconds
        if (@($risk).Count -ne $Records) { throw 'Assessment coverage differs from the fixture' }

        $messages = Get-Content "$work/data/supplier-events.tsv" | ForEach-Object -Begin { $eventIndex = 0; $seen = [Collections.Generic.HashSet[string]]::new() } -Process {
            $eventIndex++
            $parts = $_ -split "`t", 2
            if (!$seen.Add($parts[0])) { return }
            $event = $parts[1] | ConvertFrom-Json
            $event.event_id = '{0:x8}-0000-4000-8000-{1:x12}' -f $trial,$eventIndex
            $event.supplier_revision = $trial
            $parts[0] + "`t" + ($event | ConvertTo-Json -Compress)
        }
        $timer.Restart()
        $messages |
            docker compose -p $project -f "$root/compose.yaml" -f "$work/ports.yaml" exec -T kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server kafka:19092 --topic supplier.delivery-events --reader-property parse.key=true
        if ($LASTEXITCODE) { throw 'Supplier producer failed' }
        $supplierExpected += @($messages).Count
        Wait-DemoCondition {
            (Read-DemoDatabase "SELECT count(*) FROM supplier_delivery_inbox WHERE outcome = 'APPLIED'") -eq [string]$supplierExpected
        } 'Supplier messages did not reach committed state'
        $supplierTime = $timer.Elapsed.TotalMilliseconds

        if ($trial -gt $Warmups) {
            $samples.Add([pscustomobject]@{
                trial = $trial - $Warmups
                mode = $Mode
                partitions = $Partitions
                concurrency = $Concurrency
                ingestion_ms = $ingestTime
                ingestion_applied = $Delta
                risk_ms = $riskTime
                assessed = $Records
                supplier_ms = $supplierTime
                supplier_committed = @($messages).Count
            })
        }
    }
    $samples | Export-Csv -NoTypeInformation -LiteralPath "$work/samples.csv"
    Read-DemoDatabase @"
SELECT to_jsonb(stats)
FROM (
    SELECT numbackends, xact_commit, xact_rollback, blks_read, blks_hit, temp_bytes, deadlocks
    FROM pg_stat_database
    WHERE datname = current_database()
) AS stats;
"@ | Set-Content -LiteralPath "$work/database-statistics.json"
    try {
        (Invoke-WebRequest -UseBasicParsing "$api/actuator/prometheus").Content |
            Set-Content -LiteralPath "$work/prometheus.txt"
    } catch {
        Write-Warning 'Prometheus snapshot could not be collected'
    }
    if ($Profile) {
        & jcmd $app.Id JFR.dump filename=application.jfr
        if ($LASTEXITCODE) { throw 'Application JFR dump failed' }
    }
} finally {
    if ($app -and !$app.HasExited) { Stop-Process -Id $app.Id }
    if ($sim -and !$sim.HasExited) { Stop-Process -Id $sim.Id }
    Invoke-DemoCompose stop
}
} finally {
    foreach ($entry in $originalEnvironment.GetEnumerator()) {
        if ($null -eq $entry.Value) {
            Remove-Item -LiteralPath "Env:$($entry.Key)" -ErrorAction SilentlyContinue
        } else {
            [Environment]::SetEnvironmentVariable($entry.Key, $entry.Value, 'Process')
        }
    }
}
