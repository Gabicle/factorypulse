# FactoryPulse

FactoryPulse is a JVM-based manufacturing data integration and production-risk analysis backend. Its goal is to reconcile operational data from manufacturing, inventory, procurement and quality systems so that production planners can identify disruptions before they affect scheduled work.

FactoryPulse observes upstream systems; it is not an order-entry, ERP or resource-reservation system.

## Current status

FactoryPulse ingests production orders, ERP inventory and procurement, quality observations, and supplier delivery estimates. It persists bills of materials, refreshes production risk assessments, and publishes changed assessments through a transactional outbox.

### Implemented

- Immutable domain records and strongly typed identifiers.
- Full and incremental manufacturing synchronization over HTTP.
- Version-aware PostgreSQL persistence with idempotent replay and conflict detection.
- Durable incremental-feed checkpoints and rejection records.
- Strict external numeric validation and identifier validation, including NUL handling.
- Configurable HTTP timeouts, synchronization mode, page size and fixed-delay scheduling.
- A local manufacturing API simulator, unit tests and PostgreSQL integration tests.

## Technology stack

- Java 21
- Spring Boot 4.2.0, Spring MVC and JDBC (`JdbcClient`)
- Jackson 3
- PostgreSQL 17 and Flyway
- Maven Wrapper, JUnit 5, Mockito and Testcontainers
- Apache Kafka and Docker Compose for local services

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

The commands below use PowerShell on Windows and should be executed from the repository root. Install JDK 21 and Docker with Compose support. Maven is provided by the wrapper.

### 1. Configure and start PostgreSQL

For a new local setup:

```powershell
Copy-Item .env.example .env
```

Edit `.env` and replace the example password with a local development password. Never commit `.env`. If a database volume already exists, retain its matching credentials; editing `.env` does not reset an initialized PostgreSQL user's password.

```powershell
docker compose up -d
docker compose ps
```

Wait until the `postgres` service reports `healthy`. PostgreSQL is exposed only on `127.0.0.1:5433` on the host. Flyway applies migrations when the application starts.

### 2. Start the manufacturing simulator

In a separate terminal, from the project root:

```powershell
java --add-modules jdk.httpserver .\simulator\ManufacturingSimulator.java .\simulator\production-orders.json
```

The simulator listens on `http://127.0.0.1:8081` and reads the JSON snapshot and change files from disk.

```powershell
Invoke-RestMethod "http://127.0.0.1:8081/api/production-orders"
Invoke-RestMethod "http://127.0.0.1:8081/api/production-order-changes?after=0&limit=2"
```

### 3. Start FactoryPulse

In another terminal, with the default full synchronization mode:

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

Alternatively, in IntelliJ, run `FactorypulseApplication` with Java 21 and VM option `-Dspring.profiles.active=local`.

The local profile binds the application to loopback and enables the manual synchronization endpoint at `http://127.0.0.1:8080`.

### 4. Trigger synchronization

```powershell
Invoke-RestMethod -Method Post -Uri "http://127.0.0.1:8080/api/manufacturing/synchronize"
```

The response contains the counts `applied`, `stale`, `duplicate`, `conflict` and `invalid`. Counts depend on existing data and the selected mode. A concurrent manual trigger while synchronization is already active returns HTTP 409.

Inspect saved production orders:

```powershell
docker compose exec postgres psql -U factorypulse -d factorypulse -c "SELECT id, quantity, source_version FROM production_orders ORDER BY id;"
```

## Synchronization modes and configuration

| Mode | Upstream endpoint | Behaviour |
| --- | --- | --- |
| `full` (default) | `/api/production-orders` | Reads the complete snapshot on each invocation; logs invalid/conflicting records. |
| `incremental` | `/api/production-order-changes?after=...&limit=...` | Reads one page after the saved feed sequence per invocation; records invalid/conflicting changes durably. |

To try incremental synchronization, stop the running application and start it again with these environment variables in its PowerShell terminal:

```powershell
$env:MANUFACTURING_SYNC_MODE = "incremental"
$env:MANUFACTURING_PAGE_SIZE = "2"
$env:MANUFACTURING_SYNC_ENABLED = "false"
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

Using the bundled changes and a previously uninitialized checkpoint, successive manual calls advance the feed sequence from 0 to 2, then 3; an empty page leaves it at 3. On an existing database, processing resumes from the saved checkpoint instead. A snapshot revision and a change-feed sequence are separate concepts: the revision orders versions of an entity; the sequence orders entries in the feed.

```powershell
docker compose exec postgres psql -U factorypulse -d factorypulse -c "SELECT source_key, last_processed_sequence FROM ingestion_checkpoints;"
docker compose exec postgres psql -U factorypulse -d factorypulse -c "SELECT source_key, sequence, source_order_id, category, status, reason FROM ingestion_rejections ORDER BY source_key, sequence;"
```

The simulator loads changes from `simulator/changes/`. Sequence-numbered files represent immutable feed entries. Append new files with increasing sequence numbers; do not rewrite previously consumed entries. The full snapshot file is separate from the change feed.

### Settings

| Property (`factorypulse.manufacturing.` prefix) | Default | Environment override in YAML |
| --- | --- | --- |
| `base-url` | `http://127.0.0.1:8081` | `MANUFACTURING_BASE_URL` |
| `connect-timeout-ms` | `2000` | — |
| `read-timeout-ms` | `5000` | — |
| `synchronization.mode` | `full` | `MANUFACTURING_SYNC_MODE` |
| `synchronization.source-key` | `manufacturer-a` | `MANUFACTURING_SOURCE_KEY` |
| `synchronization.page-size` | `50` | `MANUFACTURING_PAGE_SIZE` |
| `scheduling.enabled` | `false` | `MANUFACTURING_SYNC_ENABLED` |
| `scheduling.initial-delay-ms` | `5000` | — |
| `scheduling.fixed-delay-ms` | `30000` | — |

HTTP and synchronization settings bind to immutable `ManufacturingProperties` and are validated at startup. Page sizes must be between 1 and 100. Scheduling, when enabled, uses fixed delay after the previous invocation completes. The source key identifies a logical change feed; changing it creates a different checkpoint. Keep the existing `manufacturer-a` key for the bundled feed unless intentionally migrating its state.

## Reliability guarantees and limits

| Outcome | Meaning |
| --- | --- |
| `APPLIED` | New order or strictly newer source version. |
| `STALE` | Incoming version is older than stored version; no overwrite. |
| `DUPLICATE` | Same version and equal normalized snapshot; no overwrite. |
| `CONFLICT` | Same version but different content; no overwrite. |
| `INVALID` | Record failed decoding or domain mapping. |

- **Version-aware writes:** the database conditionally upserts by production-order ID and source revision; the repository classifies rejected writes transactionally. Latest snapshots are stored, not a row per revision.
- **Precision:** source timestamps are normalized to PostgreSQL microseconds by the mapper, and the repository rejects unsupported precision.
- **Checkpoint safety:** incremental synchronization advances the checkpoint using compare-and-set only after the page is processed. Empty pages do not advance it. The HTTP call is not wrapped in a database transaction.
- **Replay:** a failure after record writes but before checkpoint advancement can result in replay. Version-aware writes and unique rejection keys make those effects idempotent. This is not an exactly-once delivery guarantee.
- **Quarantine:** incremental invalid/conflicting records are retained by feed key and sequence; NUL in diagnostic text is escaped for storage. Full synchronization has no stable feed sequence and currently logs rejections instead. Infrastructure failures propagate rather than being classified as invalid data.
- **Concurrency:** one synchronization facade prevents overlapping execution in the same JVM. It is not a distributed lock. Checkpoint compare-and-set and version-safe writes protect persisted state, but multi-instance coordination remains future work.
- **Identity assumptions:** source revisions must increase per entity; feed sequences must be ordered and stable. Production-order IDs are assumed globally unique in the current integration. Renaming feed keys or introducing overlapping source IDs requires a migration/identity decision.

## Tests

With Docker running:

```powershell
.\mvnw.cmd clean test
```

Unit tests exercise domain invariants, mapping, decoding, batching, configuration and synchronization behaviour. Integration tests use PostgreSQL 17 via Testcontainers and Flyway, not the local Compose database. They cover conditional writes, concurrency, checkpoint compare-and-set, rejection persistence and replay/recovery. Network tests use local HTTP servers with dynamically assigned ports.

## Supplier delivery events

The Kafka listener is opt-in. Start the development broker with
`docker compose up -d kafka`, then enable the listener when starting the local app.

```powershell
$env:FACTORYPULSE_PROCUREMENT_SUPPLIER_KAFKA_ENABLED = "true"
$env:SPRING_KAFKA_BOOTSTRAP_SERVERS = "127.0.0.1:9092"
$env:FACTORYPULSE_RISK_KAFKA_ENABLED = "true"
$env:FACTORYPULSE_RISK_REFRESH_ENABLED = "true"
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

The app declares `supplier.delivery-events` and `supplier.delivery-events.DLT` with
three partitions each. Development Compose uses a single broker with plaintext
listeners. Publish JSON keyed by the canonical purchase order ID. The event
requires `event_id`, `event_type` (`DELIVERY_DATE_UPDATED`), `purchase_order_id`,
`supplier_id`, `supplier_revision`, `expected_delivery_date`, and `occurred_at`.

The listener acknowledges records individually after the PostgreSQL transaction
returns. Malformed and conflicting event identities go to the DLT. Processing
failures get three retries with exponential backoff. Successful DLT publication
is required before recovery advances the source offset. Equal supplier revisions
with different business content are audited as a conflict in the inbox. Redelivery
of an already committed event preserves its original outcome.

Inspect the dead-letter topic before replay. Keep the same event ID for a
transport redelivery. A corrected event needs a new event ID if the original
already identified a different payload. Publish corrected messages individually to
the source topic using the purchase order key. Keep DLT access restricted since it
contains original messages and diagnostic metadata.

## Bills of materials and production risks

Use `PUT /api/production/bills-of-materials/{productId}` with an array of
`{"componentId":"BR-208","quantityPerProduct":2}` records. The request replaces
the complete bill atomically. Use GET on the same path to read it.

Use `POST /api/production/risks/refresh` to calculate and persist assessments.
`GET /api/production/risks` reads the persisted results. With scheduled refresh
enabled, supplier revisions and other source changes are picked up on the next
refresh. The default interval is 30 seconds.

- Assessments cover planned orders. They use ERP available stock after reserved
  and rejected stock are deducted. Each material includes its recorded quality
  observations for planner context, without deducting those quantities again.
- A supplier estimate overrides the ERP delivery date only for the matching
  purchase order and supplier. Open and partially received purchases contribute
  their remaining units only when the expected date falls from today through
  the order start date, inclusive. Overdue outstanding receipts are flagged.
- Individual shortages are blocked. Orders relying on timely receipts or
  competing with other orders for shared material are at risk. Missing BOM or
  inventory data is surfaced explicitly. A missing inventory snapshot produces
  `null` for availability and shortage. Zero availability from a known
  inventory snapshot can prove a shortage. Any proven shortage takes precedence
  in the order status.
- Assessments are ordered by planned start date and priority. The assessment
  flags competition for planner review and leaves allocation decisions to the planner.

Changed assessments and their alert records are written in one PostgreSQL
transaction. The optional relay publishes to `production.risk-alerts` using the
production order ID as the Kafka key. It marks an event published only after
Kafka acknowledges it. A failure between acknowledgement and the database
commit can publish the same event again. Consumers should deduplicate using
the stable `eventId` in the message.

## Generate reproducible simulator inputs

Python 3 generates a new output directory. Set `--start` to a future planned
start date for the inventory and receipt demonstration.

```powershell
python .\simulator\generate_factorypulse_data.py "$env:TEMP/factorypulse-demo" --count 50 --seed 42 --invalid-every 25 --start 2027-01-15
```

Set the planned start at least two days ahead so that the ERP delivery date has not passed. The files are streamed to disk. Select `--count` for the volume you need and
keep the output outside Git. Every `--invalid-every` record contains an
intentional source error. The supplier feed also includes duplicate, stale and
conflicting events. The manifest records the inputs needed to reproduce the
dataset. Use `--products` and `--components` to share material demand, set
`--bom-size` for multi-component bills, and set `--start-span` for consecutive
planned start dates. Orders cycle through low, normal and high priority.
Invalid intervals apply independently to the production and component feeds.

```powershell
python .\simulator\generate_factorypulse_data.py "$env:TEMP/factorypulse-shared" --count 30 --products 4 --components 5 --bom-size 3 --start-span 4 --invalid-every 5
python -B -m unittest discover -s simulator -p 'test_generate_factorypulse_data.py'
```

1. Start the manufacturing simulator with the generated `production-orders.json`
   and use the app's full synchronization endpoint.
2. POST the generated CSV files to `/api/inventory/import` and
   `/api/procurement/import` with content type `text/csv`.
3. PUT the lines from `bills-of-materials.jsonl` using each record's product ID.
4. Apply `quality.sql` as the administrator of the local quality simulator DB,
   then POST `/api/quality/synchronize`.

```powershell
$demo = "$env:TEMP/factorypulse-demo"
$api = "http://127.0.0.1:8080"
Invoke-RestMethod -Method Post "$api/api/manufacturing/synchronize"
Invoke-RestMethod -Method Post "$api/api/inventory/import" -ContentType "text/csv" -InFile "$demo/inventory.csv"
Invoke-RestMethod -Method Post "$api/api/procurement/import" -ContentType "text/csv" -InFile "$demo/purchase-orders.csv"
Get-Content "$demo/bills-of-materials.jsonl" | ForEach-Object {
    $bill = $_ | ConvertFrom-Json
    $lines = ConvertTo-Json -InputObject $bill.lines -Compress
    Invoke-RestMethod -Method Put "$api/api/production/bills-of-materials/$($bill.productId)" -ContentType "application/json" -Body $lines
}
Get-Content "$demo/quality.sql" | docker compose exec -T quality-postgres psql -v ON_ERROR_STOP=1 -U quality_admin -d quality_source
Invoke-RestMethod -Method Post "$api/api/quality/synchronize"
```

5. With the app running and the supplier topics created, publish
   `supplier-events.tsv` through the development broker.

```powershell
Get-Content "$env:TEMP/factorypulse-demo/supplier-events.tsv" |
  docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server kafka:19092 --topic supplier.delivery-events --property parse.key=true
```

6. Refresh production risk and verify the resulting assessments and alert events.
   With this dataset, valid orders have enough incoming supply at first. The
   newest supplier update places alternating valid receipts on or after the order
   start date. Later receipts leave a two-unit shortage.
7. Replay the same supplier file after consumption has caught up. Refresh risk
   again and verify that the inbox and outbox counts have not increased for
   those events. Permanently malformed messages can appear again on the DLT.

### Verified walkthrough

A fresh Compose project used separate loopback ports and volumes. With six
generated records and an invalid interval of three, MES, inventory and
procurement each applied four records and rejected two. Quality rejected two
generated rows and ingested four valid generated inspections alongside the
three bundled examples. All four valid orders initially depended on incoming
supply. Supplier events moved two to blocked and left the other two at risk.

Kafka delivered six alerts with distinct event IDs. Replaying the supplier
file advanced the consumer through all source records without adding an inbox
entry or another risk alert. The isolated services were stopped and their
volumes were retained.

Use a separate Compose project and distinct host ports for a walkthrough
beside an existing development stack. Run the initial assessment before
publishing supplier messages when checking delay propagation. An existing
database created from commits which skipped V6 requires a migration history
review before running this version. The walkthrough applied V1 through V10
on a fresh database.

## Performance engineering and observability

The [performance guide](performance/README.md) contains reproducible benchmark
commands, workload parameters, before-and-after JMH results, JFR and GC
findings, isolated PostgreSQL comparisons, and the limits of the measurements.
It also explains how to enable Actuator metrics and provision Prometheus and
Grafana. GitHub Actions verifies the Java tests, Python fixture tests, and JMH
compilation.
