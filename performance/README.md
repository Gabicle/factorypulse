# FactoryPulse performance engineering

The functional reference is commit `a8af29d`. Its clean Java 21 regression
passed 484 tests. Keep results from different commits, fixture sizes, runtime
flags, and measurement modes in separate directories. Preserve the raw JMH JSON,
application samples, JFR recordings, GC logs, and query plans outside Git.

## Reproduce

Use Java 21, PowerShell, Python 3 and Docker Desktop. Close other CPU-heavy work
before collecting comparable samples. The launchers use `java` directly and
leave tiered compilation at its default. They reject environment settings that
contain `TieredStopAtLevel`. The app benchmark launches the packaged JAR.
JMH launches forked JVMs with a 256 MiB initial heap and a 512 MiB maximum heap.
Application runs use a 256 MiB initial heap and a 768 MiB maximum heap.

### Isolated risk engine

```powershell
.\performance\Run-RiskBenchmark.ps1 -OutputDirectory "$env:TEMP/fp-risk-timing"
.\performance\Run-RiskBenchmark.ps1 -OutputDirectory "$env:TEMP/fp-risk-profile" -Profile
```

Timing runs have two forks per case, three two-second warm-up iterations per
fork, then four two-second measurement iterations. JMH records sampled
latency percentiles and allocation using its GC profiler. The separate profile
run collects JFR and GC logs for the shared 300-order case. Both modes use
`-Xms256m -Xmx512m`. The launcher verifies these flags in the JMH results.
Use the profile
for stack, allocation, and pause analysis, since recording can affect timing.
In JDK Mission Control, start with Method Profiling, Memory, Threads and Garbage
Collections. The launcher also writes JFR summary and selected events as JSON.

### Isolated JDBC transactions and lookups

```powershell
.\mvnw.cmd -B -Pjmh test-compile dependency:build-classpath "-Dmdep.outputFile=$env:TEMP/fp-cp.txt" "-Dmdep.includeScope=test"
$cp = "target/classes;target/test-classes;$((Get-Content "$env:TEMP/fp-cp.txt" -Raw).Trim())"
java -cp $cp com.factorypulse.factorypulse.benchmark.DatabaseBenchmark "$env:TEMP/fp-db"
```

A disposable PostgreSQL 17 instance measures 200 JDBC inserts per transaction
using individual calls or a JDBC batch. Both variants commit and verify the
same rows. Transaction preparation, fixture reset and verification are outside
the timed region. The lookup workload runs 50 point queries on a 100,000-row
synthetic table, then repeats with a component index and with two workers
using separate connections. Lookup cardinality is checked. Each strategy has
two warm-ups and five measured trials. Compare the accompanying
`EXPLAIN (ANALYZE, BUFFERS)` snapshots. This tests the mechanism in isolation.
The production inventory and procurement repositories still apply their full
version, conflict, and idempotency rules.

### Application and broker

```powershell
.\mvnw.cmd -B "-DskipTests" package
.\performance\Run-IntegrationBenchmark.ps1 -OutputDirectory "$env:TEMP/fp-full" -Mode full -Partitions 3 -Concurrency 1
.\performance\Run-IntegrationBenchmark.ps1 -OutputDirectory "$env:TEMP/fp-incremental" -Mode incremental -Partitions 3 -Concurrency 1
.\performance\Run-IntegrationBenchmark.ps1 -OutputDirectory "$env:TEMP/fp-six-partitions" -Mode incremental -Partitions 6 -Concurrency 1
.\performance\Run-IntegrationBenchmark.ps1 -OutputDirectory "$env:TEMP/fp-parallel" -Mode incremental -Partitions 6 -Concurrency 2
```

Each run provisions a fresh Compose project using distinct loopback ports,
random local database credentials, and new volumes. It stops only the services
it created and retains the volumes. The launcher restores the caller process
environment on success and failure, including whether each variable was set.
Use a new output directory for each run.
The fixture is preloaded before the timed trials. Every trial applies an equal
MES delta and checks the result, refreshes the same number of risk assessments,
and waits for the supplier inbox to commit the sent events. Samples are
client-observed wall time. Supplier times include the console producer startup
and the polling interval. The Kafka comparison measures those complete runs,
so producer overhead limits how much it tells us about broker capacity alone.
Use `-Profile` for a separate JFR/GC run, and keep the result apart from timing
runs. The scripts do not depend on the existing development database.

## Observability

Start the local app with profiles `local,observability` to expose
`/actuator/health` and `/actuator/prometheus`. The latter contains JVM, HTTP,
connection pool, and enabled Kafka client metrics. HTTP request histograms are
enabled in this profile. Supplier latency is recorded per processing attempt
with a bounded outcome tag.

```powershell
docker compose -f observability/compose.yaml up -d
```

The example targets `host.docker.internal:8080`. Set the scrape target in
`observability/prometheus.yml` to the address reachable from the Prometheus
container in your environment. Keep the management endpoint within the local
development network. Prometheus runs on loopback port 9090 and Grafana on port 3000. The provisioned FactoryPulse dashboard graphs HTTP rate and latency, GC
and allocation, heap, CPU, Kafka lag and database connections.

CI uses Java 21 and Docker-backed integration tests on GitHub Actions. It also
runs generator tests and compiles the opt-in JMH profile. Timing results are
kept out of CI gates because hosted runner conditions vary.

## Measured results

Measurements ran on Windows 10 Pro build 19045 with an Intel Core i7-6500U (two cores, four logical
processors), approximately 15.8 GiB host RAM, Temurin 21.0.13.1, and Maven 3.10.2. Docker Engine
29.9.3 in Docker Desktop reported four CPUs and 7.7 GiB. PostgreSQL was 17.12 and the app broker
image was Apache Kafka 4.2.2. Measurements below are local comparisons, with
Docker desktop and host scheduling variability.

### Before and after risk contention

| Form                | Orders | Median before / after (ms) | p95 before / after (ms) | p99 before / after (ms) | Allocation before / after (bytes/op) |
| ------------------- | -----: | -------------------------: | ----------------------: | ----------------------: | -----------------------------------: |
| Isolated components |    100 |              1.143 / 0.158 |           3.207 / 0.328 |          11.286 / 0.607 |                    270,193 / 216,556 |
| Isolated components |    300 |              7.983 / 0.389 |          32.178 / 0.891 |          65.200 / 1.398 |                    814,244 / 652,670 |
| Shared components   |    100 |              8.180 / 0.131 |          18.784 / 0.300 |          30.296 / 0.532 |                  3,832,052 / 210,737 |
| Shared components   |    300 |            142.082 / 0.379 |         293.732 / 0.909 |         348.258 / 1.575 |                 69,572,168 / 622,400 |

The before runs used the engine at a8af29d. The after runs used the same fixture and harness with the engine from 2271530.

The repository history was rewritten before publication to protect
commit email privacy. The original benchmark revisions `2e65f19`
and `5708ed0` correspond to `a8af29d` and `2271530`, respectively.
The original benchmark measurements are unchanged.

The original contention check repeatedly scanned planned demand and summed
it for each candidate deadline and each affected order. In the baseline
profile, 156 execution samples attributed to the two stream predicates within
`competingDemand`. Allocation sampling included 2,061 BigInteger objects
and 839 integer arrays. These are sample counts, distinct from measured bytes
per assessment. The same profile captured one Java monitor-enter event and 17
thread parks. The available evidence pointed to repeated computation and
allocation.

The new engine accumulates demand once per component and deadline and stores
the latest deadline at which demand exceeds supply. Any order due by that
deadline retains its contention flag. BigInteger arithmetic preserves
overflow behaviour. The dated totals require auxiliary maps proportional to
the distinct component and deadline pairs. Tests cover a shortage resolved by
a later receipt and compare the result to a direct deadline calculation over
60 deterministic scenarios. The engine still leaves allocation decisions to
the planner.

The shared 300-order case reduced sampled median latency by about 375 times
and bytes per assessment by about 112 times. Total allocation per second rose
from 411 to 1,167 MiB/s under continuous single-threaded load because the new
engine completed many more assessments per second. The JMH fixture isolates
planning computation and excludes SQL, serialization and HTTP.

### Database experiments

| Workload                          | Median (ms) | Minimum / maximum (ms) |
| --------------------------------- | ----------: | ---------------------: |
| 200 individual inserts and commit |     129.116 |      125.531 / 142.088 |
| 200 batched inserts and commit    |       5.138 |          4.790 / 7.197 |
| 50 component lookups, no index    |     652.241 |      581.312 / 724.972 |
| 50 component lookups, indexed     |      45.089 |        43.695 / 45.609 |
| 50 indexed lookups, two workers   |      34.830 |        29.668 / 40.872 |

The indexed lookup used a bitmap heap scan with 12 shared buffer hits. The
unindexed equivalent used a sequential scan with 576 hits. The isolated plan
execution times were 0.067 and 21.060 ms respectively. The production purchase
order table already has an index on component ID. Parallel reads needed an
extra connection for a modest reduction in wall time. The batch comparison
uses inserts into a synthetic fixture. Applying it to version-aware upserts
would need to preserve per-record outcomes and failure isolation. No
production write strategy was changed based on this experiment.

### Historical JFR and GC observations

Separate runs of the shared 300-order case captured these JVM samples.
The historical profiling option replaced the appended JVM arguments from the
benchmark annotation and dropped its explicit heap settings. Treat these
observations as diagnostics. Both original timing runs used
`-Xms256m -Xmx512m`. Heap
figures are the highest sampled GC heap summary, including pre-GC summaries.
CPU is mean JVM user plus system load over the sampled host capacity. Pause
percentiles use completed GC log events from the full fork, including warm-up.

| Metric               |  Baseline |   Updated |
| -------------------- | --------: | --------: |
| Mean JVM CPU         |     28.7% |     25.9% |
| Maximum sampled heap | 191.7 MiB | 276.0 MiB |
| Completed GC pauses  |        34 |        52 |
| p95 GC pause         |  8.651 ms | 10.341 ms |
| Maximum GC pause     |  9.274 ms | 12.416 ms |
| Monitor-enter events |         1 |         0 |
| Thread-park events   |        17 |        14 |

The historical profiles used the default ergonomic heap sizing, so these
pause and sampled-heap figures cannot establish a controlled comparison with
the fixed-heap timing runs. The timing allocation measurements remain
comparable. The audit repeated short timing and profiling checks on both
engines in the shared 300-order case. All four JMH result files recorded
`-Xms256m -Xmx512m`. Both new recordings contained `jdk.GCHeapConfiguration`
events with 256 MiB initial/minimum and 512 MiB maximum heap. These short
checks verify configuration and leave the published timing results intact.

### Application workload

Each case preloaded 200 planned orders, BOMs, inventory records and open
purchase orders, with seed 42. Each trial applied 10 MES revisions, refreshed
200 assessments, and committed 200 supplier events. The incremental page
size was 100. The outbox relay was disabled for timing. Assessment writes
and associated outbox inserts stayed in the measured request.

| MES mode    | Kafka partitions / consumers | MES median / p95 (ms) | Risk median / p95 (ms) | Supplier median / p95 (ms) | Supplier events/s at median |
| ----------- | ---------------------------: | --------------------: | ---------------------: | -------------------------: | --------------------------: |
| Full        |                        3 / 1 |     2,424.8 / 2,978.2 |      2,592.9 / 3,316.7 |         9,920.6 / 14,710.1 |                       20.16 |
| Incremental |                        3 / 1 |         133.1 / 325.5 |      2,303.3 / 3,201.7 |        12,461.0 / 12,730.9 |                       16.05 |
| Incremental |                        6 / 1 |         137.5 / 240.8 |      3,026.5 / 5,247.5 |         9,692.1 / 11,902.7 |                       20.64 |
| Incremental |                        6 / 2 |         133.1 / 152.2 |      1,828.7 / 2,866.2 |          7,824.8 / 9,825.9 |                       25.56 |

Each row has four measured trials following two warm-ups. The nearest-rank
p95 is the maximum of those four trials and should be treated as descriptive.
Each completed case committed all expected supplier records and applied the
expected MES deltas. The full and incremental modes applied 4.12 and 75.11
updates/s respectively at the 3/1 medians. That compares two existing modes
on a small delta. Initialization and feed checkpoint maintenance are
separate costs.

Six Kafka partitions and two consumers gave the lowest median supplier wall
time in this workload. Samples overlap, the console producer has substantial
startup cost, and the same 3/1 Kafka setup varied across runs. These results
support exposing the partition and consumer settings for experiments. Default
deployment values remain three partitions and one consumer.

The full 3/1 run's Prometheus snapshot counted 1,200 applied attempts,
including warm-ups, with a mean in-listener duration of 25.0 ms. Its final
scrape had zero lag, zero active or pending connections out of a pool maximum
of ten, 3,208 acquisitions, and an average acquisition duration of 0.068 ms.
The end-of-run CPU gauge was 26.3%. These snapshots do not measure peak lag
or pool occupancy. The difference between the sub-millisecond isolated risk
calculation and multi-second application refresh includes JDBC reads, JSON,
persistence, and HTTP. Those costs require an application profile to
distinguish.

### Larger application diagnostic

A separate recorded run used 1,000 orders, one warm-up and two measured
incremental trials. Each trial applied 10 MES updates and 1,000 supplier
events. The measured risk refreshes took 13.04 and 7.84 seconds, while the
supplier batches took 26.02 and 41.75 seconds (38.4 and 23.9 events/s).
The recording includes setup and idle time and is separate from the timing
comparison above.

JFR recorded 2,862 socket reads meeting its duration threshold, of which
2,848 targeted the application PostgreSQL port. It recorded one Java monitor
entry and 2,859 parks, including normal executor and connection waits. JVM
CPU averaged 9.0% over the entire recording and peaked at 74.9%. Sampled
heap reached 171.4 MiB. The GC log recorded 13 completed pauses with a
31.735 ms maximum. PostgreSQL reported 198,211 shared block hits, 424
reads, zero temporary bytes and zero deadlocks. These are whole-run
counters including fixture initialization. The evidence supports looking
at database round trips before thread or collector tuning. No pool or
collector defaults were changed.

### Fixture scale and limits

The streaming generator was exercised with 1,000 products, 500 materials,
three BOM lines per product, 20 planned start dates, seed 42, and an invalid
interval of 25. Each production snapshot was counted by streaming its lines.
Other output feeds scale with the configured distinct products and components.

| Verified order rows | Generation time (s) | All fixture bytes |
| ------------------: | ------------------: | ----------------: |
|              10,000 |               0.420 |         2,512,075 |
|             100,000 |               1.705 |        20,618,847 |
|           1,000,000 |              17.930 |       202,586,549 |
|          10,000,000 |             164.122 |     2,031,263,551 |

These are fixture-generation runs. The largest timed application run used
1,000 orders. Million-order application saturation was left outside this
machine's test envelope because the full path materializes snapshot input
and assessments and performs per-record JDBC transactions. The 10-million
fixture was generated only after confirming disk space for the predicted
output with a 12 GiB reserve.

For example, generate a one-million-order fixture into a new directory.

```powershell
python .\simulator\generate_factorypulse_data.py "$env:TEMP/fp-million" --seed 42 --count 1000000 --products 1000 --components 500 --bom-size 3 --start-span 20 --invalid-every 25 --start 2027-01-15
```

## Final verification

The clean regression passed 486 Java tests with zero failures, errors or
skips. Both Python generator tests passed, and the JMH profile compiled.

The actual application exported HTTP histograms, JVM, Hikari, Kafka, and
supplier outcome metrics. In a separate loopback smoke test, Prometheus
loaded the FactoryPulse job, Grafana loaded all 11 dashboard panels, and
Grafana's data source health check queried Prometheus successfully. The first
readiness window expired during Grafana's initial database migrations.
The same isolated instance completed startup and passed on restart.
The CI workflow is configured and its build commands passed locally. No
hosted GitHub Actions run was triggered.

### Final audit corrections

The Grafana connection pool panel uses two independent queries,
`hikaricp_connections_active` and `hikaricp_connections_pending`. Both retain
the pool label, so active series cannot hide pending series.

A live audit ran the actual Java application and PostgreSQL on a dedicated
internal Docker network with no published ports. Prometheus could reach the
application through that network. Only Prometheus and Grafana had published
ports, both bound to loopback. Direct Prometheus queries and queries through
Grafana's data source both returned `up{job="factorypulse"} = 1`, three JVM
heap series, and a live HTTP request counter. The audit services were
stopped afterwards and their data volumes were retained.

The integration launcher restored both pre-existing and originally absent
environment variables after a successful three-order run and an injected
setup failure. The matched-heap audit, evidence archive metadata, and the
live scrape evidence are kept outside Git. The review ZIP contains original
JMH timing JSON, JDBC and application sample CSVs, query plans, environment
metadata, concise JFR/GC summaries, and the live scrape verification. It
contains no full recordings, generated datasets, credentials, or
connection strings.
