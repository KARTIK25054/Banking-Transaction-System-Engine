# Database Migrations (Flyway Engine)

Versioned Flyway DDL and seed migrations applied automatically on Spring Boot startup (`backend/src/main/resources/db/migration/`) and mirrored here for standalone PostgreSQL inspection:

| Version | Migration Script | Description |
|---|---|---|
| **V1** | [`V1__init_schema.sql`](V1__init_schema.sql) | 14 core banking tables (`users`, `roles`, `customers`, `accounts`, `account_transaction_limits`, `transactions`, `transaction_audit`, `failed_transactions`, `risk_assessments`, `fraud_alerts`, `notifications`, `notification_outbox`) + core B-Tree/composite indexes. |
| **V2** | [`V2__seed_initial_data.sql`](V2__seed_initial_data.sql) | Core roles (`ADMIN`, `CUSTOMER`, `TELLER`, `RISK_ANALYST`), demo users with BCrypt credentials, retail customers, and initial accounts (`ACC1001`, `ACC2004`, etc.). |
| **V3** | [`V3__loan_management_and_loan_officer.sql`](V3__loan_management_and_loan_officer.sql) | `LOAN_OFFICER` role, `loans`, `loan_repayment_schedules` amortization schedule, and `loan_status_history`. |
| **V4** | [`V4__update_indian_customer_names.sql`](V4__update_indian_customer_names.sql) | Updates seeded retail customer profiles. |
| **V5** | [`V5__distinct_indian_mixed_customers.sql`](V5__distinct_indian_mixed_customers.sql) | Adds distinct Indian mixed customer records. |
| **V6** | [`V6__remaining_distinct_customers.sql`](V6__remaining_distinct_customers.sql) | Completes distinct demo customer dataset. |
| **V7** | [`V7__adaptive_mfa_and_security.sql`](V7__adaptive_mfa_and_security.sql) | Adaptive MFA tables (`user_mfa_settings`, `trusted_devices`, `authentication_challenges`, `otp_verifications`, `security_events`) and security indexes. |
| **V8** | [`V8__update_usernames_and_passwords.sql`](V8__update_usernames_and_passwords.sql) | Standardizes demo usernames (`firstname_lastname`) and passwords (`password`). |
| **V9** | [`V9__teller_module_schema.sql`](V9__teller_module_schema.sql) | Branch teller workbench tables (`teller_profiles`, `cash_drawers`, `cash_drawer_transactions`, `cheques`, `service_requests`, `customer_complaints`, `transaction_reversal_requests`, `teller_approval_requests`). |
| **V10** | [`V10__loan_officer_module_schema.sql`](V10__loan_officer_module_schema.sql) | Loan origination tables (`loan_documents`, `loan_document_verifications`, `loan_credit_assessments`, `loan_approval_requests`, `loan_disbursements`, `loan_follow_ups`, `loan_communications`, `loan_audit_logs`). |
| **V11** | [`V11__branch_manager_module_schema.sql`](V11__branch_manager_module_schema.sql) | Branch manager command center (`branch_manager_profiles`, `branch_approval_requests`, `fraud_alert_escalations`, `employee_assignments`, `branch_audit_logs`). |
| **V12** | [`V12__risk_analyst_module_schema.sql`](V12__risk_analyst_module_schema.sql) | Risk analyst surveillance, watchlist, case investigation, and alert disposition tables. |
| **V13** | [`V13__system_admin_module_schema.sql`](V13__system_admin_module_schema.sql) | System administration configuration, role governance, system health, and audit tables. |
| **V14** | [`V14__add_simulation_perf_indexes.sql`](V14__add_simulation_perf_indexes.sql) | High-concurrency lookup indexes (`idx_failed_tx_account_created`, `idx_fraud_alerts_txn_id`, `idx_risk_assessments_txn_id`) eliminating sequential scans under sustained load. |

### Running Core DDL Manually via `psql`
```bash
psql -U postgres -d banking_db -f database/migrations/V1__init_schema.sql
psql -U postgres -d banking_db -f database/migrations/V2__seed_initial_data.sql
psql -U postgres -d banking_db -f database/migrations/V3__loan_management_and_loan_officer.sql
psql -U postgres -d banking_db -f database/migrations/V14__add_simulation_perf_indexes.sql
```
