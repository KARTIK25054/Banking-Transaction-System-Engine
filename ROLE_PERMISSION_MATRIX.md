# Complete Implemented Role-Permission Matrix

Based on verified inspection of [RoleName.java](backend/src/main/java/com/bank/transaction/model/RoleName.java), Flyway migrations `V2`–`V13`, Spring Security `@PreAuthorize` annotations across all 22 controllers, and frontend guards in [rbac.ts](frontend/src/utils/rbac.ts) and [App.tsx](frontend/src/App.tsx).

---

## 1. Functional Capability Matrix by Implemented Role

| Functionality / Module | `SYSTEM_ADMIN` | `ADMIN` | `BRANCH_MANAGER` / `BANK_MANAGER` | `RISK_ANALYST` | `FRAUD_ANALYST` | `LOAN_OFFICER` | `TELLER` | `AUDITOR` | `CUSTOMER` |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **System Configuration & Feature Flags** | **Authorized** (`SYSTEM_CONFIG_*` w/ Maker-Checker) | Authorized | **Denied** (`403`) | **Denied** (`403`) | *NOT IMPLEMENTED* | **Denied** (`403`) | **Denied** (`403`) | **Denied** (`403`) | **Denied** (`403`) |
| **User, Role & Session Governance** | **Authorized** (`SYSTEM_USER_*`, `SYSTEM_ROLE_*`, session revoke) | Authorized (HQ) | Scoped (`BRANCH_EMPLOYEE_VIEW`/assign/suspend req) | **Denied** (`403`) | *NOT IMPLEMENTED* | **Denied** (`403`) | **Denied** (`403`) | **Denied** (`403`) | **Denied** (`403`) |
| **Branch Provisioning (Tech vs Ops)** | **Authorized** (Tech metadata only, no vault/limits) | Authorized | **Scoped** (Own branch ops/hours/vault view) | **Scoped** (`RISK_*` own branch) | *NOT IMPLEMENTED* | **Scoped** (Own branch credit) | **Scoped** (Own branch drawer) | Cross-branch Read-Only | **Denied** (`403`) |
| **Cash Deposit & Withdrawal** | **Denied** (`403` Strict SoD) | Authorized | View / Approval Oversight | **Denied** (`403`) | *NOT IMPLEMENTED* | **Denied** (`403`) | **Authorized** (`CASH_DEPOSIT`, `CASH_WITHDRAWAL`) | **Denied** (`403`) | Self-Account Online (`OWNERSHIP GUARDED`) |
| **Account Freeze / Unfreeze / Limits** | **Denied** (`403` Strict SoD) | Authorized | **Authorized** (Branch-scoped + Maker-Checker) | **Proposal Only** (`RISK_ACCOUNT_RESTRICTION_REQUEST`) | *NOT IMPLEMENTED* | **Denied** (`403`) | **Denied** (`403`) | **Denied** (`403`) | **Denied** (`403`) |
| **Customer-to-Customer Transfers** | **Denied** (`403`) | Authorized | Approval Oversight | **Denied** (`403`) | *NOT IMPLEMENTED* | **Denied** (`403`) | Assisted Branch Transfers | **Denied** (`403`) | **Authorized** (Own source account + AMFA) |
| **Loan Processing & Assessments** | **Denied** (`403`) | Authorized | Branch Review & Portfolio | Risk Assessment Only | *NOT IMPLEMENTED* | **Authorized** (Create, Docs, Credit Assess, Recommend) | **Denied** (`403` fixed in `rbac.ts`) | Read-Only View | Apply / View Own Loans & Repay |
| **Loan Final Sanction & Disbursement** | **Denied** (`403`) | **Authorized** (HQ / `> ₹500k`) | **Delegated** (Branch limit, no self-approval) | **Denied** (`403`) | *NOT IMPLEMENTED* | **Denied** (`LOAN_FINAL_APPROVE` `403` via V10) | **Denied** (`403`) | **Denied** (`403`) | **Denied** (`403`) |
| **Fraud Alert Triage & Cases** | **Denied** (`403` SoD) | Authorized | Acknowledge / Escalate (`BRANCH_FRAUD_ALERT_ESCALATE`) | **Authorized** (`RISK_FRAUD_ALERT_*`, `RISK_CASE_*`) | *NOT IMPLEMENTED* (covered by `RISK_ANALYST`) | **Denied** (`403`) | **Denied** (`403`) | Read-Only View | **Denied** (`403`) |
| **Production Fraud Rule Changes** | **Denied** (`403`) | **Authorized** (`RISK_RULE_CHANGE_APPROVE`) | **Denied** (`403`) | Proposal Only (`RISK_RULE_CHANGE_REQUEST`) | *NOT IMPLEMENTED* | **Denied** (`403`) | **Denied** (`403`) | **Denied** (`403`) | **Denied** (`403`) |
| **Audit Logs & CSV Exports** | System Audit (`SYSTEM_AUDIT_*`, Immutable `@Immutable`) | All Audits | Branch Audit (`BRANCH_AUDIT_VIEW`) | Risk Audit (`RISK_AUDIT_VIEW`) | *NOT IMPLEMENTED* | Loan Audit Trail | Daily Cash Reports | Cross-Branch Audit Read-Only | Own Security Events (`/api/auth/security-events`) |
| **Monitoring, Integrations & Backups** | **Authorized** (Actuator, masked secrets, honest `pg_dump`) | Compliance Overview | **Denied** (`403` on `/api/system-admin/**`) | **Denied** (`403`) | *NOT IMPLEMENTED* | **Denied** (`403`) | **Denied** (`403`) | **Denied** (`403`) | **Denied** (`403`) |

---

## 2. Granular Permission Count Inventory by Module (Migrations `V9`–`V13`)

| Migration | Target Role(s) | Permission Prefix / Count | Backend Enforcement | Frontend Visibility Control |
| :--- | :--- | :--- | :--- | :--- |
| **`V9`** | `TELLER`, `BANK_MANAGER`, `AUDITOR` | 24 Core Teller & Supervisor permissions (`CASH_*`, `CHEQUE_*`, `KYC_VERIFY`, `APPROVAL_MANAGE`, `REVERSAL_APPROVE`) | `@PreAuthorize("hasAuthority(...)")` on `TellerController`, `TellerWorkflowController` + `TellerAccessService` | `TELLER_TABS` filtered via `hasPermission(...)` |
| **`V10`** | `LOAN_OFFICER`, `BANK_MANAGER` | 25 `LOAN_*` permissions (`LOAN_APPLICATION_*`, `LOAN_DOCUMENT_*`, `LOAN_CREDIT_ASSESS`, `LOAN_FINAL_APPROVE`, `LOAN_DISBURSEMENT_*`) | `@PreAuthorize("hasAuthority(...)")` on `LoanOfficerController`, `LoanServicingController` + `LoanAccessService` | `LOAN_OFFICER_TABS` filtered via `hasPermission(...)` |
| **`V11`** | `BRANCH_MANAGER`, `BANK_MANAGER`, `AUDITOR` | 40 `BRANCH_*` permissions + operational supervisor grants | `@PreAuthorize("hasAuthority(...)")` on `BranchManagerController`, `BranchOversightController` + `BranchAccessService` | `BRANCH_MANAGER_TABS` filtered via `hasPermission(...)` |
| **`V12`** | `RISK_ANALYST`, `ADMIN`, `AUDITOR` | 35 `RISK_*` permissions (`RISK_CASE_*`, `RISK_FRAUD_ALERT_*`, `RISK_RULE_*`) | `@PreAuthorize("hasAuthority(...)")` on `RiskAnalystController`, `RiskCaseController` + `RiskAccessService` | `riskNavGroups` + `canAccessRiskPortal` |
| **`V13`** | `SYSTEM_ADMIN` | 47 `SYSTEM_*` permissions (`SYSTEM_USER_*`, `SYSTEM_ROLE_*`, `SYSTEM_CONFIG_*`, `SYSTEM_BACKUP_*`, `SYSTEM_AUDIT_*`) | `@PreAuthorize("hasAuthority(...)")` on `SystemAdminAuthController`, `SystemUserRoleController`, `SystemOpsController` + `SystemAccessService` | `sysAdminNavGroups` + `canAccessSystemAdminPortal` |
| **Core `V1`–`V8`** | `CUSTOMER`, `TELLER`, `LOAN_OFFICER`, `RISK_ANALYST`, `ADMIN` | Role-based (`ROLE_*`) + `CustomerOwnershipGuard` resource isolation | `@PreAuthorize("hasAnyRole(...)")` + `CustomerOwnershipGuard` across Account, Customer, Transaction, Loan services | `/customer` (`canAccessCustomerPortal`), `/security` (`isAuthenticated`) |
