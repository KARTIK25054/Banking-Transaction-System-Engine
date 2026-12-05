# Financial Transaction, Concurrency, Loan & Fraud Verification Report

**Date:** 2026-12-04  
**Scope:** Atomicity, pessimistic/optimistic locking, idempotency guarantees, fraud risk scoring, loan amortization math, DTO validation, and PostgreSQL schema constraints.

---

## 1. Core Banking Transaction Workflows Tested

| Capability | Verification Method | Key Assertions Passed | Suite |
|---|---|---|---|
| **Deposit Execution & Audit** | Mockito + Real PostgreSQL E2E | Balance credited atomically; `TransactionAudit` row persisted; `NotificationEvent` published via outbox; second `FRAUD_ALERT_RAISED` event published on `CRITICAL` risk | `TransactionServiceTest`, `EndToEndBankingIntegrationTest` |
| **Withdrawal Overdraft Protection** | Mockito + Multi-threaded Testcontainers | Balance insufficient -> `InsufficientBalanceException` (`400`); balance unchanged; failure audited | `TransactionServiceTest` |
| **Per-Transaction Limit Guard** | Mockito + Exception Handler | Exceeding `perTransactionLimit` throws `TransactionLimitExceededException` -> HTTP `400` (`TRANSACTION_LIMIT_EXCEEDED`) | `TransactionServiceTest`, `GlobalExceptionHandlerTest` |
| **Frozen Account Block** | Mockito + Real PostgreSQL E2E | Account frozen by `BRANCH_MANAGER` blocks subsequent withdrawal with HTTP `403` (`ACCOUNT_FROZEN`) | `TransactionServiceTest`, `EndToEndBankingIntegrationTest` |
| **Same-Account Transfer Guard** | Mockito | Identical source & destination accounts throw `InvalidTransactionException` without locking DB | `TransactionServiceTest` |
| **Deadlock-Free Lock Ordering** | Mockito `InOrder` verification | Transfer from ID `20` to ID `10` acquires `findByIdWithPessimisticLock(10L)` strictly before `findByIdWithPessimisticLock(20L)` | `TransactionServiceTest` |

---

## 2. Idempotency & Concurrency Proof

1. **Idempotency Replay Safety (`IdempotencyManagerTest` & `EndToEndBankingIntegrationTest`):**
   - Unit test verifies `transactionRepository.findByTransactionId` hit skips supplier (`0` executions) and returns stored transaction receipt.
   - E2E PostgreSQL integration test confirms submitting the same transfer `transactionId` twice returns identical `sourceNewBalance = 5500.00` without double-debiting `acc1` (`5500.00`) or double-crediting `acc2` (`6500.00`).
2. **Multi-Threaded Overdraft Prevention (`EndToEndBankingIntegrationTest.concurrentWithdrawals_NeverOverdrawBalance`):**
   - `8` concurrent threads launched simultaneously (`CountDownLatch`) withdrawing ₹1,000.00 each against a ₹5,000.00 PostgreSQL-backed account.
   - Observed result: **Exactly 5 withdrawals succeeded**, `3` rejected, and final database balance persisted at **`0.00`** (zero negative balance, zero lost update).
3. **Database Constraints & Optimistic Locking (`RepositoryConstraintIntegrationTest` against `postgres:16-alpine`):**
   - Verified `DataIntegrityViolationException` on duplicate `accounts.account_number`, duplicate `transactions.transaction_id`, and duplicate `users.username`.
   - Verified `Account.@Version` increments (`0 -> 1`) on flush and throws `ObjectOptimisticLockingFailureException` when saving a stale detached entity (`version = 0`).

---

## 3. Loan Calculations & Underwriting Lifecycle

- **Reducing-Balance EMI & DTI (`LoanFinancialCalculatorTest`):**
  - Parameterized verification across standard reducing-balance (`100000.00` @ `12.00%` / `12m` = `8884.88`), zero-interest (`120000.00` @ `0%` / `12m` = `10000.00`), and zero-principal (`0.00`) inputs.
  - Confirmed zero-income DTI ratio safety floor (`100.00%`), credit tier grading (`PRIME` vs `SUBPRIME`), and 12-month amortization schedule where the sum of `principalAmount` equals `100000.00` exactly.
- **Loan State Transitions (`LoanServiceTest`):**
  - High-value loan (`> 500000`) automatically sets `requiresAdminApproval = true` and records `LoanStatusHistory`.
  - Disbursement triggers `TransactionService.processDeposit`, persists 12 schedule installments, and transitions to `DISBURSED`.
  - Full repayment transitions loan to `PAID` with `outstandingBalance = 0`.

---

## 4. Fraud Engine Scoring & Validation Summary

- **`RuleBasedFraudDetectionEngine` (`FraudDetectionServiceTest`):**
  - Multi-rule burst clamps combined score at `100` (`RiskLevel.CRITICAL`), automatically persists `FraudAlert`, and isolates individual broken rule exceptions without crashing assessment.
  - Zero triggered rules yields `RiskLevel.LOW` (`NONE`) and invokes zero interactions on `FraudAlertRepository`.
- **DTO Input Validation (`DtoValidationTest` & `GlobalExceptionHandlerTest`):**
  - Verified Jakarta Bean Validation rejects zero/negative withdrawal/deposit amounts, short passwords, malformed emails, bad currency codes, and below-threshold loan requests (`400 VALIDATION_FAILED`).
