-- ==============================================================================
-- Banking Transaction System: V12 Enterprise Risk Analyst Module Schema
-- Adds 35 granular RISK_* permissions, risk_analyst_profiles (with branch scope),
-- customer_risk_profiles (explainable scoring), risk_investigations workspace,
-- risk_case_notes, risk_evidence, risk_rules catalog, risk_rule_change_requests,
-- risk_escalations, and immutable risk_audit_logs.
-- ==============================================================================

-- 1. Granular Risk Analyst Permissions
INSERT INTO permissions (name, description) VALUES
('RISK_DASHBOARD_VIEW', 'View Risk Analyst dashboard KPIs, distribution charts, and live telemetry'),
('RISK_ANALYTICS_VIEW', 'Access detailed risk trend analytics and behavior breakdowns'),
('RISK_ALERT_VIEW', 'View risk and suspicious transaction alert queues'),
('RISK_TRANSACTION_VIEW', 'Inspect monitored branch transactions and detection reasons'),
('RISK_TRANSACTION_MONITOR', 'Compare recent transaction activity against historical customer baselines'),
('RISK_TRANSACTION_FLAG', 'Manually flag suspicious transactions for risk investigation'),
('RISK_TRANSACTION_REVIEW', 'Record risk review outcomes and remarks on flagged transactions'),
('RISK_FRAUD_ALERT_VIEW', 'Inspect fraud alerts and underlying detection metadata'),
('RISK_FRAUD_ALERT_ASSIGN', 'Assign fraud alerts to authorized risk analysts'),
('RISK_FRAUD_ALERT_UPDATE', 'Move fraud alerts to UNDER_REVIEW, link related alerts, or close reviewed alerts'),
('RISK_FRAUD_ALERT_ESCALATE', 'Escalate high-severity alerts to Branch Managers or Compliance'),
('RISK_FALSE_POSITIVE_MARK', 'Dismiss alerts as false positives with mandatory documented justification'),
('RISK_CUSTOMER_VIEW', 'View customer risk profiles with policy-controlled contact masking'),
('RISK_CUSTOMER_ASSESS', 'Compute and record explainable customer risk score classifications'),
('RISK_CUSTOMER_RISK_HISTORY_VIEW', 'Inspect historical customer risk classification changes'),
('RISK_ACCOUNT_VIEW', 'Monitor branch accounts for dormancy, repeated alerts, or linked risks'),
('RISK_ACCOUNT_MONITOR', 'Analyze unusual account balance and velocity activity patterns'),
('RISK_ACCOUNT_RESTRICTION_REQUEST', 'Submit Maker-Checker account freeze or limit restriction recommendations'),
('RISK_CASE_VIEW', 'View assigned and branch-scoped risk investigation cases'),
('RISK_CASE_CREATE', 'Open formal investigation cases from transactions or alerts'),
('RISK_CASE_ASSIGN', 'Accept or assign risk investigation cases within authorized scope'),
('RISK_CASE_UPDATE', 'Transition investigation cases through authorized workflow states'),
('RISK_CASE_NOTE_ADD', 'Append timestamped investigative notes to cases'),
('RISK_CASE_EVIDENCE_UPLOAD', 'Upload and access secured investigation evidence artifacts'),
('RISK_CASE_ESCALATE', 'Escalate formal investigation cases to senior risk or compliance authority'),
('RISK_CASE_CLOSE', 'Submit findings and close resolved risk investigations'),
('RISK_LOAN_VIEW', 'Inspect branch loan applications for risk indicators and overdue telemetry'),
('RISK_LOAN_ASSESS', 'Evaluate loan verification anomalies and repayment risk indicators'),
('RISK_LOAN_ESCALATE', 'Escalate suspicious loan files to Branch Manager / Underwriting'),
('RISK_RULE_VIEW', 'Inspect detection rules, thresholds, and false-positive effectiveness metrics'),
('RISK_RULE_CHANGE_REQUEST', 'Submit controlled change proposals for detection rules (requires approval)'),
('RISK_RULE_CHANGE_APPROVE', 'Approve or reject production risk rule change proposals (Admin/Compliance only)'),
('RISK_REPORT_VIEW', 'Generate daily, weekly, monthly, alert, customer, and loan risk reports'),
('RISK_REPORT_EXPORT', 'Export masked risk reports to CSV'),
('RISK_AUDIT_VIEW', 'Inspect immutable risk activity and investigation audit trails')
ON CONFLICT (name) DO NOTHING;

-- Grant RISK_ANALYST operational permissions (explicitly EXCLUDES RISK_RULE_CHANGE_APPROVE)
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name = 'RISK_ANALYST' AND (
    (p.name LIKE 'RISK\_%' ESCAPE '\' AND p.name <> 'RISK_RULE_CHANGE_APPROVE')
    OR p.name IN ('AUDIT_VIEW', 'PROFILE_VIEW', 'MFA_MANAGE')
)
ON CONFLICT DO NOTHING;

-- Grant ADMIN all RISK_* permissions including RISK_RULE_CHANGE_APPROVE
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name = 'ADMIN' AND p.name LIKE 'RISK\_%' ESCAPE '\'
ON CONFLICT DO NOTHING;

-- Grant AUDITOR & BRANCH_MANAGER read-only visibility on Risk reports/audit/cases
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name IN ('AUDITOR', 'BRANCH_MANAGER', 'BANK_MANAGER') AND p.name IN (
    'RISK_DASHBOARD_VIEW', 'RISK_ALERT_VIEW', 'RISK_CASE_VIEW', 'RISK_RULE_VIEW', 'RISK_REPORT_VIEW', 'RISK_AUDIT_VIEW'
)
ON CONFLICT DO NOTHING;

-- 2. Seed BR002 Risk Analyst (arjun_rao, Password: "password") for multi-branch isolation
INSERT INTO users (username, email, password_hash, enabled) VALUES
('arjun_rao', 'arjun.rao@bank.internal', '$2a$10$dXJ3SW6G7P50lGmMkkmwe.20cQQubK3.HZWzG3YB1tlRy.fqvM/BG', TRUE)
ON CONFLICT (username) DO NOTHING;

INSERT INTO user_roles (user_id, role_id)
SELECT u.id, r.id FROM users u, roles r WHERE u.username = 'arjun_rao' AND r.name = 'RISK_ANALYST'
ON CONFLICT DO NOTHING;

-- 3. Risk Analyst Employee Profiles Table
CREATE TABLE IF NOT EXISTS risk_analyst_profiles (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    employee_id VARCHAR(32) NOT NULL UNIQUE,
    analyst_id VARCHAR(32) NOT NULL UNIQUE,
    branch_id BIGINT NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    department VARCHAR(80) NOT NULL DEFAULT 'Transaction & Financial Risk Surveillance',
    cross_branch_scope BOOLEAN NOT NULL DEFAULT FALSE,
    employment_status VARCHAR(25) NOT NULL DEFAULT 'ACTIVE',
    shift_status VARCHAR(25) NOT NULL DEFAULT 'ON_SHIFT',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO risk_analyst_profiles (user_id, employee_id, analyst_id, branch_id, department, cross_branch_scope, employment_status, shift_status)
SELECT u.id, 'EMP4010', 'RA401', b.id, 'Financial Crime & Risk Operations', FALSE, 'ACTIVE', 'ON_SHIFT'
FROM users u, branches b WHERE u.username = 'kavya_nair' AND b.branch_code = 'BR001'
ON CONFLICT (user_id) DO NOTHING;

INSERT INTO risk_analyst_profiles (user_id, employee_id, analyst_id, branch_id, department, cross_branch_scope, employment_status, shift_status)
SELECT u.id, 'EMP4011', 'RA402', b.id, 'Regional Bengaluru Risk Surveillance', FALSE, 'ACTIVE', 'ON_SHIFT'
FROM users u, branches b WHERE u.username = 'arjun_rao' AND b.branch_code = 'BR002'
ON CONFLICT (user_id) DO NOTHING;

CREATE INDEX IF NOT EXISTS idx_risk_analyst_profiles_branch ON risk_analyst_profiles(branch_id);

-- 4. Extend fraud_alerts Backward-Compatibly for Assignment, Category & False Positives
ALTER TABLE fraud_alerts
    ADD COLUMN IF NOT EXISTS alert_category VARCHAR(60) NOT NULL DEFAULT 'UNUSUAL_ACTIVITY',
    ADD COLUMN IF NOT EXISTS assigned_analyst VARCHAR(50),
    ADD COLUMN IF NOT EXISTS false_positive_reason VARCHAR(500),
    ADD COLUMN IF NOT EXISTS linked_alert_ids VARCHAR(255),
    ADD COLUMN IF NOT EXISTS recommended_action VARCHAR(120),
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;

CREATE INDEX IF NOT EXISTS idx_fraud_alerts_assigned_analyst ON fraud_alerts(assigned_analyst);

-- 5. Explainable Customer Risk Profiles
CREATE TABLE IF NOT EXISTS customer_risk_profiles (
    id BIGSERIAL PRIMARY KEY,
    customer_id BIGINT NOT NULL UNIQUE REFERENCES customers(id) ON DELETE CASCADE,
    branch_id BIGINT NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    risk_score INTEGER NOT NULL DEFAULT 15 CHECK (risk_score >= 0 AND risk_score <= 100),
    risk_level VARCHAR(20) NOT NULL DEFAULT 'LOW' CHECK (risk_level IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    kyc_risk_score INTEGER NOT NULL DEFAULT 0,
    velocity_risk_score INTEGER NOT NULL DEFAULT 0,
    amount_anomaly_score INTEGER NOT NULL DEFAULT 0,
    failed_txn_score INTEGER NOT NULL DEFAULT 0,
    alert_history_score INTEGER NOT NULL DEFAULT 0,
    login_anomaly_score INTEGER NOT NULL DEFAULT 0,
    explainable_factors TEXT NOT NULL,
    assessed_by VARCHAR(50) NOT NULL,
    assessed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_cust_risk_branch_level ON customer_risk_profiles(branch_id, risk_level);

-- 6. Risk Investigation Cases & Workspace Tables
CREATE TABLE IF NOT EXISTS risk_investigations (
    id BIGSERIAL PRIMARY KEY,
    case_id VARCHAR(50) NOT NULL UNIQUE,
    title VARCHAR(200) NOT NULL,
    customer_id BIGINT REFERENCES customers(id) ON DELETE SET NULL,
    account_id BIGINT REFERENCES accounts(id) ON DELETE SET NULL,
    branch_id BIGINT NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    linked_transaction_id VARCHAR(64),
    linked_alert_id BIGINT REFERENCES fraud_alerts(id) ON DELETE SET NULL,
    risk_category VARCHAR(60) NOT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'MEDIUM' CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    assigned_analyst VARCHAR(50),
    status VARCHAR(30) NOT NULL DEFAULT 'NEW' CHECK (status IN (
        'NEW', 'ASSIGNED', 'UNDER_INVESTIGATION', 'AWAITING_INFORMATION', 'ESCALATED', 'RESOLVED', 'CLOSED'
    )),
    findings TEXT,
    recommended_action VARCHAR(255),
    created_by VARCHAR(50) NOT NULL,
    deadline_at TIMESTAMPTZ,
    closed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_risk_inv_branch_status ON risk_investigations(branch_id, status);
CREATE INDEX IF NOT EXISTS idx_risk_inv_analyst ON risk_investigations(assigned_analyst);

CREATE TABLE IF NOT EXISTS risk_case_notes (
    id BIGSERIAL PRIMARY KEY,
    investigation_id BIGINT NOT NULL REFERENCES risk_investigations(id) ON DELETE CASCADE,
    author_username VARCHAR(50) NOT NULL,
    note_type VARCHAR(30) NOT NULL DEFAULT 'NOTE',
    content TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS risk_evidence (
    id BIGSERIAL PRIMARY KEY,
    evidence_id VARCHAR(64) NOT NULL UNIQUE,
    investigation_id BIGINT NOT NULL REFERENCES risk_investigations(id) ON DELETE CASCADE,
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    file_size BIGINT NOT NULL,
    storage_key VARCHAR(255) NOT NULL,
    uploaded_by VARCHAR(50) NOT NULL,
    description VARCHAR(500),
    uploaded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 7. Read-Only Risk Rules Catalog & Controlled Rule Change Requests
CREATE TABLE IF NOT EXISTS risk_rules (
    id BIGSERIAL PRIMARY KEY,
    rule_code VARCHAR(50) NOT NULL UNIQUE,
    rule_name VARCHAR(120) NOT NULL,
    description VARCHAR(500) NOT NULL,
    detection_category VARCHAR(60) NOT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'HIGH',
    threshold_summary VARCHAR(255) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    rule_owner VARCHAR(60) NOT NULL DEFAULT 'ENTERPRISE_RISK_COMMITTEE',
    updated_by VARCHAR(50) NOT NULL DEFAULT 'system_administrator',
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO risk_rules (rule_code, rule_name, description, detection_category, severity, threshold_summary, enabled, rule_owner) VALUES
('HIGH_AMOUNT_SINGLE_TXN', 'High Value Transaction Threshold', 'Flags single transaction exceeding configured high-value monitoring limit', 'UNUSUAL_AMOUNT', 'HIGH', 'Amount >= INR 2,00,000', TRUE, 'ENTERPRISE_RISK_COMMITTEE'),
('HIGH_VELOCITY_TRANSACTIONS', '60-Second Velocity Burst', 'Detects unusually rapid transaction bursts within a 60-second window', 'UNUSUAL_FREQUENCY', 'HIGH', '>= 3 txns in 60s', TRUE, 'FRAUD_ENGINEERING'),
('FREQUENT_DESTINATION_TRANSFER', 'Repeated Beneficiary Transfers', 'Flags repeated sequential transfers toward the same beneficiary account', 'SUSPICIOUS_BENEFICIARY', 'MEDIUM', '>= 3 transfers in short window', TRUE, 'FRAUD_ENGINEERING'),
('RAPID_REPEATED_FAILURES', 'Repeated Failed Transactions', 'Identifies repeated declined or failed attempts indicating probing or card misuse', 'REPEATED_FAILURES', 'HIGH', '>= 3 failed attempts', TRUE, 'FRAUD_ENGINEERING'),
('ADAPTIVE_DEVICE_IP_ANOMALY', 'Account Takeover Device & IP Drift', 'Scores unrecognized devices, new browser signatures, and session IP changes', 'ACCOUNT_TAKEOVER', 'CRITICAL', 'Composite AMFA score >= 50', TRUE, 'IAM_SECURITY_TEAM'),
('ADAPTIVE_FAILED_LOGIN_LOCKOUT', 'Multiple Failed Authentication Attempts', 'Flags brute-force authentication patterns prior to account lockout', 'FAILED_AUTHENTICATION', 'CRITICAL', '>= 5 failed logins', TRUE, 'IAM_SECURITY_TEAM')
ON CONFLICT (rule_code) DO NOTHING;

CREATE TABLE IF NOT EXISTS risk_rule_change_requests (
    id BIGSERIAL PRIMARY KEY,
    request_ref VARCHAR(50) NOT NULL UNIQUE,
    rule_id BIGINT NOT NULL REFERENCES risk_rules(id) ON DELETE RESTRICT,
    branch_id BIGINT NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    proposed_threshold VARCHAR(255) NOT NULL,
    proposed_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    justification VARCHAR(1000) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING_APPROVAL' CHECK (status IN ('PENDING_APPROVAL', 'APPROVED', 'REJECTED')),
    requested_by VARCHAR(50) NOT NULL,
    reviewed_by VARCHAR(50),
    review_notes VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at TIMESTAMPTZ
);

-- 8. Risk Escalations & Immutable Risk Audit Logs
CREATE TABLE IF NOT EXISTS risk_escalations (
    id BIGSERIAL PRIMARY KEY,
    escalation_ref VARCHAR(50) NOT NULL UNIQUE,
    branch_id BIGINT NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    entity_type VARCHAR(40) NOT NULL,
    entity_ref VARCHAR(80) NOT NULL,
    escalated_by VARCHAR(50) NOT NULL,
    escalated_to VARCHAR(60) NOT NULL,
    priority VARCHAR(20) NOT NULL DEFAULT 'HIGH',
    reason VARCHAR(1000) NOT NULL,
    status VARCHAR(25) NOT NULL DEFAULT 'OPEN',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS risk_audit_logs (
    id BIGSERIAL PRIMARY KEY,
    audit_id VARCHAR(64) NOT NULL UNIQUE,
    branch_id BIGINT NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    actor_username VARCHAR(50) NOT NULL,
    actor_role VARCHAR(40) NOT NULL,
    action_type VARCHAR(60) NOT NULL,
    entity_type VARCHAR(40) NOT NULL,
    entity_ref VARCHAR(80),
    outcome VARCHAR(25) NOT NULL DEFAULT 'SUCCESS',
    reason VARCHAR(1000),
    details TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_risk_audit_branch_created ON risk_audit_logs(branch_id, created_at DESC);

-- Seed sample explainable customer risk profiles & starter investigation cases
INSERT INTO customer_risk_profiles (customer_id, branch_id, risk_score, risk_level, kyc_risk_score, velocity_risk_score, amount_anomaly_score, failed_txn_score, alert_history_score, login_anomaly_score, explainable_factors, assessed_by)
SELECT c.id, c.branch_id, 20, 'LOW', 0, 10, 10, 0, 0, 0,
       'KYC verified; routine salary inflows & scheduled EMI payments within normal historical bounds.', 'kavya_nair'
FROM customers c WHERE c.customer_number = 'CUST1001'
ON CONFLICT (customer_id) DO NOTHING;

INSERT INTO customer_risk_profiles (customer_id, branch_id, risk_score, risk_level, kyc_risk_score, velocity_risk_score, amount_anomaly_score, failed_txn_score, alert_history_score, login_anomaly_score, explainable_factors, assessed_by)
SELECT c.id, c.branch_id, 55, 'HIGH', 30, 10, 15, 0, 0, 0,
       'Customer KYC status PENDING (+30); initial cross-branch account activation flagged for enhanced due diligence.', 'arjun_rao'
FROM customers c WHERE c.customer_number = 'CUST2001'
ON CONFLICT (customer_id) DO NOTHING;

INSERT INTO risk_investigations (case_id, title, customer_id, branch_id, risk_category, severity, assigned_analyst, status, findings, created_by)
SELECT 'CASE-BR1-1001', 'Velocity & High-Value Baseline Calibration', c.id, c.branch_id,
       'UNUSUAL_FREQUENCY', 'MEDIUM', 'kavya_nair', 'UNDER_INVESTIGATION',
       'Inspecting recurring branch transfers & verifying beneficiary continuity.', 'kavya_nair'
FROM customers c WHERE c.customer_number = 'CUST1001'
ON CONFLICT (case_id) DO NOTHING;

INSERT INTO risk_investigations (case_id, title, customer_id, branch_id, risk_category, severity, assigned_analyst, status, findings, created_by)
SELECT 'CASE-BR2-2001', 'Pending KYC Onboarding Due Diligence', c.id, c.branch_id,
       'KYC_ANOMALY', 'HIGH', 'arjun_rao', 'ASSIGNED',
       'Pending KYC verification on new BR002 account ACC2101.', 'arjun_rao'
FROM customers c WHERE c.customer_number = 'CUST2001'
ON CONFLICT (case_id) DO NOTHING;
