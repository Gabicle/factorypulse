# Curated benchmark evidence

These small files come from the measurement runs described in the [performance report](../README.md). Raw recordings, full JMH sample streams, generated fixtures, and machine-local configuration stay outside the repository.

| Evidence | Scope |
| --- | --- |
| [Risk JMH summary](risk-jmh-summary.csv) | Isolated computation, with two forks per shape and order count |
| [JDBC trial samples](database-samples.csv), [unindexed plan](unindexed-plan.json), [indexed plan](indexed-plan.json) | Isolated PostgreSQL fixtures and equivalent operations |
| [Full sync](application-full-3x1-repeat.csv), [incremental 3/1](application-inc-3x1.csv), [incremental 6/1](application-inc-6x1.csv), [incremental 6/2](application-inc-6x2.csv) | Application samples after warm-up, with Kafka partition and consumer counts in the CSV |
| [Application diagnostic](application-diagnostic-1000.csv), [profile summary](profile-summary.json) | Profiled 1,000-order run and historical JFR diagnostics |
| [Environment and workload metadata](environment.json) | Recorded hardware, software, flags, and fixture settings |

The ten-million-order figure is a [fixture-generation result](../README.md#fixture-scale-and-limits). The largest timed application run used 1,000 orders. Historical JFR samples have a heap-configuration limitation documented in the report. The timing results used matched heap settings.
