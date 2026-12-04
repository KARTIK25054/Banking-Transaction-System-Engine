-- ==============================================================================
-- Apex Banking System: V13 Enterprise System Administrator Module Schema
-- Adds SYSTEM_ADMIN role, custom role hierarchy metadata, user lifecycle fields,
-- 46 granular SYSTEM_* permissions, system_admin_profiles (primary & delegated),
-- live user_sessions, system_configurations & configuration_change_requests,
-- system_announcements, notification_templates, integration_configurations,
-- security_incidents, privileged_access_requests, backup_executions,
-- recovery_requests, and immutable append-only system_audit_logs.
-- ==============================================================================

-- 1. Extend roles table for system vs custom role hierarchy
ALTER TABLE roles ADD COLUMN IF NOT EXISTS is_system_role BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE roles ADD COLUMN IF NOT EXISTS hierarchy_level INT NOT NULL DEFAULT 10;
ALTER TABLE roles ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE roles ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;

-- 2. Extend users table with enterprise account lifecycle fields (synced with enabled)
ALTER TABLE users ADD COLUMN IF NOT EXISTS status VARCHAR(25) NOT NULL DEFAULT 'ACTIVE';
ALTER TABLE users ADD COLUMN IF NOT EXISTS suspended_reason VARCHAR(500);
ALTER TABLE users ADD COLUMN IF NOT EXISTS suspended_at TIMESTAMPTZ;
ALTER TABLE users ADD COLUMN IF NOT EXISTS last_login_at TIMESTAMPTZ;
ALTER TABLE users ADD COLUMN IF NOT EXISTS verification_status VARCHAR(25) NOT NULL DEFAULT 'VERIFIED';
ALTER TABLE users ADD COLUMN IF NOT EXISTS created_by VARCHAR(50);
ALTER TABLE users ADD COLUMN IF NOT EXISTS updated_by VARCHAR(50);

UPDATE users SET status = CASE WHEN enabled THEN 'ACTIVE' ELSE 'INACTIVE' END
WHERE status IS NULL OR status = '';

-- 3. Insert SYSTEM_ADMIN role and standardize hierarchy levels across existing roles
INSERT INTO roles (name, description, is_system_role, hierarchy_level) VALUES
('SYSTEM_ADMIN', 'Enterprise System Administrator overseeing IT operations, security, configuration, monitoring, and identity access without financial approval authority', TRUE, 95)
ON CONFLICT (name) DO NOTHING;

UPDATE roles SET hierarchy_level = 100, is_system_role = TRUE WHERE name = 'ADMIN';
UPDATE roles SET hierarchy_level = 95,  is_system_role = TRUE WHERE name = 'SYSTEM_ADMIN';
UPDATE roles SET hierarchy_level = 80,  is_system_role = TRUE WHERE name IN ('BRANCH_MANAGER', 'BANK_MANAGER');
UPDATE roles SET hierarchy_level = 70,  is_system_role = TRUE WHERE name = 'RISK_ANALYST';
UPDATE roles SET hierarchy_level = 60,  is_system_role = TRUE WHERE name = 'AUDITOR';
UPDATE roles SET hierarchy_level = 50,  is_system_role = TRUE WHERE name = 'LOAN_OFFICER';
UPDATE roles SET hierarchy_level = 40,  is_system_role = TRUE WHERE name = 'TELLER';
UPDATE roles SET hierarchy_level = 10,  is_system_role = TRUE WHERE name = 'CUSTOMER';

-- 4. Granular SYSTEM_* Permissions (strictly technical, no financial transaction/loan approval powers)
INSERT INTO permissions (name, description) VALUES
('SYSTEM_DASHBOARD_VIEW', 'View System Administrator dashboard KPIs, activity analytics, and pending tasks'),
('SYSTEM_HEALTH_VIEW', 'Inspect live Actuator, database, auth, and integration component health'),
('SYSTEM_ANALYTICS_VIEW', 'Inspect system usage, authentication, API performance, and user analytics'),
('SYSTEM_USER_VIEW', 'Search and view user metadata without exposing credentials, OTPs, or secrets'),
('SYSTEM_USER_CREATE', 'Create authorized employee and technical operator accounts'),
('SYSTEM_USER_UPDATE', 'Update employee account attributes and verification status'),
('SYSTEM_USER_ACTIVATE', 'Activate inactive user accounts'),
('SYSTEM_USER_SUSPEND', 'Suspend non-last-admin accounts with documented reason'),
('SYSTEM_USER_UNLOCK', 'Unlock locked user accounts following approved recovery procedures'),
('SYSTEM_USER_SESSION_REVOKE', 'Force-revoke active JWT user sessions immediately'),
('SYSTEM_ROLE_VIEW', 'View all built-in and custom roles and hierarchy metadata'),
('SYSTEM_ROLE_CREATE', 'Create custom technical/operational roles'),
('SYSTEM_ROLE_UPDATE', 'Edit custom role metadata and non-financial permissions'),
('SYSTEM_ROLE_ASSIGN', 'Assign roles to employees with separation-of-duties enforcement'),
('SYSTEM_ROLE_REVOKE', 'Revoke assigned roles while preventing last-admin or self-lockout'),
('SYSTEM_PERMISSION_VIEW', 'View permission catalog and full role-permission matrix'),
('SYSTEM_PERMISSION_UPDATE', 'Update permission assignments on custom roles under reauthentication'),
('SYSTEM_BRANCH_VIEW', 'View bank branch technical configuration and usage overview'),
('SYSTEM_BRANCH_CREATE', 'Provision new branch technical records'),
('SYSTEM_BRANCH_UPDATE', 'Update branch technical metadata and operational configuration'),
('SYSTEM_BRANCH_ACTIVATE', 'Enable branch system access'),
('SYSTEM_BRANCH_DEACTIVATE', 'Disable branch system access'),
('SYSTEM_CONFIG_VIEW', 'View categorized system configuration parameters (secrets masked)'),
('SYSTEM_CONFIG_UPDATE', 'Update general, regional, and notification configurations'),
('SYSTEM_SECURITY_CONFIG_UPDATE', 'Propose/approve sensitive security, password, and MFA policy changes'),
('SYSTEM_FEATURE_FLAG_MANAGE', 'Toggle application feature flags with audit logging'),
('SYSTEM_SECURITY_VIEW', 'Access Security Dashboard, policy views, and incident triage queues'),
('SYSTEM_LOGIN_ACTIVITY_VIEW', 'Inspect failed logins, suspicious attempts, and authentication history'),
('SYSTEM_SESSION_VIEW', 'Monitor active authenticated sessions across the system'),
('SYSTEM_SECURITY_INCIDENT_MANAGE', 'Open, investigate, contain, and resolve technical security incidents'),
('SYSTEM_MONITORING_VIEW', 'View live JVM CPU, heap memory, disk, HTTP throughput, and error rate telemetry'),
('SYSTEM_API_HEALTH_VIEW', 'Inspect Actuator HTTP request latency and API availability metrics'),
('SYSTEM_DATABASE_HEALTH_VIEW', 'Inspect PostgreSQL health and HikariCP connection pool metrics'),
('SYSTEM_LOG_VIEW', 'Inspect application diagnostics and outbox job execution status'),
('SYSTEM_AUDIT_VIEW', 'View immutable append-only system audit logs and change history'),
('SYSTEM_AUDIT_EXPORT', 'Export filtered immutable audit reports'),
('SYSTEM_INTEGRATION_VIEW', 'View external service health, webhooks, and masked integration configs'),
('SYSTEM_INTEGRATION_CONFIGURE', 'Update non-secret integration endpoints and webhook settings'),
('SYSTEM_API_CONFIGURE', 'Update API gateway timeouts and rate-limit configurations'),
('SYSTEM_BACKUP_VIEW', 'View database backup execution history, checksums, and DR status'),
('SYSTEM_BACKUP_INITIATE', 'Trigger authorized PostgreSQL backup execution via configured tooling'),
('SYSTEM_RECOVERY_REQUEST', 'Submit audited point-in-time recovery request'),
('SYSTEM_RECOVERY_APPROVE', 'Approve or reject production recovery requests (Primary System Admin)'),
('SYSTEM_NOTIFICATION_MANAGE', 'Manage email/SMS/push notification templates and monitor delivery failures'),
('SYSTEM_ANNOUNCEMENT_CREATE', 'Publish system-wide operational announcements'),
('SYSTEM_MAINTENANCE_MANAGE', 'Schedule maintenance windows and control maintenance mode with reauthentication'),
('SYSTEM_PROFILE_VIEW', 'View System Administrator profile metadata')
ON CONFLICT (name) DO NOTHING;

-- Map SYSTEM_* permissions to SYSTEM_ADMIN (all technical ops; excludes banking financial powers)
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name = 'SYSTEM_ADMIN' AND (
    p.name LIKE 'SYSTEM\_%' ESCAPE '\'
    OR p.name IN ('PROFILE_VIEW', 'MFA_MANAGE')
)
ON CONFLICT DO NOTHING;

-- Also grant ADMIN all SYSTEM_* permissions for backward compatibility
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.name = 'ADMIN' AND p.name LIKE 'SYSTEM\_%' ESCAPE '\'
ON CONFLICT DO NOTHING;

-- 5. System Admin Profiles Table (Primary vs Delegated tier & MFA enforcement tracking)
CREATE TABLE IF NOT EXISTS system_admin_profiles (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    employee_id VARCHAR(32) NOT NULL UNIQUE,
    admin_id VARCHAR(32) NOT NULL UNIQUE,
    department VARCHAR(80) NOT NULL DEFAULT 'Enterprise Platform Operations & Cybersecurity',
    admin_tier VARCHAR(40) NOT NULL DEFAULT 'DELEGATED_SYSTEM_ADMIN',
    mfa_enforced BOOLEAN NOT NULL DEFAULT TRUE,
    is_primary_admin BOOLEAN NOT NULL DEFAULT FALSE,
    shift_status VARCHAR(25) NOT NULL DEFAULT 'ON_SHIFT',
    delegated_notes VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_sys_admin_tier CHECK (admin_tier IN ('PRIMARY_SYSTEM_ADMIN', 'DELEGATED_SYSTEM_ADMIN'))
);

-- Seed Primary & Delegated System Administrator users (password: "password")
INSERT INTO users (username, email, password_hash, enabled, status, verification_status, created_by) VALUES
('nisha_deshmukh', 'nisha.deshmukh@apexbank.com', '$2a$10$dXJ3SW6G7P50lGmMkkmwe.20cQQubK3.HZWzG3YB1tlRy.fqvM/BG', TRUE, 'ACTIVE', 'VERIFIED', 'SYSTEM_SEED'),
('kabir_sen',      'kabir.sen@apexbank.com',      '$2a$10$dXJ3SW6G7P50lGmMkkmwe.20cQQubK3.HZWzG3YB1tlRy.fqvM/BG', TRUE, 'ACTIVE', 'VERIFIED', 'SYSTEM_SEED')
ON CONFLICT (username) DO NOTHING;

INSERT INTO user_roles (user_id, role_id)
SELECT u.id, r.id FROM users u, roles r
WHERE u.username IN ('nisha_deshmukh', 'kabir_sen') AND r.name = 'SYSTEM_ADMIN'
ON CONFLICT DO NOTHING;

INSERT INTO system_admin_profiles (user_id, employee_id, admin_id, department, admin_tier, mfa_enforced, is_primary_admin, delegated_notes)
SELECT u.id, 'EMP9001', 'SYSADM01', 'Core Banking Infrastructure & Security', 'PRIMARY_SYSTEM_ADMIN', TRUE, TRUE,
       'Full technical administration, role/security governance, recovery sign-off, zero financial authority'
FROM users u WHERE u.username = 'nisha_deshmukh'
ON CONFLICT (user_id) DO NOTHING;

INSERT INTO system_admin_profiles (user_id, employee_id, admin_id, department, admin_tier, mfa_enforced, is_primary_admin, delegated_notes)
SELECT u.id, 'EMP9002', 'SYSADM02', 'Application Support & Operations', 'DELEGATED_SYSTEM_ADMIN', TRUE, FALSE,
       'Delegated user/branch/monitoring ops; restricted from security policy weakening, custom role mutations, or recovery approvals'
FROM users u WHERE u.username = 'kabir_sen'
ON CONFLICT (user_id) DO NOTHING;

-- 6. Active User Sessions (Enables genuine JWT tracking and session revocation)
CREATE TABLE IF NOT EXISTS user_sessions (
    id BIGSERIAL PRIMARY KEY,
    session_id VARCHAR(64) NOT NULL UNIQUE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    username VARCHAR(50) NOT NULL,
    ip_address VARCHAR(64),
    user_agent VARCHAR(255),
    device_id VARCHAR(64),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    issued_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMPTZ NOT NULL,
    last_activity_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    revoked_by VARCHAR(50),
    revoked_at TIMESTAMPTZ,
    revoke_reason VARCHAR(500),
    CONSTRAINT chk_user_session_status CHECK (status IN ('ACTIVE', 'REVOKED', 'EXPIRED'))
);
CREATE INDEX IF NOT EXISTS idx_user_sessions_user_status ON user_sessions(user_id, status);
CREATE INDEX IF NOT EXISTS idx_user_sessions_expires ON user_sessions(expires_at);

-- 7. System Configurations & Maker-Checker Change Requests (Zero plaintext secrets)
CREATE TABLE IF NOT EXISTS system_configurations (
    id BIGSERIAL PRIMARY KEY,
    config_key VARCHAR(100) NOT NULL UNIQUE,
    category VARCHAR(40) NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    current_value VARCHAR(500) NOT NULL,
    previous_value VARCHAR(500),
    value_type VARCHAR(25) NOT NULL DEFAULT 'STRING',
    sensitive BOOLEAN NOT NULL DEFAULT FALSE,
    requires_approval BOOLEAN NOT NULL DEFAULT FALSE,
    editable BOOLEAN NOT NULL DEFAULT TRUE,
    description VARCHAR(500),
    updated_by VARCHAR(50) DEFAULT 'SYSTEM',
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS configuration_change_requests (
    id BIGSERIAL PRIMARY KEY,
    request_ref VARCHAR(64) NOT NULL UNIQUE,
    config_key VARCHAR(100) NOT NULL,
    category VARCHAR(40) NOT NULL,
    previous_value VARCHAR(500),
    proposed_value VARCHAR(500) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING_APPROVAL',
    requested_by VARCHAR(50) NOT NULL,
    reviewed_by VARCHAR(50),
    review_notes VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at TIMESTAMPTZ,
    CONSTRAINT chk_cfg_change_status CHECK (status IN ('PENDING_APPROVAL', 'APPROVED', 'REJECTED', 'ROLLED_BACK'))
);

INSERT INTO system_configurations (config_key, category, display_name, current_value, previous_value, value_type, sensitive, requires_approval, editable, description, updated_by) VALUES
('app.name',                          'GENERAL',      'Application Title',             'Apex Banking Transaction Engine', 'Apex Banking Transaction Engine', 'STRING',  FALSE, FALSE, TRUE,  'Primary platform display name across headers and notifications', 'SYSTEM'),
('app.environment',                   'GENERAL',      'Runtime Environment Label',     'DEVELOPMENT',                     'DEVELOPMENT',                     'STRING',  FALSE, TRUE,  FALSE, 'Explicit runtime badge preventing dev/prod confusion',           'SYSTEM'),
('app.maintenance_mode',              'MAINTENANCE',  'Maintenance Mode Active',       'false',                           'false',                           'BOOLEAN', TRUE,  TRUE,  TRUE,  'Restricts non-admin traffic during planned upgrades',            'SYSTEM'),
('app.maintenance_window_banner',     'MAINTENANCE',  'Scheduled Maintenance Banner',  'None scheduled',                  'None scheduled',                  'STRING',  FALSE, FALSE, TRUE,  'Public announcement banner for scheduled downtime',              'SYSTEM'),
('security.password_min_length',      'SECURITY',     'Minimum Password Length',       '10',                              '10',                              'INTEGER', TRUE,  TRUE,  TRUE,  'Minimum character length enforced on password updates',          'SYSTEM'),
('security.password_require_special', 'SECURITY',     'Require Special Characters',    'true',                            'true',                            'BOOLEAN', TRUE,  TRUE,  TRUE,  'Mandates non-alphanumeric symbol in new passwords',              'SYSTEM'),
('security.max_failed_login_attempts','SECURITY',     'Max Failed Login Attempts',     '5',                               '5',                               'INTEGER', TRUE,  TRUE,  TRUE,  'Lockout threshold enforced by Adaptive MFA guard',               'SYSTEM'),
('security.lockout_duration_minutes', 'SECURITY',     'Account Lockout Minutes',       '15',                              '15',                              'INTEGER', TRUE,  TRUE,  TRUE,  'Automatic lockout window duration after failed auth',            'SYSTEM'),
('session.jwt_expiration_minutes',    'SESSION',      'Session JWT Lifetime (min)',    '1440',                            '1440',                            'INTEGER', TRUE,  TRUE,  TRUE,  'Maximum JWT session validity duration in minutes',               'SYSTEM'),
('session.idle_timeout_minutes',      'SESSION',      'Admin Idle Timeout (min)',      '30',                              '30',                              'INTEGER', TRUE,  FALSE, TRUE,  'UI idle warning & re-verification interval',                     'SYSTEM'),
('mfa.enforce_for_admins',            'MFA',          'Enforce Admin Step-Up MFA',     'true',                            'true',                            'BOOLEAN', TRUE,  TRUE,  TRUE,  'Requires step-up reauth/MFA on privileged admin changes',        'SYSTEM'),
('mfa.high_value_threshold_inr',      'MFA',          'Adaptive MFA Transfer Floor',   '25000',                           '25000',                           'INTEGER', TRUE,  TRUE,  TRUE,  'INR threshold requiring customer step-up challenge',             'SYSTEM'),
('notification.email_enabled',        'NOTIFICATION', 'SMTP Email Dispatch Enabled',   'true',                            'true',                            'BOOLEAN', FALSE, FALSE, TRUE,  'Enables outbound email dispatch through outbox worker',          'SYSTEM'),
('notification.sms_enabled',          'NOTIFICATION', 'SMS Gateway Enabled',           'false',                           'false',                           'BOOLEAN', FALSE, FALSE, TRUE,  'Toggle for SMS alert channel when provider configured',          'SYSTEM'),
('api.rate_limit_rpm',                'API',          'API Global Rate Limit (RPM)',   '300',                             '300',                             'INTEGER', FALSE, TRUE,  TRUE,  'Requests per minute ceiling for external clients',               'SYSTEM'),
('regional.timezone',                 'REGIONAL',     'System Audit Timezone',         'Asia/Kolkata',                    'Asia/Kolkata',                    'STRING',  FALSE, FALSE, TRUE,  'Display timezone for system reports and audit exports',          'SYSTEM'),
('regional.date_format',              'REGIONAL',     'Standard Date Format',          'YYYY-MM-DD HH:mm:ss',             'YYYY-MM-DD HH:mm:ss',             'STRING',  FALSE, FALSE, TRUE,  'Canonical timestamp formatting across logs',                     'SYSTEM'),
('feature.loan_self_service',         'FEATURE_FLAG', 'Customer Self-Service Loans',   'true',                            'true',                            'BOOLEAN', FALSE, FALSE, TRUE,  'Enables retail online loan application workflow',                'SYSTEM'),
('feature.realtime_ws_alerts',        'FEATURE_FLAG', 'STOMP WebSocket Live Alerts',   'true',                            'true',                            'BOOLEAN', FALSE, FALSE, TRUE,  'Enables real-time STOMP WebSocket alert delivery',               'SYSTEM')
ON CONFLICT (config_key) DO NOTHING;

-- 8. Announcements, Notification Templates, & Integrations (masked secret refs only)
CREATE TABLE IF NOT EXISTS system_announcements (
    id BIGSERIAL PRIMARY KEY,
    announcement_id VARCHAR(64) NOT NULL UNIQUE,
    title VARCHAR(150) NOT NULL,
    message VARCHAR(1000) NOT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'INFO',
    target_audience VARCHAR(40) NOT NULL DEFAULT 'ALL_USERS',
    active BOOLEAN NOT NULL DEFAULT TRUE,
    starts_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ends_at TIMESTAMPTZ,
    created_by VARCHAR(50) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS notification_templates (
    id BIGSERIAL PRIMARY KEY,
    template_code VARCHAR(64) NOT NULL UNIQUE,
    channel VARCHAR(20) NOT NULL,
    subject VARCHAR(180) NOT NULL,
    body_template TEXT NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    updated_by VARCHAR(50) DEFAULT 'SYSTEM',
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_notif_tpl_channel CHECK (channel IN ('EMAIL', 'SMS', 'PUSH', 'IN_APP'))
);

INSERT INTO notification_templates (template_code, channel, subject, body_template, enabled) VALUES
('LOGIN_OTP_CHALLENGE', 'EMAIL', 'Apex Bank Verification Code', 'Your one-time verification code is {{OTP}}. Never share this code with bank staff.', TRUE),
('PASSWORD_CHANGED',    'EMAIL', 'Security Alert: Password Updated', 'Your Apex Bank account password was changed at {{TIMESTAMP}}. If unauthorized, contact security immediately.', TRUE),
('MAINTENANCE_NOTICE',  'IN_APP','Scheduled Platform Maintenance', 'Core banking services will undergo maintenance from {{START_TIME}} to {{END_TIME}}.', TRUE),
('LOW_DISK_WARNING',    'EMAIL', 'Infrastructure Warning: Storage Threshold', 'Disk usage on node {{HOST}} reached {{PERCENT}}%.', TRUE)
ON CONFLICT (template_code) DO NOTHING;

CREATE TABLE IF NOT EXISTS integration_configurations (
    id BIGSERIAL PRIMARY KEY,
    integration_code VARCHAR(64) NOT NULL UNIQUE,
    service_name VARCHAR(120) NOT NULL,
    integration_type VARCHAR(40) NOT NULL,
    endpoint_url VARCHAR(255) NOT NULL,
    auth_mode VARCHAR(40) NOT NULL DEFAULT 'ENV_SECRET_REF',
    secret_masked_ref VARCHAR(120) NOT NULL DEFAULT 'ENV:UNSET (****)',
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    health_status VARCHAR(25) NOT NULL DEFAULT 'UNKNOWN',
    last_checked_at TIMESTAMPTZ,
    latency_ms BIGINT,
    failure_count INT NOT NULL DEFAULT 0,
    updated_by VARCHAR(50) DEFAULT 'SYSTEM',
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO integration_configurations (integration_code, service_name, integration_type, endpoint_url, auth_mode, secret_masked_ref, enabled, health_status) VALUES
('POSTGRES_PRIMARY',   'PostgreSQL Primary Database',  'DATABASE',       'jdbc:postgresql://postgres:5432/banking_db', 'ENV_CREDENTIALS', 'ENV:SPRING_DATASOURCE_PASSWORD (****)', TRUE,  'OPERATIONAL'),
('ACTUATOR_PROMETHEUS','Spring Boot Actuator / Micrometer','METRICS',    '/actuator/prometheus',                       'INTERNAL_ENDPOINT','N/A (No Secret Required)',            TRUE,  'OPERATIONAL'),
('SMTP_MAIL_RELAY',    'Outbound SMTP Notification Relay','EMAIL',       'smtp://configured-via-SPRING_MAIL_HOST',     'ENV_SECRET_REF',  'ENV:SPRING_MAIL_PASSWORD (****)',      FALSE, 'UNKNOWN'),
('CORE_WEBHOOK_BUS',   'Compliance & Ops Event Webhook','WEBHOOK',       'https://hooks.bank.internal/events',         'HMAC_ENV_SECRET', 'ENV:WEBHOOK_SIGNING_KEY (****)',       FALSE, 'UNKNOWN')
ON CONFLICT (integration_code) DO NOTHING;

-- 9. Security Incidents, Privileged Access Requests, Backups, Recovery & Immutable Audit Logs
CREATE TABLE IF NOT EXISTS security_incidents (
    id BIGSERIAL PRIMARY KEY,
    incident_id VARCHAR(64) NOT NULL UNIQUE,
    title VARCHAR(200) NOT NULL,
    category VARCHAR(50) NOT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    status VARCHAR(30) NOT NULL DEFAULT 'OPEN',
    affected_username VARCHAR(50),
    source_ip VARCHAR(64),
    description VARCHAR(1500) NOT NULL,
    resolution_notes VARCHAR(1000),
    reported_by VARCHAR(50) NOT NULL,
    assigned_to VARCHAR(50),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_sec_inc_severity CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT chk_sec_inc_status CHECK (status IN ('OPEN', 'INVESTIGATING', 'CONTAINED', 'RESOLVED', 'CLOSED'))
);

CREATE TABLE IF NOT EXISTS privileged_access_requests (
    id BIGSERIAL PRIMARY KEY,
    request_ref VARCHAR(64) NOT NULL UNIQUE,
    request_type VARCHAR(50) NOT NULL,
    target_username VARCHAR(50) NOT NULL,
    target_role_name VARCHAR(60),
    reason VARCHAR(500) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING_APPROVAL',
    requested_by VARCHAR(50) NOT NULL,
    approved_by VARCHAR(50),
    review_notes VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at TIMESTAMPTZ,
    CONSTRAINT chk_priv_req_status CHECK (status IN ('PENDING_APPROVAL', 'APPROVED', 'REJECTED'))
);

CREATE TABLE IF NOT EXISTS backup_executions (
    id BIGSERIAL PRIMARY KEY,
    backup_id VARCHAR(64) NOT NULL UNIQUE,
    backup_type VARCHAR(40) NOT NULL DEFAULT 'POSTGRES_LOGICAL_DUMP',
    storage_location VARCHAR(255) NOT NULL,
    trigger_mode VARCHAR(30) NOT NULL DEFAULT 'MANUAL',
    status VARCHAR(30) NOT NULL DEFAULT 'NOT_CONFIGURED',
    size_bytes BIGINT,
    checksum_sha256 VARCHAR(128),
    error_message VARCHAR(1000),
    initiated_by VARCHAR(50) NOT NULL,
    verified_by VARCHAR(50),
    started_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMPTZ,
    CONSTRAINT chk_backup_status CHECK (status IN ('NOT_CONFIGURED', 'RUNNING', 'COMPLETED', 'FAILED', 'VERIFIED'))
);

CREATE TABLE IF NOT EXISTS recovery_requests (
    id BIGSERIAL PRIMARY KEY,
    request_ref VARCHAR(64) NOT NULL UNIQUE,
    backup_id VARCHAR(64) NOT NULL,
    target_environment VARCHAR(40) NOT NULL DEFAULT 'STAGING',
    reason VARCHAR(500) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING_APPROVAL',
    requested_by VARCHAR(50) NOT NULL,
    approved_by VARCHAR(50),
    review_notes VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at TIMESTAMPTZ,
    CONSTRAINT chk_recovery_req_status CHECK (status IN ('PENDING_APPROVAL', 'APPROVED', 'REJECTED', 'FAILED', 'EXECUTED'))
);

CREATE TABLE IF NOT EXISTS system_audit_logs (
    id BIGSERIAL PRIMARY KEY,
    audit_id VARCHAR(64) NOT NULL UNIQUE,
    correlation_id VARCHAR(64),
    actor_username VARCHAR(50) NOT NULL,
    actor_role VARCHAR(50) NOT NULL,
    action_type VARCHAR(64) NOT NULL,
    module VARCHAR(40) NOT NULL,
    resource_type VARCHAR(50) NOT NULL,
    resource_id VARCHAR(100),
    previous_value VARCHAR(1000),
    new_value VARCHAR(1000),
    outcome VARCHAR(25) NOT NULL DEFAULT 'SUCCESS',
    severity VARCHAR(20) NOT NULL DEFAULT 'INFO',
    ip_address VARCHAR(64),
    reason VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_sys_audit_created ON system_audit_logs(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_sys_audit_actor ON system_audit_logs(actor_username, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_sys_audit_module ON system_audit_logs(module, action_type);
