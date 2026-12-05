# RBAC & Security Verification Report (JUnit 5 / MockMvc / Filter Suite)

**Date:** 2026-12-04  
**Scope:** Role-based access control (`@PreAuthorize`), JWT token cryptography, `JwtAuthenticationFilter` MFA-stage and session revocation checks, horizontal ownership isolation (`CustomerOwnershipGuard`), and System Admin separation of duties (`SystemAccessService`).

---

## 1. Implemented Role Inventory ([RoleName.java](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/backend/src/main/java/com/bank/transaction/model/RoleName.java))

| Role | Implemented | Verified Automated Coverage |
|---|---|---|
| `ADMIN` | Yes | Controller & SystemAccess fallback tests |
| `SYSTEM_ADMIN` | Yes | `SystemAccessServiceTest` tier & separation-of-duties assertions |
| `BRANCH_MANAGER` | Yes | `AccountControllerTest` (`PUT /status` allowed), `EndToEndBankingIntegrationTest` freeze test |
| `BANK_MANAGER` | Yes | Role enumeration verified; shares `@PreAuthorize` account status route |
| `RISK_ANALYST` | Yes | `AnalyticsAndAuditControllerTest` (`/api/analytics/overview`, `/api/audit/all`, `/api/fraud/summary`) |
| `LOAN_OFFICER` | Yes | `LoanControllerTest` (`GET /api/loans` allowed), `TransactionControllerTest` (`POST /deposit` blocked `403`) |
| `TELLER` | Yes | `AccountControllerTest`, `TransactionControllerTest`, `LoanControllerTest` (`POST /loans/apply` blocked `403`), `AnalyticsAndAuditControllerTest` (`403`) |
| `AUDITOR` | Yes | `CustomerOwnershipGuard` staff authority definition |
| `CUSTOMER` | Yes | Horizontal ownership isolation + restricted admin/staff routes blocked `403` |
| `FRAUD_ANALYST` | **NOT IMPLEMENTED** | Mapped instead to `RISK_ANALYST` across fraud endpoints |

---

## 2. Security Controls & RBAC Verification Matrix

| Security Control / Endpoint | Caller Role / Token State | Expected | Verified Outcome | Suite |
|---|---|---|---|---|
| `POST /api/accounts` | Unauthenticated | `401 UNAUTHORIZED` | Pass (`401`) | `AccountControllerTest` |
| `POST /api/accounts` | `ROLE_TELLER` | `201 CREATED` | Pass (`201`) | `AccountControllerTest` |
| `POST /api/accounts` | `ROLE_CUSTOMER` | `403 ACCESS_DENIED` | Pass (`403`) | `AccountControllerTest` |
| `PUT /api/accounts/{acc}/status` | `ROLE_BRANCH_MANAGER` | `200 OK` (`FROZEN`) | Pass (`200`) | `AccountControllerTest`, `EndToEndBankingIntegrationTest` |
| `PUT /api/accounts/{acc}/status` | `ROLE_TELLER` | `403 ACCESS_DENIED` | Pass (`403`) | `AccountControllerTest` |
| `POST /api/transactions/deposit` | `ROLE_TELLER` | `201 CREATED` | Pass (`201`) | `TransactionControllerTest` |
| `POST /api/transactions/deposit` | `ROLE_LOAN_OFFICER` | `403 ACCESS_DENIED` | Pass (`403`) | `TransactionControllerTest` |
| `POST /api/transactions/transfer` | `ROLE_CUSTOMER` (MFA challenge triggered) | `428 PRECONDITION_REQUIRED` | Pass (`428`) | `TransactionControllerTest` |
| `POST /api/loans/apply` | `ROLE_CUSTOMER` | `201 CREATED` | Pass (`201`) | `LoanControllerTest` |
| `POST /api/loans/apply` | `ROLE_TELLER` | `403 ACCESS_DENIED` | Pass (`403`) | `LoanControllerTest` |
| `GET /api/loans` | `ROLE_LOAN_OFFICER` | `200 OK` | Pass (`200`) | `LoanControllerTest` |
| `GET /api/loans` | `ROLE_CUSTOMER` | `403 ACCESS_DENIED` | Pass (`403`) | `LoanControllerTest` |
| `GET /api/analytics/overview` | `ROLE_RISK_ANALYST` | `200 OK` | Pass (`200`) | `AnalyticsAndAuditControllerTest` |
| `GET /api/audit/all` | `ROLE_RISK_ANALYST` / `ROLE_TELLER` / `ROLE_CUSTOMER` | `200` / `403` / `403` | Pass | `AnalyticsAndAuditControllerTest`, `EndToEndBankingIntegrationTest` |
| `GET /api/fraud/summary` | `ROLE_RISK_ANALYST` / `ROLE_TELLER` | `200` / `403` | Pass | `AnalyticsAndAuditControllerTest` |
| `GET /api/notifications/unread-count` | Authenticated `ROLE_CUSTOMER` | `200 OK` | Pass | `AnalyticsAndAuditControllerTest` |
| `GET /api/accounts` (with `MFA_PENDING` JWT) | Pre-MFA user attempting protected path bypass | SecurityContext stays null + `MFA_BYPASS_ATTEMPT` logged | Pass | `SecurityAuthorizationTest` |
| `POST /api/auth/mfa/verify-otp` (`MFA_PENDING` JWT) | User completing challenge | Granted `ROLE_MFA_PENDING` only | Pass | `SecurityAuthorizationTest` |
| `GET /api/accounts` (revoked session JWT) | Revoked session ID | SecurityContext cleared | Pass | `SecurityAuthorizationTest` |
| Tampered / Expired / Malformed JWT | Invalid token | `validateToken == false` | Pass | `JwtTokenProviderTest` |

---

## 3. Horizontal Isolation & Separation of Duties

1. **Customer-to-Customer Ownership (`CustomerOwnershipGuard`):**
   - `AccountServiceTest`: Authenticated `customer` can read own `ACC1001` while `bob_other` fails with `AccessDeniedException`.
   - `CustomerServiceTest`: Intruder customer fails reading `CUST5001` (`AccessDeniedException`), whereas `ROLE_TELLER` is permitted.
   - `TransactionServiceTest`: Another authenticated `ROLE_CUSTOMER` attempting withdrawal from `ACC_A` throws `AccessDeniedException` before touching DB balance.
   - `NotificationServiceTest`: User marking another user's notification read throws `InvalidTransactionException`.
2. **System Admin Separation of Duties (`SystemAccessServiceTest`):**
   - Confirms restricted financial execution permissions (`CASH_DEPOSIT`, `CASH_WITHDRAWAL`, `FUND_TRANSFER_INITIATE`, `LOAN_FINAL_APPROVE`, `BRANCH_TRANSACTION_REVERSE`) remain segregated from system administration.
   - Verifies non-primary System Admins are blocked via `AccessDeniedException` on privileged operations (`SYSTEM_SECURITY_CONFIG_UPDATE`), and non-admin callers without a `SystemAdminProfile` are rejected.
3. **Loan Conflict-of-Interest & Dual-Control (`LoanServiceTest`):**
   - Prevents self-approval when `applicant` equals `reviewedBy`.
   - Blocks non-admin Loan Officers from setting `APPROVED` on high-value loans exceeding ₹500,000 (`requiresAdminApproval = true`).
