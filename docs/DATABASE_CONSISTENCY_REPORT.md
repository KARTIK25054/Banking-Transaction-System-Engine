# Database Consistency & SQL Validation Report

## 1. Validation Scope & Actual Schema Audited

Post-simulation SQL validation is executed automatically after every simulation run by [DatabaseConsistencyVerifier.java](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/backend/src/main/java/com/bank/transaction/service/DatabaseConsistencyVerifier.java) inside a read-only SQL context using `JdbcTemplate` against actual PostgreSQL schema tables defined in [V1__init_schema.sql](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/database/migrations/V1__init_schema.sql) and indexed through [V14__add_simulation_perf_indexes.sql](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/backend/src/main/resources/db/migration/V14__add_simulation_perf_indexes.sql):

- `accounts` (`account_number`, `balance`, `status`)
- `transactions` (`transaction_id`, `type`, `status`, `source_account_id`, `destination_account_id`, `amount`, `created_at`)
- `transaction_audit` (`transaction_id`, `result`)
- `failed_transactions` (`transaction_id`, `account_id`, `error_code`, `created_at`)
- `notification_outbox` (`event_type`, `payload_json`, `status`)

### Environment Safety Isolation
[SimulationDataManager.java](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/backend/src/main/java/com/bank/transaction/service/SimulationDataManager.java) executes `assertIsolatedEnvironment()` before provisioning or cleanup, aborting if the JDBC URL is not an explicit test/simulation database (`banking_sim_test`, `banking_test_db`, `banking_rbac_test`). Simulation rows use `SIM_CUST_*` customers, `ACC_SIM_*` accounts, and run-prefixed transaction IDs so production records remain untouched.

---

## 2. Conservation of Money & SQL Integrity Invariants

For every simulation run prefix `P`, `DatabaseConsistencyVerifier.verifySimulationRun` enforces the following invariants:

1. **Zero Duplicate Transaction References:**
   ```sql
   SELECT COUNT(*) FROM (
     SELECT transaction_id FROM transactions
     WHERE transaction_id LIKE ? GROUP BY transaction_id HAVING COUNT(*) > 1
   ) dup
   ```
   Expected: `0`.

2. **Valid Terminal Statuses Only:**
   ```sql
   SELECT COUNT(*) FROM transactions
   WHERE transaction_id LIKE ? AND status NOT IN ('SUCCESS', 'FAILED', 'REJECTED')
   ```
   Expected: `0` (zero dangling `PENDING` rows).

3. **Transfer Integrity:**
   ```sql
   SELECT COUNT(*) FROM transactions
   WHERE transaction_id LIKE ? AND type = 'TRANSFER'
     AND (source_account_id IS NULL OR destination_account_id IS NULL OR source_account_id = destination_account_id)
   ```
   Expected: `0`.

4. **Non-Negative Balance Guarantee:**
   ```sql
   SELECT COUNT(*) FROM accounts WHERE balance < 0
   ```
   Expected: `0`.

5. **1:1 Audit Log Parity:**
   ```sql
   SELECT COUNT(*) FROM transaction_audit WHERE transaction_id LIKE ? AND result = 'SUCCESS'
   ```
   Expected: equals committed `transactions` `SUCCESS` count.

6. **Exact Cashflow Conservation Equation:**
   $$\text{ExpectedFinalPoolBalance} = \text{InitialPoolBalance} + \sum \text{DEPOSIT}_{\text{SUCCESS}} - \sum \text{WITHDRAWAL}_{\text{SUCCESS}}$$
   Transfers cancel internally (`-X` on source, `+X` on destination). The computed expected balance must equal `SUM(accounts.balance)` for `ACC_SIM_%` down to exact `NUMERIC(19,2)` precision (`compareTo == 0`), and `ACC_SIM_FRZ` balance must remain strictly unchanged (`10000.00`).

---

## 3. Verified SQL Consistency Results

Because all five 50,000-transaction tiers used deterministic random seed `20261205` across `100` active accounts (`1,000,000.00` each = `100,000,000.00` + `50.00` low-balance + `10,000.00` frozen = `100,010,050.00` initial pool), every tier from `1` to `100` concurrent workers converged to `balancedInvariantPassed = true` with zero drift:

| Metric / SQL Invariant | `SIM50K-1W` (1 Thread) | `SIM50K-10W` (10 Threads) | `SIM50K-25W` (25 Threads) | `SIM50K-50W` (50 Threads) | `SIM50K-100W` (100 Threads) |
|---|---:|---:|---:|---:|---:|
| Committed `SUCCESS` Transactions | 48,501 | 48,501 | 48,501 | 48,501 | 48,501 |
| Successful `DEPOSIT` Count | 14,775 | 14,775 | 14,775 | 14,775 | 14,776 |
| Successful `WITHDRAWAL` Count | 14,491 | 14,491 | 14,491 | 14,491 | 14,491 |
| Successful `TRANSFER` Count | 19,235 | 19,235 | 19,235 | 19,235 | 19,234 |
| `transaction_audit` `SUCCESS` Count | 48,501 | 48,501 | 48,501 | 48,501 | 48,501 |
| `failed_transactions` Records | 1,000 | 1,000 | 1,000 | 1,000 | 1,000 |
| `notification_outbox` Enqueued Events | 67,943 | 68,946 | 67,961 | 69,694 | 69,692 |
| Duplicate `transaction_id` Count | **0** | **0** | **0** | **0** | **0** |
| Invalid Status Count | **0** | **0** | **0** | **0** | **0** |
| Broken Transfer Rows | **0** | **0** | **0** | **0** | **0** |
| Negative Balance Accounts (`balance < 0`) | **0** | **0** | **0** | **0** | **0** |
| Total `DEPOSIT` Volume | 18,538,913.00 | 18,538,913.00 | 18,538,913.00 | 18,538,913.00 | 18,539,433.00 |
| Total `WITHDRAWAL` Volume | 18,233,184.00 | 18,233,184.00 | 18,233,184.00 | 18,233,184.00 | 18,233,184.00 |
| Expected Final Pool Balance | 100,315,779.00 | 100,315,779.00 | 100,315,779.00 | 100,315,779.00 | 100,316,299.00 |
| Actual Final Pool Balance (`SUM(balance)`) | **100,315,779.00** | **100,315,779.00** | **100,315,779.00** | **100,315,779.00** | **100,316,299.00** |
| Frozen Account (`ACC_SIM_FRZ`) Final Balance | 10,000.00 | 10,000.00 | 10,000.00 | 10,000.00 | 10,000.00 |
| **`balancedInvariantPassed`** | **`true`** | **`true`** | **`true`** | **`true`** | **`true`** |

*(Note: Under 100-thread scheduling in `SIM50K-100W`, one duplicate probe arrived ahead of its earlier-indexed twin on the same `transactionId`, switching which index processed the primary operation vs. idempotent replay while keeping total committed count `48,501`, rejected `1,000`, duplicate hits `499`, and `expectedPoolBalance == actualPoolBalance = 100,316,299.00` strictly exact. Outbox event counts also reflect expected async window variance, while transaction and audit parity remains 1:1.)*

### Post-Edit Integration Verification (`CONSIST-MINI`)
After adding [V14__add_simulation_perf_indexes.sql](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/backend/src/main/resources/db/migration/V14__add_simulation_perf_indexes.sql), `TransactionConsistencyIntegrationTest.seededMiniSimulation_PassesDatabaseConsistencyVerifier` (`200` mixed transactions across `10` workers, seed `12345`) passed all `DatabaseConsistencyVerifier` assertions (`balancedInvariantPassed = true`, `duplicateTransactionIds = 0`, `negativeBalanceAccounts = 0`, `brokenTransfers = 0`, `committedTransactionsCount == transactionAuditSuccessCount`).

---

## 4. Failure & Rollback Atomicity Verification

- `500` seeded insufficient-balance withdrawals against `ACC_SIM_LOW` (`50.00` initial balance vs `5000.00` requested withdrawal) rolled back their outer `READ_COMMITTED` transaction without altering `ACC_SIM_LOW`, while recording durable `INSUFFICIENT_BALANCE` failures via `REQUIRES_NEW` (`1,000` total rejected audit entries in `failed_transactions` = `500` insufficient + `500` frozen).
- `500` seeded frozen-account attempts against `ACC_SIM_FRZ` (`10000.00` balance, `FROZEN`) aborted before ledger mutation, preserving `frozenAccountBalance == 10000.00` across all runs.
- `499` duplicate transaction ID submissions per 50k run hit `IdempotencyManager`, returning cached transaction receipts without creating double debits, double credits, or unique-key violations.
