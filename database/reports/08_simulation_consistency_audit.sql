-- ==============================================================================
-- Banking Transaction System: Report 8 - Simulation Consistency & Integrity SQL Audit
-- Description: Audits ACID financial invariants across transactions, accounts,
--              transaction_audit, failed_transactions, and PostgreSQL lock stats.
-- Matches checks executed programmatically by DatabaseConsistencyVerifier.java.
-- ==============================================================================

-- 1. Transaction Status & Type Breakdown (for simulation runs or live ledger)
SELECT
    type,
    status,
    COUNT(*) AS txn_count,
    COALESCE(SUM(amount), 0.00) AS total_amount
FROM transactions
GROUP BY type, status
ORDER BY type, status;

-- 2. Duplicate Transaction Reference Check (Expected: 0 rows)
SELECT transaction_id, COUNT(*) AS occurrences
FROM transactions
GROUP BY transaction_id
HAVING COUNT(*) > 1;

-- 3. Invalid or Dangling Pending Transaction Status Check (Expected: 0)
SELECT COUNT(*) AS invalid_status_count
FROM transactions
WHERE status NOT IN ('SUCCESS', 'FAILED', 'REJECTED');

-- 4. Broken Transfer Integrity Check (Expected: 0)
SELECT COUNT(*) AS broken_transfers
FROM transactions
WHERE type = 'TRANSFER'
  AND (source_account_id IS NULL
       OR destination_account_id IS NULL
       OR source_account_id = destination_account_id);

-- 5. Negative Account Balance Check (Expected: 0)
SELECT COUNT(*) AS negative_balance_accounts
FROM accounts
WHERE balance < 0;

-- 6. 1:1 Transaction vs. Audit Parity Check
SELECT
    (SELECT COUNT(*) FROM transactions WHERE status = 'SUCCESS') AS committed_txns,
    (SELECT COUNT(*) FROM transaction_audit WHERE result = 'SUCCESS') AS audit_success_rows,
    (SELECT COUNT(*) FROM failed_transactions) AS failed_tx_audit_rows;

-- 7. PostgreSQL Lock Contention & Deadlock Telemetry
SELECT
    datname,
    deadlocks,
    conflicts,
    xact_commit,
    xact_rollback
FROM pg_stat_database
WHERE datname = current_database();

-- 8. Index Plan Verification for V14 Fraud Failure Window Lookup
EXPLAIN (ANALYZE, BUFFERS)
SELECT COUNT(*)
FROM failed_transactions
WHERE account_id = 1
  AND created_at >= (CURRENT_TIMESTAMP - INTERVAL '10 minutes');
