# FactoryPulse

FactoryPulse helps production planners spot which orders may miss their start dates. The inputs arrive independently from manufacturing, ERP, suppliers, and quality. FactoryPulse reconciles those inputs, checks what each order needs against stock and expected receipts, and alerts planners when an assessment changes.

## Key capabilities

- Import MES snapshots or incremental changes, ERP CSV files, supplier delivery events from Kafka, and quality observations from a source PostgreSQL database.
- Apply version-aware updates and preserve checkpoints, rejection records, and supplier replay outcomes.
- Assess material shortages, uncertain availability, and shared demand. Planners decide how to allocate scarce stock.
- Persist assessments and outbox alerts atomically, then publish alerts to Kafka. Observe the runtime through Micrometer, Prometheus, and Grafana.

## Verified performance

| Workload | Comparison | Median observed |
| --- | --- | --- |
| Isolated JMH risk engine, 300 orders sharing components | Repeated demand scans vs. cumulative demand by deadline | 142.082 ms → 0.379 ms |
| Application MES synchronization, 10 updates against 200 orders | Full snapshot vs. incremental feed | 2,424.8 ms → 133.1 ms |
| Isolated PostgreSQL transaction, 200 inserts | Individual calls vs. JDBC batch | 129.116 ms → 5.138 ms |

The risk change also lowered allocation from 69.6 MB to 0.62 MB per assessment in the same JMH case. The JDBC batch experiment used a synthetic table. FactoryPulse still applies its version-aware write contract. Timed application runs reached 1,000 orders. A separate generator check verified a ten-million-order fixture on disk.

See the [performance report](performance/README.md) for profiling evidence, test conditions, trade-offs, and measurement limits. Small [benchmark evidence files](performance/results/README.md) are included for review.

## Architecture

```mermaid
flowchart LR
    MES["MES snapshot and change feed"] --> Sync["Manufacturing synchronization"]
    ERP["ERP inventory and procurement CSV"] --> Import["CSV adapters"]
    Quality["Source quality PostgreSQL"] --> QualityImport["Quality ingestion"]
    KafkaSupplier["Kafka supplier delivery topic"] --> Supplier["Supplier listener and transactional inbox"]
    Supplier -.-> DeadLetter["Supplier dead-letter topic"]
    Sync --> Database["FactoryPulse PostgreSQL"]
    Import --> Database
    QualityImport --> Database
    Supplier --> Database
    Database --> Risk["Production risk assessment"]
    Risk -->|"Assessment and alert in one transaction"| Database
    Database --> Relay["Transactional outbox relay"]
    Relay --> KafkaAlerts["Kafka production risk topic"]
    AppMetrics["Application Micrometer metrics"] --> Export["Actuator Prometheus endpoint"]
    Export --> Prometheus
    Prometheus --> Grafana
```

Manufacturing synchronization decodes and validates each source record before
applying it through the version-aware repository. Incremental synchronization
persists rejected records and advances its checkpoint after processing a page.
Manual and scheduled triggers use the same synchronization facade.

The backend is organized as a modular monolith under `com.factorypulse.factorypulse`.

```text
production/
  domain/                  Production orders, BOMs and business invariants
  application/port/        Repository contract and write outcomes
  infrastructure/
    ingestion/manufacturing/  HTTP, decoding, mapping and synchronization
    persistence/           JDBC implementation
    scheduling/            Scheduled trigger
    web/                   Local manual trigger
inventory/domain/          Inventory model
procurement/               Purchase orders, supplier estimates, inbox and Kafka adapter
quality/                   Quality inspection ingestion and persistence
risk/                      Risk engine, assessments, scheduling and outbox
shared/                    Shared identifiers, ingestion contracts and persistence
```

Domain records do not depend on Spring or JDBC. Adapters translate external representations into the domain model. Transactional persistence operations are behind repository contracts.

## Run locally

Use Java 21, PowerShell on Windows, and Docker with Compose support. Python 3 is required for generating fixtures. The Maven Wrapper pins Maven.

Start with the [local setup and walkthrough](docs/local-development.md). It covers the simulator, isolated Compose resources, ingestion, risk alerts, and replay. The [architecture decisions](docs/adr/README.md) explain the persistence, reliability, and planning trade-offs.

## Verify

With Docker running, execute the Java tests, generator tests, and opt-in JMH compilation.

```powershell
.\mvnw.cmd -B clean test
python -B -m unittest discover -s simulator -p 'test_generate_factorypulse_data.py'
.\mvnw.cmd -B -Pjmh test-compile
```

[GitHub Actions](.github/workflows/verify.yaml) runs the equivalent commands on Linux. See the [performance guide](performance/README.md) for benchmark and observability commands.
