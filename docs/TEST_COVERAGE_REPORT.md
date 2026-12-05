# JaCoCo Code Coverage Report (`backend/target/site/jacoco`)

**Date:** 2026-12-04  
**Coverage Tool:** `jacoco-maven-plugin:0.8.12` (HTML & CSV reports at `backend/target/site/jacoco/`)  
**Execution Scope:** 22 JUnit 5 suites (**94 tests passed**, `0` failures, `0` skipped — comprising `19` fast unit/validation/`@WebMvcTest`/security suites, `2` Testcontainers PostgreSQL repository & E2E suites, and `BankingTransactionSystemApplicationTests`).

---

## 1. Repository-Wide Totals (`343` Analyzed Production Classes)

| Metric | Covered | Missed | Total | Coverage % |
|---|---:|---:|---:|---:|
| **Instructions** | 13,358 | 59,883 | 73,241 | **18.24%** |
| **Lines** | 3,663 | 12,144 | 15,807 | **23.17%** |
| **Branches** | 356 | 3,772 | 4,128 | **8.62%** |
| **Methods** | 1,057 | 4,923 | 5,980 | **17.68%** |

> [!NOTE]
> Overall repository percentage reflects all `343` production classes—including `1,754` lines of role-module DTO boilerplate (`dto.loan`, `dto.teller`, `dto.branch`, `dto.risk`, `dto.sysadmin`, `dto.mfa` at `0%`) and role-specialized service packages (`Teller*`, `Branch*`, `Risk*`, `System*`) primarily exercised by the excluded legacy `@SpringBootTest` integration suite.

---

## 2. Core Tested Classes Coverage Breakdown

| Class | Package | Lines Covered / Total | Line Cov % | Branches Covered / Total | Instruction Cov % |
|---|---|---:|---:|---:|---:|
| `RuleBasedFraudDetectionEngine` | `fraud` | 41 / 41 | **100.0%** | 20 / 22 | **99.1%** |
| `JwtAuthenticationFilter` | `security` | 45 / 47 | **95.7%** | 13 / 16 | **96.8%** |
| `LoanFinancialCalculator` | `service` | 54 / 57 | **94.7%** | 33 / 52 | **92.9%** |
| `IdempotencyManager` | `idempotency` | 32 / 36 | **88.9%** | 6 / 8 | **83.6%** |
| `FraudServiceImpl` | `service` | 42 / 50 | **84.0%** | 2 / 8 | **78.0%** |
| `NotificationServiceImpl` | `service` | 34 / 41 | **82.9%** | 4 / 6 | **78.7%** |
| `JwtTokenProvider` | `security` | 72 / 88 | **81.8%** | 1 / 2 | **80.0%** |
| `TransactionServiceImpl` | `service` | 188 / 240 | **78.3%** | 49 / 80 | **75.4%** |
| `GlobalExceptionHandler` | `exception` | 42 / 54 | **77.8%** | 2 / 2 | **78.0%** |
| `HealthController` | `controller` | 19 / 29 | **65.5%** | 1 / 4 | **58.9%** |
| `CustomerOwnershipGuard` | `security` | 31 / 52 | **59.6%** | 26 / 70 | **56.1%** |
| `AccountServiceImpl` | `service` | 89 / 157 | **56.7%** | 11 / 32 | **49.9%** |
| `LoanServiceImpl` | `service` | 166 / 294 | **56.5%** | 27 / 104 | **54.2%** |
| `AuthServiceImpl` | `service` | 115 / 218 | **52.8%** | 12 / 22 | **52.6%** |
| `SystemAccessService` | `service` | 30 / 86 | **34.9%** | 7 / 62 | **30.7%** |
| `TransactionController` | `controller` | 18 / 26 | **69.2%** | 3 / 8 | **61.7%** |
| `NotificationController` | `controller` | 10 / 19 | **52.6%** | 0 / 0 | **42.2%** |
| `AnalyticsController` | `controller` | 5 / 13 | **38.5%** | 0 / 0 | **28.3%** |
| `AuditController` | `controller` | 5 / 13 | **38.5%** | 0 / 0 | **28.6%** |
| `FraudController` | `controller` | 5 / 13 | **38.5%** | 0 / 0 | **25.4%** |
| `LoanController` | `controller` | 8 / 30 | **26.7%** | 0 / 0 | **20.5%** |
| `AccountController` | `controller` | 8 / 39 | **20.5%** | 0 / 2 | **16.8%** |

---

## 3. Package-Level Coverage Summary (`jacoco.csv`)

| Package | Instruction Cov % | Line Cov % | Branch Cov % | Lines Covered / Total |
|---|---:|---:|---:|---:|
| `com.bank.transaction.config` | 87.88% | 86.30% | 33.33% | 126 / 146 |
| `com.bank.transaction.idempotency` | 83.65% | 88.89% | 75.00% | 32 / 36 |
| `com.bank.transaction.fraud` | 81.61% | 82.88% | 78.00% | 121 / 146 |
| `com.bank.transaction.exception` | 81.29% | 82.76% | 100.00% | 72 / 87 |
| `com.bank.transaction.dto` | 66.46% | 65.79% | 33.33% | 677 / 1,029 |
| `com.bank.transaction.security` | 44.96% | 55.02% | 31.25% | 181 / 329 |
| `com.bank.transaction.concurrency` | 39.78% | 31.25% | 12.50% | 15 / 48 |
| `com.bank.transaction.model` | 31.74% | 33.40% | 9.59% | 829 / 2,482 |
| `com.bank.transaction.dto.analytics` | 16.44% | 14.12% | 0.00% | 24 / 170 |
| `com.bank.transaction.service` | 13.49% | 17.26% | 6.65% | 1,416 / 8,206 |
| `com.bank.transaction.controller` | 11.79% | 18.47% | 6.98% | 167 / 904 |
| `com.bank.transaction.repository` | 0.56% | 0.57% | 0.74% | 1 / 175 |
| Role DTO subpackages (`loan`, `teller`, `branch`, `risk`, `sysadmin`, `mfa`) | 0.00% | 0.00% | 0.00% | 0 / 2,044 |

---

## 4. Recommended Next Coverage Milestones

1. **Migrate Legacy Isolated Suites to `AbstractPostgresIntegrationTest`:** Converting existing `@ActiveProfiles("isolated")` suites (`Phase3And6SecurityProbeTest`, `Phase4And5WorkflowSimulationTest`, `TellerModuleIntegrationTest`, `SystemAdminWorkflowIntegrationTest`, `RiskAnalystWorkflowIntegrationTest`, `BranchManagerWorkflowIntegrationTest`, `LoanOfficerModuleIntegrationTest`) to inherit from `AbstractPostgresIntegrationTest` will incorporate `Teller*`, `Branch*`, `Risk*`, `System*`, and `LoanServicing*` services into unified `mvn test` JaCoCo instrumentation.
2. **Add Dedicated Fraud Rule Unit Suites:** Add targeted `@ExtendWith(MockitoExtension.class)` unit tests for `HighAmountRule`, `VelocityRule`, `FrequentDestinationRule`, and `RapidRepeatedFailuresRule`.
