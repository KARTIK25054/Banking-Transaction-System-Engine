-- ==============================================================================
-- Banking Transaction System: V11 Enterprise Branch Manager Module Schema
-- Adds BRANCH_MANAGER role, 40 granular BRANCH_* permissions, branch operational
-- configuration, branch_manager_profiles, centralized maker-checker
-- branch_approval_requests, fraud_alert_escalations, employee_assignments, and
-- immutable branch_audit_logs while preserving full BANK_MANAGER compatibility.
-- ==============================================================================

-- 1. Introduce BRANCH_MANAGER Role
INSERT INTO roles (name, description) VALUES
('BRANCH_MANAGER', 'Assigned branch supervisor managing branch operations, staff, approvals, risk escalations, and reporting')
ON CONFLICT (name) DO NOTHING;

-- 2. Granular Branch Manager Permissions
INSERT INTO permissions (name, description) VALUES
('BRANCH_DASHBOARD_VIEW', 'View Branch Manager executive dashboard, KPIs, and operational panels'),
('BRANCH_DETAILS_VIEW', 'View assigned branch metadata, cash position, and operational config'),
('BRANCH_DETAILS_UPDATE', 'Update branch operating hours, thresholds, and operational status'),
('BRANCH_OPERATIONS_MANAGE', 'Manage daily branch operations and cash drawer oversight'),
('BRANCH_REPORT_VIEW', 'View daily, monthly, loan, employee, and risk reports for assigned branch'),
('BRANCH_EMPLOYEE_VIEW', 'View employees (Tellers, Loan Officers) assigned to the branch'),
('BRANCH_EMPLOYEE_ASSIGN', 'Assign customers, loan applications, or follow-ups to branch staff'),
('BRANCH_EMPLOYEE_UPDATE', 'Update branch staff assignments and shift allocations'),
('BRANCH_EMPLOYEE_PERFORMANCE_VIEW', 'Inspect branch teller and loan officer productivity telemetry'),
('BRANCH_EMPLOYEE_SUSPEND_REQUEST', 'Initiate employee suspension or access revocation request for HQ sign-off'),
('BRANCH_CUSTOMER_VIEW', 'Search and inspect branch customer profiles, accounts, and history'),
('BRANCH_CUSTOMER_UPDATE', 'Update branch customer relationship metadata and RM follow-ups'),
('BRANCH_KYC_REVIEW', 'Review and verify customer KYC status in assigned branch'),
('BRANCH_ACCOUNT_VIEW', 'Inspect branch accounts, status, limits, and activity history'),
('BRANCH_ACCOUNT_OPEN_APPROVE', 'Approve or reject branch account opening and activation requests'),
('BRANCH_ACCOUNT_FREEZE_APPROVE', 'Approve or reject branch account freeze requests with audit reason'),
('BRANCH_ACCOUNT_UNFREEZE_APPROVE', 'Approve or reject branch account unfreeze requests with audit reason'),
('BRANCH_ACCOUNT_CLOSURE_REVIEW', 'Review and decide branch account closure requests'),
('BRANCH_TRANSACTION_VIEW', 'Monitor branch transactions, receipts, and settlement outcomes'),
('BRANCH_TRANSACTION_MONITOR', 'Monitor high-value, failed, reversed, and flagged branch transactions'),
('BRANCH_TRANSACTION_APPROVE', 'Approve pending high-value transactions within delegated branch limit'),
('BRANCH_TRANSACTION_REVERSAL_APPROVE', 'Approve or reject branch transaction reversal requests'),
('BRANCH_CASH_POSITION_VIEW', 'Inspect branch vault and aggregate teller cash positions'),
('BRANCH_TELLER_CASH_MONITOR', 'Monitor individual teller drawers, opening/closing, and cash variances'),
('BRANCH_CASH_RECONCILIATION_REVIEW', 'Verify and approve end-of-day teller cash reconciliations and transfers'),
('BRANCH_LOAN_VIEW', 'Inspect all loan applications and active loans in assigned branch'),
('BRANCH_LOAN_REVIEW', 'Review loan officer credit assessments and supporting documents'),
('BRANCH_LOAN_APPROVE', 'Approve branch loan recommendations within delegated approval limit'),
('BRANCH_LOAN_REJECT', 'Reject branch loan applications with documented underwriting reasons'),
('BRANCH_LOAN_DISBURSEMENT_APPROVE', 'Authorize approved branch loan disbursements'),
('BRANCH_LOAN_REPAYMENT_VIEW', 'Monitor branch loan EMI schedules and repayment status'),
('BRANCH_LOAN_PORTFOLIO_VIEW', 'View branch loan portfolio distribution and overdue aging'),
('BRANCH_RISK_VIEW', 'View assigned branch risk posture, high-risk accounts, and alerts'),
('BRANCH_FRAUD_ALERT_VIEW', 'Review and acknowledge suspicious transaction fraud alerts in branch'),
('BRANCH_FRAUD_ALERT_ESCALATE', 'Escalate branch fraud alerts to Fraud Investigation / Risk HQ without altering evidence'),
('BRANCH_COMPLAINT_MANAGE', 'Manage, escalate, and resolve branch customer complaints and disputes'),
('BRANCH_AUDIT_VIEW', 'Inspect immutable branch audit trails, approvals, and staff activity'),
('BRANCH_COMPLIANCE_VIEW', 'Review branch KYC compliance, policy violations, and compliance summaries'),
('BRANCH_ANALYTICS_VIEW', 'Access branch trend charts, performance analytics, and cash trends'),
('BRANCH_REPORT_EXPORT', 'Export authorized branch operational and compliance CSV reports')
ON CONFLICT (name) DO NOTHING;

-- Grant BRANCH_MANAGER all 40 BRANCH_* permissions + operational oversight authorities
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name IN ('BRANCH_MANAGER', 'BANK_MANAGER')
  AND (
    p.name LIKE 'BRANCH\_%' ESCAPE '\'
    OR p.name IN (
        'CUSTOMER_VIEW', 'ACCOUNT_VIEW', 'ACCOUNT_BALANCE_VIEW', 'ACCOUNT_STATEMENT_VIEW',
        'TRANSACTION_VIEW', 'DAILY_REPORT_VIEW', 'KYC_VERIFY', 'APPROVAL_MANAGE',
        'REVERSAL_APPROVE', 'CASH_RECONCILIATION_VERIFY', 'CHEQUE_VIEW', 'CHEQUE_CLEAR',
        'SERVICE_REQUEST_CREATE', 'COMPLAINT_CREATE', 'COMPLAINT_RESOLVE',
        'LOAN_DASHBOARD_VIEW', 'LOAN_CUSTOMER_VIEW', 'LOAN_APPLICATION_VIEW',
        'LOAN_APPLICATION_REVIEW', 'LOAN_DOCUMENT_VIEW', 'LOAN_APPROVAL_VIEW',
        'LOAN_DISBURSEMENT_VIEW', 'LOAN_REPAYMENT_VIEW', 'LOAN_OVERDUE_MANAGE',
        'LOAN_PORTFOLIO_VIEW', 'LOAN_REPORT_VIEW', 'LOAN_FINAL_APPROVE',
        'LOAN_DISBURSEMENT_APPROVE', 'AUDIT_VIEW', 'PROFILE_VIEW', 'MFA_MANAGE'
    )
  )
ON CONFLICT DO NOTHING;

-- Grant ADMIN all newly introduced BRANCH_* permissions
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name = 'ADMIN' AND p.name LIKE 'BRANCH\_%' ESCAPE '\'
ON CONFLICT DO NOTHING;

-- Grant AUDITOR read-only branch audit/compliance view permissions
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name = 'AUDITOR' AND p.name IN (
    'BRANCH_DASHBOARD_VIEW', 'BRANCH_DETAILS_VIEW', 'BRANCH_EMPLOYEE_VIEW',
    'BRANCH_CUSTOMER_VIEW', 'BRANCH_ACCOUNT_VIEW', 'BRANCH_TRANSACTION_VIEW',
    'BRANCH_LOAN_VIEW', 'BRANCH_AUDIT_VIEW', 'BRANCH_COMPLIANCE_VIEW',
    'BRANCH_REPORT_VIEW', 'BRANCH_ANALYTICS_VIEW'
)
ON CONFLICT DO NOTHING;

-- 3. Extend Branches Table with Operational Configuration & Configurable Limits
ALTER TABLE branches
    ADD COLUMN IF NOT EXISTS operating_hours VARCHAR(80) NOT NULL DEFAULT 'Mon-Fri 09:30 - 16:30, Sat 09:30 - 13:00',
    ADD COLUMN IF NOT EXISTS operational_status VARCHAR(30) NOT NULL DEFAULT 'OPEN',
    ADD COLUMN IF NOT EXISTS vault_cash_balance NUMERIC(15, 2) NOT NULL DEFAULT 2500000.00,
    ADD COLUMN IF NOT EXISTS daily_cash_limit NUMERIC(15, 2) NOT NULL DEFAULT 5000000.00,
    ADD COLUMN IF NOT EXISTS high_value_txn_threshold NUMERIC(15, 2) NOT NULL DEFAULT 200000.00,
    ADD COLUMN IF NOT EXISTS delegated_loan_approval_limit NUMERIC(15, 2) NOT NULL DEFAULT 1000000.00,
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;

UPDATE branches SET vault_cash_balance = 3200000.00 WHERE branch_code = 'BR001' AND vault_cash_balance = 2500000.00;
UPDATE branches SET vault_cash_balance = 1850000.00 WHERE branch_code = 'BR002' AND vault_cash_balance = 2500000.00;

-- Allow ESCALATED status on fraud_alerts while preserving existing statuses & evidence
ALTER TABLE fraud_alerts DROP CONSTRAINT IF EXISTS chk_fraud_alert_status;
ALTER TABLE fraud_alerts ADD CONSTRAINT chk_fraud_alert_status
    CHECK (status IN ('NEW', 'UNDER_REVIEW', 'ESCALATED', 'RESOLVED', 'DISMISSED'));

-- 4. Seed Dedicated BR002 Branch Manager (sanjay_kapoor, Password: "password") & Align vikram_mehta on BR001
INSERT INTO users (username, email, password_hash, enabled) VALUES
('sanjay_kapoor', 'sanjay.kapoor@bank.internal', '$2a$10$dXJ3SW6G7P50lGmMkkmwe.20cQQubK3.HZWzG3YB1tlRy.fqvM/BG', TRUE)
ON CONFLICT (username) DO NOTHING;

-- vikram_mehta retains BANK_MANAGER for backward compatibility AND receives BRANCH_MANAGER on BR001
INSERT INTO user_roles (user_id, role_id)
SELECT u.id, r.id FROM users u, roles r WHERE u.username = 'vikram_mehta' AND r.name = 'BRANCH_MANAGER'
ON CONFLICT DO NOTHING;

INSERT INTO user_roles (user_id, role_id)
SELECT u.id, r.id FROM users u, roles r WHERE u.username = 'sanjay_kapoor' AND r.name = 'BRANCH_MANAGER'
ON CONFLICT DO NOTHING;

-- 5. Branch Manager Profiles Table
CREATE TABLE IF NOT EXISTS branch_manager_profiles (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    employee_id VARCHAR(32) NOT NULL UNIQUE,
    manager_id VARCHAR(32) NOT NULL UNIQUE,
    branch_id BIGINT NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    department VARCHAR(80) NOT NULL DEFAULT 'Branch Operations & Supervision',
    employment_status VARCHAR(25) NOT NULL DEFAULT 'ACTIVE',
    shift_status VARCHAR(25) NOT NULL DEFAULT 'ON_SHIFT',
    delegated_txn_limit NUMERIC(15, 2) NOT NULL DEFAULT 500000.00,
    delegated_loan_limit NUMERIC(15, 2) NOT NULL DEFAULT 1000000.00,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO branch_manager_profiles (user_id, employee_id, manager_id, branch_id, department, employment_status, shift_status, delegated_txn_limit, delegated_loan_limit)
SELECT u.id, 'EMP1010', 'BMGR101', b.id, 'Financial District Branch Supervision', 'ACTIVE', 'ON_SHIFT', 500000.00, 1000000.00
FROM users u, branches b WHERE u.username = 'vikram_mehta' AND b.branch_code = 'BR001'
ON CONFLICT (user_id) DO NOTHING;

INSERT INTO branch_manager_profiles (user_id, employee_id, manager_id, branch_id, department, employment_status, shift_status, delegated_txn_limit, delegated_loan_limit)
SELECT u.id, 'EMP1020', 'BMGR201', b.id, 'Bengaluru Tech Park Branch Supervision', 'ACTIVE', 'ON_SHIFT', 500000.00, 1000000.00
FROM users u, branches b WHERE u.username = 'sanjay_kapoor' AND b.branch_code = 'BR002'
ON CONFLICT (user_id) DO NOTHING;

CREATE INDEX IF NOT EXISTS idx_branch_mgr_profiles_branch ON branch_manager_profiles(branch_id);

-- 6. Centralized Branch Approval Requests (Maker-Checker Queue)
CREATE TABLE IF NOT EXISTS branch_approval_requests (
    id BIGSERIAL PRIMARY KEY,
    approval_ref VARCHAR(50) NOT NULL UNIQUE,
    branch_id BIGINT NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    request_type VARCHAR(50) NOT NULL,
    target_entity_type VARCHAR(40) NOT NULL,
    target_entity_ref VARCHAR(80) NOT NULL,
    customer_number VARCHAR(40),
    account_number VARCHAR(40),
    amount NUMERIC(15, 2),
    risk_level VARCHAR(20) NOT NULL DEFAULT 'LOW',
    status VARCHAR(25) NOT NULL DEFAULT 'PENDING',
    initiated_by VARCHAR(50) NOT NULL,
    submitted_notes VARCHAR(1000),
    supporting_doc_ref VARCHAR(255),
    reviewed_by VARCHAR(50),
    decision_reason VARCHAR(1000),
    escalated_to VARCHAR(50),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at TIMESTAMPTZ,
    CONSTRAINT chk_branch_approval_status CHECK (status IN ('PENDING', 'UNDER_REVIEW', 'APPROVED', 'REJECTED', 'ESCALATED', 'CANCELLED'))
);

CREATE INDEX IF NOT EXISTS idx_branch_approvals_branch_status ON branch_approval_requests(branch_id, status);

-- 7. Fraud Alert Escalations (Manager acknowledges & escalates; cannot alter evidence)
CREATE TABLE IF NOT EXISTS fraud_alert_escalations (
    id BIGSERIAL PRIMARY KEY,
    escalation_ref VARCHAR(50) NOT NULL UNIQUE,
    fraud_alert_id BIGINT NOT NULL REFERENCES fraud_alerts(id) ON DELETE CASCADE,
    branch_id BIGINT NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    action_type VARCHAR(30) NOT NULL DEFAULT 'ESCALATE',
    escalated_by VARCHAR(50) NOT NULL,
    escalated_to VARCHAR(60) NOT NULL DEFAULT 'FRAUD_INVESTIGATION_HQ',
    priority VARCHAR(20) NOT NULL DEFAULT 'HIGH',
    notes VARCHAR(1000) NOT NULL,
    status VARCHAR(25) NOT NULL DEFAULT 'OPEN',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_fraud_esc_branch ON fraud_alert_escalations(branch_id, status);

-- 8. Branch Employee Assignments & Relationship Workload
CREATE TABLE IF NOT EXISTS employee_assignments (
    id BIGSERIAL PRIMARY KEY,
    assignment_ref VARCHAR(50) NOT NULL UNIQUE,
    branch_id BIGINT NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    employee_username VARCHAR(50) NOT NULL,
    employee_role VARCHAR(30) NOT NULL,
    target_type VARCHAR(30) NOT NULL,
    target_ref VARCHAR(64) NOT NULL,
    assigned_by VARCHAR(50) NOT NULL,
    priority VARCHAR(20) NOT NULL DEFAULT 'NORMAL',
    status VARCHAR(25) NOT NULL DEFAULT 'ACTIVE',
    notes VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_emp_assignments_branch ON employee_assignments(branch_id, employee_username);

-- 9. Immutable Branch Audit Logs
CREATE TABLE IF NOT EXISTS branch_audit_logs (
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

CREATE INDEX IF NOT EXISTS idx_branch_audit_branch_created ON branch_audit_logs(branch_id, created_at DESC);

-- Seed sample branch approval items for BR001 & BR002 so the queue reflects realistic branch workflows
INSERT INTO branch_approval_requests (
    approval_ref, branch_id, request_type, target_entity_type, target_entity_ref,
    customer_number, account_number, amount, risk_level, status, initiated_by, submitted_notes
)
SELECT 'BR-APR-1001', b.id, 'ACCOUNT_OPENING', 'ACCOUNT_REQUEST', 'REQ-ACC-1001',
       'CUST1001', 'ACC1001', 25000.00, 'LOW', 'PENDING', 'rohan_kulkarni',
       'Walk-in customer requested secondary salary savings sub-account opening.'
FROM branches b WHERE b.branch_code = 'BR001'
ON CONFLICT (approval_ref) DO NOTHING;

INSERT INTO branch_approval_requests (
    approval_ref, branch_id, request_type, target_entity_type, target_entity_ref,
    customer_number, account_number, amount, risk_level, status, initiated_by, submitted_notes
)
SELECT 'BR-APR-1002', b.id, 'CASH_TRANSFER', 'VAULT_TRANSFER', 'CASH-TRF-1002',
       NULL, NULL, 150000.00, 'MEDIUM', 'PENDING', 'rohan_kulkarni',
       'Counter DRW-BR001-01 replenishment request for afternoon corporate payroll withdrawals.'
FROM branches b WHERE b.branch_code = 'BR001'
ON CONFLICT (approval_ref) DO NOTHING;

INSERT INTO branch_approval_requests (
    approval_ref, branch_id, request_type, target_entity_type, target_entity_ref,
    customer_number, account_number, amount, risk_level, status, initiated_by, submitted_notes
)
SELECT 'BR-APR-2001', b.id, 'ACCOUNT_ACTIVATION', 'ACCOUNT_REQUEST', 'ACC2101',
       'CUST2001', 'ACC2101', 42000.00, 'MEDIUM', 'PENDING', 'daniel_brooks',
       'Customer KYC verification submitted for Bengaluru Tech Park branch activation.'
FROM branches b WHERE b.branch_code = 'BR002'
ON CONFLICT (approval_ref) DO NOTHING;
