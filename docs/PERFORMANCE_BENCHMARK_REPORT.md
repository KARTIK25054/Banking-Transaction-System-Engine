# Performance Benchmark Report — 50,000 Concurrent Transaction Simulation

## 1. Executive Summary & Environment

This report documents the empirical performance evaluation of the Banking Transaction Management System using the isolated Testcontainers PostgreSQL benchmark harness (`Simulation50kBenchmarkSuite`) backed by `TransactionSimulationService` and `TransactionServiceImpl`.

- **Database Engine:** PostgreSQL 16 (`postgres:16-alpine` via Testcontainers, `max_connections=300`, `shared_buffers=256MB`)
- **Connection Pool:** HikariCP (`BankingHikariCP`, `maximum-pool-size=220`, `minimum-idle=20`, `connection-timeout=60000ms`)
- **Transaction Volume per Tier:** `50,000` operations per concurrency level
- **Deterministic Workload Seed:** `20261205` (repeatable seeded `java.util.Random`)
- **Workload Mix:**
  - Normal randomized pool operations across `100` active isolated accounts (`ACC_SIM_001`–`ACC_SIM_100`): `~30%` Deposit, `~30%` Withdrawal, `~40%` Transfer (`amount` ₹10.00–₹2,499.00)
  - Injected Concurrency & Edge-Case Probes: `~1%` duplicate transaction ID retries (`IdempotencyManager`), `~1%` insufficient balance probes (`ACC_SIM_LOW`), `~1%` frozen account probes (`ACC_SIM_FRZ`)
- **Execution Service Layer:** All simulated transactions execute end-to-end through `TransactionServiceImpl` (`READ_COMMITTED` + `SELECT ... FOR UPDATE` + deterministic ascending ID locking + `IdempotencyManager` + `RuleBasedFraudDetectionEngine` + `TransactionAuditServiceImpl` + `OutboxServiceImpl`). Zero direct SQL ledger inserts are used.

---

## 2. Measured Results Across 50,000-Transaction Tiers

| Tier (`simulationRunId`) | Worker Threads | Total Submitted | Succeeded | Business Rejected | Idempotent Duplicate Hits | Unexpected Errors | Total Duration (ms) | Throughput (TPS) | Avg Latency (ms) | Min (ms) | P50 (ms) | P95 (ms) | P99 (ms) | Max Latency (ms) | Peak Active Hikari Conns | Peak Waiting Threads | PG Deadlocks |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| `SIM50K-1W` *(pre-tuning)* | 1 | 50,000 | 48,501 | 1,000 | 499 | 0 | 1,222,498 | 40.90 | 23.93 | 1 | 22 | 40 | 59 | 208 | 3 | 0 | 0 |
| `SIM50K-10W` *(pre-tuning)* | 10 | 50,000 | 48,501 | 1,000 | 499 | 0 | 1,111,168 | 45.00 | 221.71 | 2 | 65 | 127 | 180 | 640,818 | 20 | 0 | 0 |
| `SIM50K-25W` *(pre-tuning)* | 25 | 50,000 | 48,501 | 1,000 | 499 | 0 | 1,419,974 | 35.21 | 709.47 | 3 | 120 | 268 | 468 | 268,720 | 44 | 3 | 0 |
| `SIM50K-50W` *(tuned: `V14` + quiet logs)* | 50 | 50,000 | 48,501 | 1,000 | 499 | 0 | 184,374 | 271.19 | 183.74 | 9 | 144 | 418 | 702 | 2,876 | 74 | 48 | 0 |
| `SIM50K-100W` *(tuned: `V14` + quiet logs)* | 100 | 50,000 | 48,501 | 1,000 | 499 | 0 | 187,677 | 266.42 | 373.99 | 15 | 233 | 1,106 | 2,274 | 9,436 | 131 | 42 | 0 |

### Supporting Calibration / Mini-Simulation Baseline

Executed in `TransactionConsistencyIntegrationTest.seededMiniSimulation_PassesDatabaseConsistencyVerifier` (after schema index tuning `V14`):
- **`CONSIST-MINI`** (`200` txns, `10` workers, seed `12345`): `192` succeeded, `8` rejected, `0` unexpected failures, `totalDurationMs = 2,528 ms`, `throughputTps = 79.11 TPS`, `avgLatencyMs = 122.95 ms`, `p95 = 278 ms`, `p99 = 399 ms`.

*(Raw JSON results: `1W`–`25W` in [simulation-50k-benchmark-results-1w-25w.json](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/backend/target/simulation-50k-benchmark-results-1w-25w.json), `50W`–`100W` in [simulation-50k-benchmark-results-50w-100w.json](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/backend/target/simulation-50k-benchmark-results-50w-100w.json).)*

---

## 3. Bottleneck & Scaling Analysis

### 3.1 Dual-Connection Requirement Under `REQUIRES_NEW`
Each active transaction acquires up to two concurrent PostgreSQL connections from `BankingHikariCP`:
1. The outer `READ_COMMITTED` transaction connection (`TransactionTemplate` in `TransactionServiceImpl`), holding pessimistic account row locks (`SELECT ... FOR UPDATE`).
2. An inner `REQUIRES_NEW` transaction connection (`RuleBasedFraudDetectionEngine.evaluateTransaction` for risk evaluation, or `TransactionAuditServiceImpl.recordFailure` for committed failure logs on rollback).

During the completed runs:
- **`1W`:** Peak `3` active Hikari connections, `0` threads waiting.
- **`10W`:** Peak `20` active Hikari connections (`2 × 10` workers), `0` threads waiting.
- **`25W`:** Peak `44` active Hikari connections, `3` threads briefly queued.
- **`50W`:** Peak `74` active Hikari connections, `48` threads briefly queued.
- **`100W`:** Peak `131` active Hikari connections, `42` threads briefly queued.

Sizing `maximum-pool-size` to `220` (`> 2 × 100`) prevents HikariCP self-deadlock under up to 100 workers.

### 3.2 Why Throughput Saturated Around `271 TPS` and Pre-Tuning Contended at `25W`–`50W`
1. **Synchronous Console Log Contention (Pre-Tuning Bottleneck):**
   During the initial `1W`–`50W` execution, `application.yml` (`logging.level.com.bank.transaction: DEBUG`) overrode Logback's `benchmark` profile settings (`<logger name="com.bank.transaction" level="WARN"/>`), emitting ~188 MB of synchronous `ConsoleAppender` (`System.out` lock) + debug audit/outbox/fraud logs across all threads. Worker threads contended on console I/O and JVM GC pauses (`maxLatencyMs = 640,818 ms` in `10W` and `268,720 ms` in `25W`), capping throughput below `45 TPS`. Fixing this in `application-benchmark.properties` produced a **`6.0x–7.7x` speedup** (`271.19 TPS` at `50W`).
2. **Row-Level Lock Serialization on Hot Account Pool (`100` Accounts):**
   With 40% transfers locking two accounts plus 60% single-account mutations over `100` active accounts, higher concurrency increases wait time on `SELECT ... FOR UPDATE` row locks (`p95`: `40 ms` at `1W` -> `127 ms` at `10W` -> `268 ms` at `25W` -> `418 ms` at `50W` -> `1,106 ms` at `100W`), while ascending account-ID lock ordering eliminated circular waits (`pgDeadlocksObserved = 0` across all `250,000` operations).
3. **Unindexed Failure Count Lookups & Inter-Tier Dead Tuples (Fixed in `V14` + `VACUUM ANALYZE`):**
   Adding composite index `idx_failed_tx_account_created` and running `VACUUM ANALYZE` between tiers eliminated sequential failure scans and table bloat observed during the pre-tuning `50W` timeout.
4. **Disk Capacity Headroom Restored:**
   After freeing disk space on `C:` (`12.35 GB` available), the re-run of `50W` and `100W` completed cleanly in `424.3 s` total.

---

## 4. Optimizations Applied Post-Analysis

1. **Test Logging Isolation ([application-benchmark.properties](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/backend/src/test/resources/application-benchmark.properties)):** Explicitly sets `logging.level.com.bank.transaction=WARN`, `logging.level.com.bank.transaction.fraud=ERROR`, while preserving `INFO` for `TransactionSimulationService` and `TRANSACTION_SUMMARY_LOGGER`.
2. **Composite & Audit Indexes ([V14__add_simulation_perf_indexes.sql](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/backend/src/main/resources/db/migration/V14__add_simulation_perf_indexes.sql)):** Added `idx_failed_tx_account_created ON failed_transactions(account_id, created_at)`, `idx_fraud_alerts_txn_id ON fraud_alerts(transaction_id)`, and `idx_risk_assessments_txn_id ON risk_assessments(transaction_id)`.
3. **Inter-Tier Maintenance & Timeout Headroom ([Simulation50kBenchmarkSuite.java](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/backend/src/test/java/com/bank/transaction/simulation/Simulation50kBenchmarkSuite.java), [TransactionSimulationService.java](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/backend/src/main/java/com/bank/transaction/service/TransactionSimulationService.java)):** Added `VACUUM ANALYZE` after cleanup between tiers, configurable `-Dsimulation.workers`, and increased `doneGate.await` timeout from `30` to `90` minutes.
4. **Post-Edit Verification & Re-Run Results (`50W` & `100W`):** Verified `V14` + `TransactionConsistencyIntegrationTest` (`5/5` passing, `79.11 TPS` on `CONSIST-MINI`), and re-executed `Simulation50kBenchmarkSuite` with `-Dsimulation.workers=50,100` (`424.3 s` test duration, `0` failures, `0` deadlocks). Eliminating synchronous `ConsoleAppender` lock contention and adding `V14` indexes lifted `50W` throughput to **`271.19 TPS`** (`184.4 s`, `maxLatencyMs = 2,876 ms`) and `100W` to **`266.42 TPS`** (`187.7 s`, `maxLatencyMs = 9,436 ms`), compared to the pre-tuning `1W`–`25W` ceiling (`45.00 TPS`). Notice `100W` saturates just below `50W` due to row-level `SELECT ... FOR UPDATE` serialization across the `100`-account pool (`p95` `418 ms -> 1,106 ms`).
