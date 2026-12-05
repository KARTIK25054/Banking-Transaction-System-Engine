-- Composite and transactional lookup indexes to avoid sequential scans during high-concurrency fraud checks and audit queries.
CREATE INDEX IF NOT EXISTS idx_failed_tx_account_created ON failed_transactions(account_id, created_at);
CREATE INDEX IF NOT EXISTS idx_fraud_alerts_txn_id ON fraud_alerts(transaction_id);
CREATE INDEX IF NOT EXISTS idx_risk_assessments_txn_id ON risk_assessments(transaction_id);
