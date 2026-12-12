# FactoryPulse

FactoryPulse is a JVM-based manufacturing data integration and production-risk analysis backend. Its goal is to reconcile operational data from manufacturing, inventory, procurement and quality systems so that production planners can identify disruptions before they affect scheduled work.

FactoryPulse observes upstream systems; it is not an order-entry, ERP or resource-reservation system.

## Current status

The manufacturing production-order integration is implemented. Inventory, procurement, quality and bill-of-materials domain models exist, but their complete persistence and ingestion workflows and the production-risk assessment engine are still planned.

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
- Docker Compose for the local database

## Architecture

```text
Manufacturing system / simulator
          |
          | HTTP (snapshot or change feed)
          v
HTTP client -> JSON decoder -> DTO mapper -> domain snapshot
                                                |
                                                v
                                       Repository port
                                                |
                                                v
                                     PostgreSQL (JDBC)

Incremental sync also records rejected records and advances a durable
checkpoint after processing a page. Manual and scheduled triggers use
the same synchronization facade.
```

The backend is organized as a modular monolith under `com.factorypulse.factorypulse`:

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
procurement/domain/        Purchase order model
quality/domain/            Quality inspection model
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

## Roadmap

- Inventory snapshot persistence and ingestion from operational data.
- Procurement and quality data integration.
- Production-readiness assessment and material shortage/conflict reporting for planners.
- Reliable event publication using Kafka and a transactional outbox.
- Metrics, observability, JVM performance measurement, load testing and CI.

The risk engine, additional source integrations, distributed synchronization and rejection-resolution APIs are not implemented yet.
