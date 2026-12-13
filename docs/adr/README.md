# Architecture decisions

## 001. Organize a modular monolith by domain

**Decision.** Separate production, inventory, procurement, quality, and risk. Keep rules in domain models and use ports between application code and adapters.

**Trade-off.** A single deployable keeps local operation and PostgreSQL transactions simple. Module boundaries are code-level contracts, so shared changes still require coordination.

## 002. Use JDBC and Flyway

**Decision.** Keep SQL in JDBC repositories and version the schema with Flyway. The ingest path depends on explicit PostgreSQL upserts, uniqueness constraints, and transaction boundaries.

**Trade-off.** Explicit SQL makes write semantics and query plans visible. Each repository owns its mappings and PostgreSQL-specific statements.

## 003. Persist version-aware snapshots

**Decision.** Accept newer source revisions. Compare equal revisions to distinguish replay from conflict and preserve existing state on a stale or conflicting update. Advance feed checkpoints after processing a page.

**Trade-off.** This makes reprocessing safe and keeps current-state reads simple. It requires stable business identities and monotonic source revisions. Current-state tables do not retain every valid revision.

## 004. Use a transactional inbox and outbox

**Decision.** Commit supplier inbox and estimate updates together. Acknowledge the Kafka offset after database processing or successful dead-letter recovery. Persist each changed risk assessment and its alert outbox row together.

**Trade-off.** The broker and database can recover independently, with stable event IDs supporting replay. A crash after publication and before recording acknowledgement can duplicate an alert. Consumers need idempotent handling.

## 005. Leave resource allocation to planners

**Decision.** Show arrival-dependent risk, confirmed shortages, unknown inventory, and competing demand. ERP owns inventory quantities. Quality inspections supply context without reducing those quantities again.

**Trade-off.** Shared stock remains visible to all affected planners. An assessment identifies a conflict but does not reserve stock or choose which order to delay.

## 006. Reuse cumulative demand by deadline

**Decision.** Replace repeated shared-demand scans with cumulative demand grouped by component and deadline. Keep the latest contested deadline for each component and preserve overflow-safe quantities.

**Evidence.** JFR sampled repeated scan predicates and allocation in the old path. Matched JMH timing at 300 shared orders recorded a median of 142.082 ms before and 0.379 ms after, with allocation falling from 69.6 MB to 0.62 MB per assessment.

**Trade-off.** The implementation keeps auxiliary dated totals and preserves the planner policy. The isolated speedup does not represent complete refresh latency, which includes JDBC, serialization, and persistence. See the [performance report](../../performance/README.md).
