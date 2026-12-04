# End-to-End Financial Transaction & Workflow Simulation Report

**Database Instance:** Isolated PostgreSQL 16.16 (`banking_rbac_test` on port `55432`)  
**Test Suite Evidence:** [Phase4And5WorkflowSimulationTest.java](backend/src/test/java/com/bank/transaction/Phase4And5WorkflowSimulationTest.java), [TellerModuleIntegrationTest.java](backend/src/test/java/com/bank/transaction/TellerModuleIntegrationTest.java), [LoanOfficerModuleIntegrationTest.java](backend/src/test/java/com/bank/transaction/LoanOfficerModuleIntegrationTest.java)  
**Verified Aggregate DB State (`banking_rbac_test`):** `347` committed transactions, `347` transaction audit rows (`1:1` parity), `84` failed transaction records, `61` notification outbox events, `30` loans, `172` fraud alerts, `57` system audit logs, `27` branch audit logs.

---

## 1. Customer-to-Customer Transaction Simulation (Phase 4)

Starting fixture state: Customer A (`ACCTEST_A` = `₹50,000.00`, `ACTIVE`), Customer B (`ACCTEST_B` = `₹20,000.00`, `ACTIVE`), Frozen Account (`ACCTEST_FRZ` = `₹10,000.00`, `FROZEN`), Closed/Inactive Account (`ACCTEST_CLS` = `₹10,000.00`, `CLOSED`).

| Test ID | Transaction Type | Expected Result | Actual Result | Balance Verified | Ledger & Audit / Outbox Verified | Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **TXN-SIM-01** | Successful Fund Transfer (`ACCTEST_A` &rarr; `ACCTEST_B`, `₹5,000.00`) | HTTP `201`, status `SUCCESS`, sender `₹45,000.00`, receiver `₹25,000.00` | HTTP `201`, `SUCCESS` (with AMFA step-up if velocity active) | Yes (`45000.00` / `25000.00` in DB) | `TransactionAudit` + `TRANSACTION_TRANSFER_DEBIT` & `CREDIT` outbox events created | **PASS** |
| **TXN-SIM-02** | Insufficient Balance Transfer (`ACCTEST_A` &rarr; `ACCTEST_B`, `₹100,000.00`) | AMFA high-value challenge (`428`) then rejection (`400 INSUFFICIENT_BALANCE`), balances unchanged | HTTP `428` challenge verified &rarr; HTTP `400` rejection | Yes (`45000.00` / `25000.00` unchanged) | `FailedTransaction` persisted with failure category | **PASS** |
| **TXN-SIM-03** | Duplicate Idempotent Transfer (same `transactionId`, `₹1,000.00` twice) | Debits once only (`₹44,000.00` / `₹26,000.00`), returns cached receipt | First & second requests both returned `201` with identical `transactionId` | Yes (`44000.00` / `26000.00`, zero double debit) | Single `Transaction` row via `IdempotencyManager` & unique constraint | **PASS** |
| **TXN-SIM-04** | Invalid / Nonexistent Beneficiary (`ACC_INVALID_999`, `₹500.00`) | HTTP `404 Not Found`, zero balance modification | HTTP `404` | Yes (`44000.00` unchanged) | Zero ledger credit/debit created | **PASS** |
| **TXN-SIM-05** | Frozen Account Transfer (`ACCTEST_FRZ`, `₹500.00`) | Rejected (`AccountFrozenException`), balance stays `₹10,000.00` | Rejected (`4xx`) | Yes (`10000.00` unchanged) | Failure recorded in `FailedTransaction` | **PASS** |
| **TXN-SIM-06** | Closed / Inactive Account Transfer (`ACCTEST_CLS`, `₹500.00`) | Rejected (`InvalidAccountException`; `AccountStatus.INACTIVE` does not exist separately — maps to `CLOSED`) | Rejected (`4xx`) | Yes (`10000.00` unchanged) | Failure recorded in `FailedTransaction` | **PASS** |
| **TXN-SIM-07** | Concurrent Transfers (8 threads &times; `₹500.00` = `₹4,000.00`) | All 8 succeed cleanly with `SELECT ... FOR UPDATE` ascending ID lock order, zero negative/lost updates | `8/8` succeeded | Yes (`40000.00` / `30000.00` exact) | High-velocity `FRAUD_ALERT_RAISED` & all 8 debit/credit outbox rows recorded | **PASS** |

---

## 2. Multi-Role Banking Workflow Simulations (Phase 5 & 7)

| Test ID | Module & Actor | Scenario Executed | Expected Outcome | Actual Outcome & DB Verification | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **WF-TLR-01** | Teller (`teller.test@banking.local`) | Cash Deposit `₹2,000` + Verified Withdrawal `₹1,000` on `ACCTEST_A` | HTTP `201` both, net `+₹1,000` on `ACCTEST_A` (`₹51,000`) & drawer (`DRW-BRT01-01`) | Net `51000.00` confirmed in PostgreSQL `accounts` | **PASS** |
| **WF-TLR-02** | Teller vs. Branch Manager | Cheque registration + clearing segregation (`CHQ-SIM-*`, `₹1,500`) | Teller clearing returns `403`; Branch Manager clearing credits `+₹1,500` (`₹52,500`) | Teller `403` & Manager `200` (*verified after fixing `TellerAccessService` `BR001` hardcode*) | **PASS** |
| **WF-TLR-03** | Teller (`teller.test@banking.local`) | Log Complaint (`POST /api/teller/complaints`) & Service Request (`POST /api/teller/service-requests`) | HTTP `201` for both | Persisted cleanly with `BRT01` scope | **PASS** |
| **WF-LON-01** | Loan Officer &rarr; Manager &rarr; HQ Admin &rarr; Customer A | Apply Personal Loan (`₹100,000`, 12m), upload & verify `INCOME_PROOF` doc, recommend approval &rarr; Officer blocked from final decision (`403`) &rarr; Branch Manager approves &rarr; HQ Admin authorizes disbursement (`+₹100,000` &rarr; `₹152,500`) + 12 EMI schedules generated &rarr; Customer A repays `₹9,000` (`₹143,500`) | Full Maker-Checker chain & atomic ledger/schedule persistence | `ACCTEST_A = 143500.00`, `12` `LoanRepaymentSchedule` installments verified in PostgreSQL | **PASS** |
| **WF-BMG-01** | Branch Manager (`manager.test@banking.local`) | Approve pending `APR-TEST-SEED1` (`BRANCH` queue) + replay duplicate decision | First `200`, duplicate rejected (`400`) | Duplicate prevented after `ApprovalService.assertDecidable` fix | **PASS** |
| **WF-RSK-01** | Risk Analyst (`risk.test@banking.local`) | Customer risk assessment (`CUST_TA`), open investigation case (`NEW`), attempt direct freeze | Assess & Case `200`, direct `/freeze` `403` | Verified in DB & HTTP response | **PASS** |
| **WF-SYS-01** | System Administrator (`admin.test@banking.local`) | Dashboard health check (`Operational`), role/permission matrix, immutable audit CSV export (`text/csv`) | HTTP `200`, CSV header present | Verified real Actuator telemetry & immutable CSV export | **PASS** |
