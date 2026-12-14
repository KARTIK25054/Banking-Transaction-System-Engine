# Multi-Threaded Banking Transaction Processing System

[![Java](https://img.shields.io/badge/Java-17_LTS-orange.svg)](https://adoptium.net/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.3.5-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-18.3_/_16-blue.svg)](https://www.postgresql.org/)
[![React](https://img.shields.io/badge/React-18.3-61dafb.svg)](https://react.dev/)
[![TailwindCSS](https://img.shields.io/badge/Tailwind-3.4-38bdf8.svg)](https://tailwindcss.com/)
[![Docker](https://img.shields.io/badge/Docker_Compose-Multi--Container-2496ed.svg)](https://www.docker.com/)
[![License](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)

A high-concurrency, fault-tolerant, auditable core banking transaction engine built with **Java 17 LTS**, **Spring Boot 3**, **PostgreSQL**, and **React 18 + TypeScript (Vite)**. Engineered as a final-year B.Tech capstone project.

Designed for high-throughput banking workloads, preserving strict financial invariants under intense concurrent pressure with **pessimistic row-level locking (`SELECT FOR UPDATE`)**, **deterministic deadlock prevention**, **multi-layer idempotency**, **rule-based fraud detection**, **transactional outbox notifications**, and **role-based loan underwriting**.

---

## Architecture Highlights

* **Deterministic Deadlock-Free Locking:** Implements sorted physical ID locking (`min(src, dst)` before `max(src, dst)`) with PostgreSQL row-level locks (`SELECT FOR UPDATE`), guaranteeing zero deadlocks during simultaneous cross-transfers.
* **Strict Multi-Layer Idempotency:** Combines an in-flight synchronization manager with database unique constraints (`UNIQUE(transaction_id)`), ensuring duplicate network requests return cached receipts with zero balance divergence.
* **ACID Conservation of Money:** Guarantees total system balance is strictly conserved across arbitrary concurrent transfers ($\sum \text{balances}_{\text{final}} = \sum \text{balances}_{\text{initial}}$) with zero negative balances.
* **Rule-Based Fraud Detection Engine:** Real-time risk evaluation scoring high velocity, sudden spikes relative to baseline, and structuring patterns, automatically raising alerts and recommending account holds.
* **Transactional Outbox & WebSockets:** Guarantees atomic notification persistence in the business transaction boundary, dispatched via STOMP WebSocket message broker for real-time customer and compliance alerts.
* **Role-Based Underwriting (RBAC):** Tiered loan approval workflows for `LOAN_OFFICER` and `ADMIN` roles, supporting automated Debt-To-Income (DTI) calculations and amortization schedules.

---

## System Architecture Diagram

```mermaid
flowchart TD
    Client["Client Browser / SPA (React 18, TypeScript, Tailwind, Vite - Port 3000)"]
    Nginx["Nginx Reverse Proxy and Static Asset Server"]

    subgraph SecurityLayer["Security, Correlation & Adaptive MFA Pipeline"]
        MdcFilter["MdcLoggingFilter (X-Correlation-Id Generation and Cleanup)"]
        JwtFilter["JwtAuthenticationFilter (JWT Validation, Session Revocation, MFA_PENDING Guard)"]
        SecConfig["SecurityConfig (@PreAuthorize RBAC across 9 Roles)"]
        AmfaSvc["AdaptiveMfaService (Email OTP, AES-GCM TOTP, Trusted Devices)"]
    end

    subgraph CoreEngine["Spring Boot 3 Core Banking Engine (Java 17 LTS - Port 8080)"]
        Controllers["22 REST Controllers (Auth, Accounts, Transactions, Loans, Teller, Branch, Risk, SysAdmin)"]
        TxnSvc["TransactionServiceImpl (Ascending Pessimistic Locks + IdempotencyManager)"]
        DomainSvcs["Domain Modules (Account, Loan Underwriting, Teller Drawer, Branch Approvals, System Ops)"]
        FraudSvc["RuleBasedFraudDetectionEngine & RiskMonitoringService (Velocity, Spikes, Cases)"]
        LoggingSvc["TransactionLoggingService (Post-Commit Synchronization + Account Masking)"]
        OutboxSvc["OutboxServiceImpl & STOMP Broker (/topic, /queue)"]
    end

    subgraph Observability["SLF4J + Logback Rolling Observability"]
        ConsoleApp["CONSOLE Appender"]
        AppLog["ASYNC_APP_FILE (banking-application.log, 10MB / 30d .log.gz)"]
        JsonLog["ASYNC_JSON_FILE (banking-structured.json via LogstashEncoder)"]
        ErrLog["ERROR_FILE (banking-error.log, ThresholdFilter ERROR)"]
    end

    subgraph Storage["PostgreSQL 16 Persistence Layer (Port 5432)"]
        Hikari["HikariCP Connection Pool (BankingHikariCP)"]
        PgDB[("PostgreSQL Database (Flyway Migrations V1-V13, 57 Tables)")]
    end

    Client -->|HTTP REST & STOMP WebSocket| Nginx
    Nginx -->|Proxy /api/*| MdcFilter
    Nginx -->|Proxy /ws/*| OutboxSvc
    MdcFilter --> JwtFilter --> SecConfig --> Controllers
    Controllers --> AmfaSvc
    Controllers --> TxnSvc
    Controllers --> DomainSvcs
    TxnSvc --> FraudSvc
    TxnSvc --> LoggingSvc
    TxnSvc --> OutboxSvc
    OutboxSvc -.->|Real-Time Push| Client
    LoggingSvc --> ConsoleApp
    LoggingSvc --> AppLog
    LoggingSvc --> JsonLog
    LoggingSvc --> ErrLog
    TxnSvc --> Hikari
    DomainSvcs --> Hikari
    FraudSvc --> Hikari
    Hikari --> PgDB
```

---

## Entity Relationship Diagram (PostgreSQL Schema `V1`–`V13`)

```mermaid
erDiagram
    USERS ||--o{ USER_ROLES : "has"
    ROLES ||--o{ USER_ROLES : "assigned_to"
    ROLES ||--o{ ROLE_PERMISSIONS : "grants"
    PERMISSIONS ||--o{ ROLE_PERMISSIONS : "mapped_in"
    USERS ||--o{ USER_SESSIONS : "opens"
    USERS ||--o| USER_MFA_SETTINGS : "configures"
    USERS ||--o{ TRUSTED_DEVICES : "registers"
    USERS ||--o{ AUTHENTICATION_CHALLENGES : "verifies"
    USERS ||--o{ SECURITY_EVENTS : "triggers"
    USERS ||--o| CUSTOMERS : "profile_of"
    USERS ||--o{ NOTIFICATIONS : "receives"

    BRANCHES ||--o{ CUSTOMERS : "services"
    BRANCHES ||--o{ ACCOUNTS : "holds"
    BRANCHES ||--o{ TELLER_DRAWERS : "manages"
    BRANCHES ||--o{ BRANCH_APPROVAL_REQUESTS : "governs"

    CUSTOMERS ||--o{ ACCOUNTS : "owns"
    CUSTOMERS ||--o| CUSTOMER_RISK_PROFILES : "scored_in"
    CUSTOMERS ||--o{ LOANS : "borrows"

    ACCOUNTS ||--o| ACCOUNT_TRANSACTION_LIMITS : "bounded_by"
    ACCOUNTS ||--o{ ACCOUNT_STATUS_HISTORY : "tracks"
    ACCOUNTS ||--o{ TRANSACTIONS : "debits_or_credits"
    ACCOUNTS ||--o{ LOANS : "disburses_to"
    ACCOUNTS ||--o{ CHEQUES : "drawn_on"

    TRANSACTIONS ||--o{ TRANSACTION_AUDIT : "audited_by"
    TRANSACTIONS ||--o{ FAILED_TRANSACTIONS : "failure_log"
    TRANSACTIONS ||--o| RISK_ASSESSMENTS : "scored_by"
    RISK_ASSESSMENTS ||--o{ FRAUD_ALERTS : "raises"
    FRAUD_ALERTS ||--o{ RISK_INVESTIGATIONS : "escalated_to"

    LOANS ||--o{ LOAN_REPAYMENT_SCHEDULES : "amortized_into"
    LOANS ||--o{ LOAN_STATUS_HISTORY : "status_log"
    LOANS ||--o{ LOAN_DOCUMENTS : "verified_with"
    LOANS ||--o{ LOAN_CREDIT_ASSESSMENTS : "underwritten_by"

    USERS {
        bigint id PK
        varchar username UK
        varchar email UK
        varchar password_hash
        varchar status
        boolean enabled
    }
    ROLES {
        bigint id PK
        varchar name UK
        boolean is_system_role
        int hierarchy_level
    }
    PERMISSIONS {
        bigint id PK
        varchar name UK
        varchar module
    }
    BRANCHES {
        bigint id PK
        varchar branch_code UK
        varchar ifsc_code UK
        varchar operational_status
        numeric delegated_loan_approval_limit
    }
    CUSTOMERS {
        bigint id PK
        varchar customer_number UK
        bigint user_id FK
        bigint branch_id FK
        varchar email UK
        varchar kyc_status
    }
    ACCOUNTS {
        bigint id PK
        varchar account_number UK
        bigint customer_id FK
        bigint branch_id FK
        numeric balance
        varchar currency
        varchar status
        bigint version
    }
    TRANSACTIONS {
        bigint id PK
        varchar transaction_id UK
        varchar type
        bigint source_account_id FK
        bigint destination_account_id FK
        numeric amount
        varchar status
        timestamptz created_at
    }
    RISK_ASSESSMENTS {
        bigint id PK
        varchar transaction_id
        bigint account_id FK
        int risk_score
        varchar risk_level
        varchar triggered_rule
    }
    FRAUD_ALERTS {
        bigint id PK
        bigint risk_assessment_id FK
        varchar transaction_id
        bigint account_id FK
        varchar status
        varchar resolved_by
    }
    LOANS {
        bigint id PK
        varchar loan_id UK
        bigint customer_id FK
        bigint account_id FK
        bigint branch_id FK
        numeric amount
        numeric interest_rate
        int term_months
        numeric emi_amount
        varchar status
    }
    LOAN_REPAYMENT_SCHEDULES {
        bigint id PK
        bigint loan_id FK
        int installment_number
        date due_date
        numeric principal_amount
        numeric interest_amount
        varchar status
    }
    NOTIFICATION_OUTBOX {
        bigint id PK
        varchar event_type
        text payload_json
        varchar status
        int retry_count
    }
```

> Full 57-table relational breakdown and domain specs are documented in [ARCHITECTURE.md](ARCHITECTURE.md), [ROLE_PERMISSION_MATRIX.md](ROLE_PERMISSION_MATRIX.md), and [docs/LOGGING_DOCUMENTATION.md](docs/LOGGING_DOCUMENTATION.md).

---

## Monorepo Layout

```
banking-transaction-system/
├── backend/                  # Spring Boot 3 Java 17 LTS Service
│   ├── src/main/java/        # Controllers, services, models, repositories, outbox, fraud
│   ├── src/main/resources/   # Flyway migrations (V1-V14), application.yml, logback
│   └── src/test/java/        # Comprehensive test suite & high-concurrency benchmarks
├── frontend/                 # React 18 + TypeScript + Vite Single-Page App
│   ├── src/pages/            # Customer, Teller, Loan, Branch Manager, Risk, System Admin, Compliance
│   ├── src/services/         # Complete Axios REST & WebSocket API clients
│   ├── src/types/            # Domain interfaces and API payload types
│   └── nginx.conf            # Production Nginx reverse proxy configuration
├── database/                 # Flyway migrations, seed scripts, analytical reports
├── docker-compose.yml        # Multi-container orchestration (PostgreSQL, Backend, Frontend)
├── benchmark-harness.ps1     # High-concurrency performance benchmark launcher
├── ARCHITECTURE.md           # In-depth architectural specifications & Mermaid diagrams
└── README.md                 # Project documentation and guide
```

---

## Quickstart & Docker Compose Orchestration

### 1. Launch Multi-Container Environment (Single Command)

```bash
docker-compose up --build
```

The orchestration will automatically provision:
* **PostgreSQL Database** (`postgres:16-alpine` on port `5432`)
* **Spring Boot Core Engine** (Eclipse Temurin Java 17 LTS on port `8080`)
* **React Frontend SPA & Nginx** (served on port `3000`)

### 2. Access Web Applications

* **Customer Banking Portal:** `http://localhost:3000/customer`
* **Bank Teller Workbench:** `http://localhost:3000/teller`
* **Loan Officer Workbench:** `http://localhost:3000/loans`
* **Branch Manager Command Center:** `http://localhost:3000/branch-manager`
* **Risk Analyst Surveillance Center:** `http://localhost:3000/risk-analyst`
* **System Administration Console:** `http://localhost:3000/system-admin`
* **Admin & Compliance Dashboard:** `http://localhost:3000/admin`
* **Security & MFA Center:** `http://localhost:3000/security`
* **Backend Health & Metrics:** `http://localhost:8080/actuator/health`

### Default Demo Accounts (`firstname_lastname`, Password: `password`)

| Username | Full Name | Role | Branch / Scope |
| :--- | :--- | :--- | :--- |
| `aarav_sharma` | Aarav Sharma | `CUSTOMER` (`ACC1001`) | `BR001` |
| `priya_patel` | Priya Patel | `CUSTOMER` (`ACC2004`) | `BR001` |
| `rohan_kulkarni` | Rohan Kulkarni | `TELLER` (`EMP2041` / `TLR101`) | `BR001` • `DRW-BR001-01` |
| `daniel_brooks` | Daniel Brooks | `TELLER` (`EMP2042` / `TLR201`) | `BR002` • `DRW-BR002-01` |
| `vikram_mehta` | Vikram Mehta | `BRANCH_MANAGER`, `BANK_MANAGER` (`EMP1010` / `BMGR101`) | `BR001` Oversight |
| `sanjay_kapoor` | Sanjay Kapoor | `BRANCH_MANAGER` (`EMP1020` / `BMGR201`) | `BR002` Oversight |
| `ananya_verma` | Ananya Verma | `LOAN_OFFICER` (`EMP3041` / `LO301`) | `BR001` Credit Underwriting |
| `meera_iyer` | Meera Iyer | `LOAN_OFFICER` (`EMP3042` / `LO302`) | `BR002` Credit Underwriting |
| `kavya_nair` | Kavya Nair | `RISK_ANALYST` (`EMP4010` / `RA401`) | `BR001` Risk Surveillance |
| `arjun_rao` | Arjun Rao | `RISK_ANALYST` (`EMP4020` / `RA402`) | `BR002` Risk Surveillance |
| `nisha_deshmukh` | Nisha Deshmukh | `SYSTEM_ADMIN` (`EMP9001` / `SYSADM01`) | Primary Technical Admin (Zero Financial Auth) |
| `kabir_sen` | Kabir Sen | `SYSTEM_ADMIN` (`EMP9002` / `SYSADM02`) | Delegated Technical Admin (Zero Financial Auth) |
| `elena_rostova` | Elena Rostova | `AUDITOR` | Read-Only Audit |
| `system_administrator` | System Administrator | `ADMIN` | Global |

---

## Local Development & Manual Build

### Prerequisites
* **JDK 17 LTS** (`java -version`)
* **Apache Maven 3.9+** (`mvn -v`)
* **Node.js 20+ & npm** (`node -v`)
* **PostgreSQL 16+ or 18+** running on `localhost:5432` (`banking_db`)

### Adaptive MFA Environment Variables
Configure via `.env` or environment variables (defaults in `backend/src/main/resources/application.yml`):
- `AMFA_ENABLED=true`: Enable/disable adaptive risk-based MFA enforcement.
- `AMFA_SECRET_ENCRYPTION_KEY`: Base64 256-bit AES key used to encrypt TOTP secrets at rest.
- `AMFA_OTP_EXPIRATION_SECONDS=300` / `AMFA_OTP_RESEND_COOLDOWN_SECONDS=60` / `AMFA_OTP_MAX_ATTEMPTS=5`.
- `AMFA_HIGH_VALUE_TRANSFER_THRESHOLD=25000` / `AMFA_CRITICAL_VALUE_TRANSFER_THRESHOLD=500000`.
- `AMFA_MAX_FAILED_LOGIN_ATTEMPTS=5` / `AMFA_LOCKOUT_DURATION_MINUTES=15`.
- Optional SMTP delivery: set `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` (falls back cleanly to masked outbox notifications when SMTP is not configured).

### Verification & Testing Commands

```bash
# 1. Run Backend Test Suite (Includes Unit, Integration & Security Tests)
cd backend
mvn test

# 2. Run High-Concurrency Performance Benchmark
mvn test -Dtest=HighConcurrencyBenchmarkTest

# 3. Build & Verify Frontend SPA
cd ../frontend
npm install
npm run build
```

---

## Database DDL, Seed Data & Reporting SQL

* **Versioned DDL & Migrations (`V1`–`V14`):** [database/migrations/](database/migrations/README.md) (mirrored in `backend/src/main/resources/db/migration/`), covering 14 core banking/audit tables ([V1__init_schema.sql](database/migrations/V1__init_schema.sql)), RBAC/MFA/loan/teller/branch/risk/admin schemas (`V2`–`V13`), and high-concurrency fraud/audit indexes ([V14__add_simulation_perf_indexes.sql](database/migrations/V14__add_simulation_perf_indexes.sql)).
* **Standalone Seed Data:** [database/seed/sample_seed.sql](database/seed/sample_seed.sql) ([guide](database/seed/README.md)) populates demo customers, accounts (`ACC1001`, `ACC2004`), roles, and loan officers.
* **Production & Simulation Reporting SQL (`01`–`08`):** [database/reports/](database/reports/README.md) includes analytical rollups, customer statements, underwriting tiers, `EXPLAIN (ANALYZE, BUFFERS)` index verification ([07_explain_analyze_plans.sql](database/reports/07_explain_analyze_plans.sql)), and ACID consistency/deadlock auditing ([08_simulation_consistency_audit.sql](database/reports/08_simulation_consistency_audit.sql)).

---

## Performance Test Results & Analysis

### 1. Multi-Threaded Saturation Scaling (`HighConcurrencyBenchmarkTest`)
Results executed against PostgreSQL under multi-threaded saturation (`0` deadlocks, `0.00` balance drift):

| Concurrency Level | Target Transactions | Duration | Throughput (TPS) | Min Latency | p50 (Median) | p95 Latency | p99 Latency | Deadlocks | Invariant Drift |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **1 Worker Thread** | 50 txns | 3.21 s | **15.57 TPS** | 30 ms | 53 ms | 112 ms | 321 ms | **0** | **0.00** |
| **5 Worker Threads** | 100 txns | 1.78 s | **56.05 TPS** | 28 ms | 81 ms | 188 ms | 302 ms | **0** | **0.00** |
| **10 Worker Threads** | 200 txns | 3.88 s | **51.53 TPS** | 19 ms | 131 ms | 538 ms | 942 ms | **0** | **0.00** |
| **20 Worker Threads** | 300 txns | 5.04 s | **59.54 TPS** | 17 ms | 215 ms | 915 ms | 1319 ms | **0** | **0.00** |

* **Deadlock Invariant:** 100 bidirectional cross-transfers on shared accounts -> **0 Deadlocks**.
* **Conservation of Money:** 150 concurrent transfers -> **Zero drift**, no negative balances.
* **Concurrent Storm Replay:** 10 threads firing duplicate `transactionId` -> Exactly 1 deposit processed, 9 idempotent hits.
* **Testcontainers Concurrent Overdraft Proof (`EndToEndBankingIntegrationTest`):** 8 simultaneous withdrawal threads against a `5,000.00` PostgreSQL 16 account withdrawing `1,000.00` each -> strictly 5 succeeded, 3 rejected, final DB balance **`0.00`**.

### 2. 50,000-Transaction Concurrency & Consistency Suite (`Simulation50kBenchmarkSuite`)
Seeded workload (`seed=20261205`, `100` active isolated accounts + insufficient-balance & frozen probes) executed against isolated Testcontainers PostgreSQL 16 (`max_connections=300`, `BankingHikariCP` `maximum-pool-size=220`) via `TransactionServiceImpl`:

| Run ID | Workers | Submitted | Succeeded | Rejected (Biz) | Duplicate Hits | Errors | Throughput (TPS) | P50 / P95 / P99 (ms) | Peak Conns | Deadlocks | Balance Drift |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | :--- | ---: | ---: | ---: |
| **`SIM50K-1W`** *(pre-tuning)* | 1 | 50,000 | 48,501 | 1,000 | 499 | **0** | **40.90 TPS** | `22 / 40 / 59` | 3 | **0** | **0.00** |
| **`SIM50K-10W`** *(pre-tuning)* | 10 | 50,000 | 48,501 | 1,000 | 499 | **0** | **45.00 TPS** | `65 / 127 / 180` | 20 | **0** | **0.00** |
| **`SIM50K-25W`** *(pre-tuning)* | 25 | 50,000 | 48,501 | 1,000 | 499 | **0** | **35.21 TPS** | `120 / 268 / 468` | 44 | **0** | **0.00** |
| **`SIM50K-50W`** *(tuned)* | 50 | 50,000 | 48,501 | 1,000 | 499 | **0** | **271.19 TPS** | `144 / 418 / 702` | 74 | **0** | **0.00** |
| **`SIM50K-100W`** *(tuned)* | 100 | 50,000 | 48,501 | 1,000 | 499 | **0** | **266.42 TPS** | `233 / 1106 / 2274` | 131 | **0** | **0.00** |

* **Bottleneck Findings & Applied Tunings:**
  1. **Connection Pool Multiplication (`REQUIRES_NEW`):** Each transaction holds an outer `READ_COMMITTED` connection plus inner `REQUIRES_NEW` connections for fraud evaluation (`RuleBasedFraudDetectionEngine`) and rollback failure auditing (`TransactionAuditServiceImpl`). Sizing HikariCP `> 2 × workerThreads` (`220` max pool) prevented starvation up to 100 workers (peak `131` active connections at `100W`).
  2. **Synchronous Console Log Contention (`6x–7.7x` Speedup After Fix):** `application.yml`'s `DEBUG` default initially bypassed `<springProfile name="benchmark">`, generating ~188 MB of synchronous `ConsoleAppender` locks during `1W`–`25W`. Adding [application-benchmark.properties](backend/src/test/resources/application-benchmark.properties), [V14__add_simulation_perf_indexes.sql](backend/src/main/resources/db/migration/V14__add_simulation_perf_indexes.sql), scalar `COUNT(t)` in `VelocityRule`, and inter-tier `VACUUM ANALYZE` boosted `50W` to **`271.19 TPS`** (`184.4 s`) and `100W` to **`266.42 TPS`** (`187.7 s`) with zero deadlocks (`0`) and exact SQL conservation (`balancedInvariantPassed=true`).

> **Detailed Reports:** [Performance Benchmark Report](docs/PERFORMANCE_BENCHMARK_REPORT.md) • [Database Consistency Report](docs/DATABASE_CONSISTENCY_REPORT.md) • [Concurrency Test Report](docs/CONCURRENCY_TEST_REPORT.md)

---

## Design Note: Transaction Boundaries, Locking, Idempotency & Index Choices

### 1. Transaction Boundaries
* **Commit-Inside-Lock Unit (`READ_COMMITTED` via `TransactionTemplate`):** `TransactionServiceImpl` opens its `READ_COMMITTED` DB transaction via `TransactionTemplate` **inside** `IdempotencyManager.executeIdempotent`'s per-`transactionId` `ReentrantLock`. Because PostgreSQL commits before the lock is released, concurrent duplicate retries observe the committed `transactions` row immediately rather than racing on an uncommitted insert.
* **Independent Audit & Fraud Persistence (`REQUIRES_NEW`):** `RuleBasedFraudDetectionEngine.evaluateTransaction(...)` and failure recording (`TransactionAuditServiceImpl.recordFailure`) run in `Propagation.REQUIRES_NEW` so forensic risk scores, fraud alerts, and rejected attempts persist even when the outer financial transaction rolls back (e.g., insufficient funds or frozen account).
* **Commit-Safe Structured Logging:** `TransactionLoggingService` registers `TransactionSynchronizationManager` callbacks so `SUCCESS` logs emit strictly inside `afterCommit()` and rollbacks log inside `afterCompletion(STATUS_ROLLED_BACK)`.

### 2. Concurrency & Locking Strategy
* **Pessimistic Row-Level Write Locks (`SELECT ... FOR UPDATE`):** Preferred over optimistic `@Version` retry loops on hot ledger rows; `findByAccountNumberWithPessimisticLock` and `findByIdWithPessimisticLock` serialize concurrent mutations cleanly at the database row level with zero lost updates (`Account.@Version` remains active for administrative status/metadata updates).
* **Deterministic Deadlock Prevention:** Bidirectional transfers sort account primary keys ascending (`min(sourceId, destId)` before `max(sourceId, destId)`) before acquiring `FOR UPDATE` locks, eliminating circular-wait cycles (`0` deadlocks across all benchmark and integration suites).

### 3. Multi-Layer Idempotency
* `IdempotencyManager` enforces three layers: (1) fast-path read-only transaction lookup (`findExisting` via `readOnlyTemplate`, safely hydrating lazy account references without `LazyInitializationException`), (2) in-flight per-`transactionId` `ConcurrentHashMap<String, ReentrantLock>` serialization covering the full commit boundary, and (3) PostgreSQL `UNIQUE (transaction_id)` constraint catching multi-node commit races cleanly.

### 4. Index Choices (`V1`–`V14` & Query Plans)
Key B-Tree and composite indexes verified in [database/reports/07_explain_analyze_plans.sql](database/reports/07_explain_analyze_plans.sql) and [V14__add_simulation_perf_indexes.sql](backend/src/main/resources/db/migration/V14__add_simulation_perf_indexes.sql):
* **`idx_accounts_account_num` & `accounts_account_number_key` (Unique):** Constant/log-time row lookup and targeted `FOR UPDATE` lock acquisition without scanning `accounts`.
* **`idx_transactions_txn_id` & `transactions_transaction_id_key` (Unique):** Sub-millisecond idempotency key lookup and storage-level duplicate prevention.
* **`idx_transactions_source_acc (source_account_id, created_at)` & `idx_transactions_dest_acc (destination_account_id, created_at)`:** Covering composite indexes supporting paginated statements and scalar `COUNT(t)` velocity checks via Index Scans instead of Sequential Scans.
* **`idx_failed_tx_account_created (account_id, created_at)`, `idx_fraud_alerts_txn_id`, `idx_risk_assessments_txn_id` (`V14`):** Added to index `RapidRepeatedFailuresRule` failure-window counts inside `REQUIRES_NEW` and transaction-scoped audit/cleanup queries.
* **`idx_accounts_customer_id`, `idx_transactions_status_created`, `idx_fraud_alerts_status`, `idx_outbox_status_created`:** Isolate analytical rollups, fraud alert queues, and pending outbox polling under sustained table growth.

> See [docs/design-decisions/locking-and-concurrency.md](docs/design-decisions/locking-and-concurrency.md) for the full concurrency ADR.

---

## Core REST API Specification

| Module | Method | Endpoint | Description |
| :--- | :--- | :--- | :--- |
| **Auth** | `POST` | `/api/auth/login` | Authenticate user & evaluate adaptive MFA risk (returns full JWT or `MFA_PENDING` challenge) |
| **Auth** | `POST` | `/api/auth/change-password` | Update password with mandatory AMFA challenge verification |
| **AMFA** | `POST` | `/api/auth/mfa/send-otp` | Generate salted 6-digit Email OTP (5-min expiry, 60s cooldown) |
| **AMFA** | `POST` | `/api/auth/mfa/verify-otp` | Verify OTP hash, prevent replay, optionally trust device |
| **AMFA** | `POST` | `/api/auth/mfa/totp/setup` | Generate AES-GCM encrypted Base32 secret & `otpauth://` QR URI |
| **AMFA** | `POST` | `/api/auth/mfa/totp/verify` | Verify RFC 6238 6-digit TOTP code & enroll authenticator app |
| **AMFA** | `GET` | `/api/auth/mfa/status` | Retrieve MFA enrollment, preferred method, and trusted device count |
| **AMFA** | `POST` | `/api/auth/mfa/enable` | Enable MFA (`EMAIL_OTP` or `TOTP`) |
| **AMFA** | `POST` | `/api/auth/mfa/disable` | Disable MFA (requires current password + active OTP/TOTP factor) |
| **AMFA** | `GET` | `/api/auth/mfa/devices` | List registered trusted devices for the user |
| **AMFA** | `DELETE` | `/api/auth/mfa/devices/{deviceId}` | Revoke a specific trusted device (`DELETE /devices` revokes all) |
| **AMFA** | `POST` | `/api/auth/mfa/transaction-challenge` | Create a transaction-bound verification challenge |
| **Security** | `GET` | `/api/auth/security-events` | Paginated login activity & security alert audit log |
| **Accounts** | `GET` | `/api/accounts` | Paginated listing of customer accounts |
| **Accounts** | `GET` | `/api/accounts/transfer-targets` | Active transfer beneficiary accounts for customer transfers |
| **Accounts** | `GET` | `/api/accounts/{accountNumber}/risk-profile`| Fetch account balance, limits, and risk profile |
| **Accounts** | `PUT` | `/api/accounts/{accountNumber}/freeze` | Place administrative freeze on account |
| **Accounts** | `PUT` | `/api/accounts/{accountNumber}/unfreeze` | Restore frozen account with audit remark |
| **Accounts** | `PUT` | `/api/accounts/{accountNumber}/limits` | Update daily and per-transaction limits |
| **Transactions**| `POST`| `/api/transactions/deposit` | Execute deposit with row-level locking |
| **Transactions**| `POST`| `/api/transactions/withdraw` | Execute withdrawal with balance validation |
| **Transactions**| `POST`| `/api/transactions/transfer` | Execute atomic cross-transfer with deadlock prevention |
| **Loans** | `POST` | `/api/loans/apply` | Submit personal or commercial loan application |
| **Loans** | `GET` | `/api/loans` | Filtered loan list (status, applicant, search) |
| **Loans** | `PUT` | `/api/loans/{loanId}/review` | Loan Officer underwriting decision |
| **Loans** | `POST` | `/api/loans/{loanId}/disburse` | Disburse approved loan directly to account |
| **Analytics** | `GET` | `/api/analytics/overview` | High-level system KPI metrics |
| **Analytics** | `GET` | `/api/analytics/trends` | Daily transaction volume & throughput trends |
| **Analytics** | `GET` | `/api/analytics/top-accounts` | Top accounts by settled turnover volume |
| **Fraud** | `GET` | `/api/fraud/alerts` | Live queue of fraud surveillance alerts |
| **Notifications**| `GET`| `/api/notifications` | User notifications with unread tracking |
| **Teller** | `GET` | `/api/teller/dashboard` | Real-time branch KPI summary, drawer cash balance & recent queue metrics |
| **Teller** | `GET` | `/api/teller/customers` | Branch-scoped customer search with KYC filter & masked contact view |
| **Teller** | `PUT` | `/api/teller/customers/{id}/kyc` | Supervisor-only (`KYC_VERIFY`) customer KYC status update |
| **Teller** | `GET` | `/api/teller/accounts/{acc}` | Branch-isolated account detail & balance enquiry (`/statement` for history) |
| **Teller** | `GET/POST` | `/api/teller/drawer` | Drawer status, `/open`, auditable `/adjust` (shortage/excess/replenishment), `/reconcile` |
| **Teller** | `POST` | `/api/teller/drawer/reconciliations/{id}/verify` | Dual-control manager EOD cash reconciliation verification |
| **Teller** | `POST` | `/api/teller/cash/deposit` | Atomic counter cash deposit (account + drawer ledger credit) |
| **Teller** | `POST` | `/api/teller/cash/withdrawal` | Verified counter cash withdrawal with account & drawer balance validation |
| **Teller** | `POST` | `/api/teller/transfers` | Assisted internal / same-branch / inter-branch / simulated NEFT-RTGS-IMPS transfer with AMFA |
| **Teller** | `POST` | `/api/teller/transactions/{id}/reversal-request` | Log reversal request (`/reversals/{id}/decision` for manager approval) |
| **Teller** | `GET/POST` | `/api/teller/cheques` | Cheque deposit/stop-payment register (`/cheques/{ref}/status` for clearing) |
| **Teller** | `GET/POST` | `/api/teller/service-requests` | Branch service requests & `/decision` supervisor approval workflow |
| **Teller** | `GET/POST/PATCH` | `/api/teller/complaints` | Customer disputes & complaints logging, escalation & supervisor resolution |
| **Teller** | `GET` | `/api/teller/reports/daily` | Daily branch teller summary & `/reports/export/csv` downloadable audit CSV |
| **Loan Officer** | `GET` | `/api/loan-officer/dashboard` | 9 KPI summary cards, monthly stats, pending tasks, upcoming EMIs & portfolio overview |
| **Loan Officer** | `GET` | `/api/loan-officer/customers` | Branch-scoped loan customer search, KYC, employment/income, liabilities & exposures |
| **Loan Officer** | `GET/POST` | `/api/loan-officer/applications` | Search, create (`PERSONAL`, `HOME`, `EDUCATION`, `VEHICLE`, `BUSINESS`, `GOLD`), assign & stage workflow |
| **Loan Officer** | `GET/POST` | `/api/loan-officer/applications/{id}/documents` | Secure upload, download (`/documents/{docId}/download`), verify or reject supporting documents |
| **Loan Officer** | `POST` | `/api/loan-officer/applications/{id}/credit-assessment` | Reducing-balance EMI, DTI, LTV, eligibility & risk rating calculator (`assessments/simulate` for preview) |
| **Loan Officer** | `POST/GET` | `/api/loan-officer/applications/{id}/recommend` | Submit maker recommendation; `/approvals/{id}/decision` for Bank Manager/Admin final sanction |
| **Loan Officer** | `POST/GET` | `/api/loan-officer/applications/{id}/disbursement-initiate` | Condition/beneficiary checks; `/disbursements/{id}/authorize` credits ledger & generates EMI schedule |
| **Loan Officer** | `GET` | `/api/loan-officer/repayments/{loanId}` | Track amortization installments (`UPCOMING`, `DUE`, `PAID`, `OVERDUE`, `WAIVED`) |
| **Loan Officer** | `GET/POST` | `/api/loan-officer/overdue` | DPD delinquency aging & `/overdue/{loanId}/follow-up` recovery commitment/escalation log |
| **Loan Officer** | `GET/POST` | `/api/loan-officer/communications` | Internal notification dispatch & communication history audit |
| **Loan Officer** | `GET` | `/api/loan-officer/portfolio` | Category distribution, approval ratios, monthly trends & `/reports/export/csv` |
| **Branch Manager** | `GET` | `/api/branch-manager/dashboard` | Executive branch dashboard with 10 KPIs, 8 charts & 8 operational panels |
| **Branch Manager** | `GET/PUT` | `/api/branch-manager/branch` | View & update assigned branch config, operating hours, vault & thresholds |
| **Branch Manager** | `GET/POST` | `/api/branch-manager/employees` | Staff roster, performance metrics, `/assign` tasks & `/suspension-request` |
| **Branch Manager** | `GET/PUT` | `/api/branch-manager/customers` | Masked customer directory & `/{id}/kyc` review; `/accounts` & `/control-request` |
| **Branch Manager** | `GET/POST` | `/api/branch-manager/transactions` | High-value/failed/reversed monitoring, receipt audit & `/escalate` suspicious activity |
| **Branch Manager** | `GET/POST` | `/api/branch-manager/cash` | Vault cash, teller drawers & `/reconciliations/{id}/review` verification |
| **Branch Manager** | `GET/POST` | `/api/branch-manager/loans` | Branch loan oversight & `/{loanId}/decision` respecting delegated approval limits |
| **Branch Manager** | `GET/POST` | `/api/branch-manager/approvals` | Unified Maker-Checker approval queue (`PENDING` / `ESCALATED` / `APPROVED` / `REJECTED`) |
| **Branch Manager** | `GET/POST` | `/api/branch-manager/risk` | Fraud alert acknowledgement & `/fraud-alerts/{id}/escalate` (evidence immutable) |
| **Branch Manager** | `GET` | `/api/branch-manager/reports` | Date-filtered branch reports, `/compliance`, `/audit-logs` & `/reports/export/csv` |
| **Risk Analyst** | `GET` | `/api/risk-analyst/dashboard` | 8 KPI cards, 6 telemetry charts (unverified alerts vs confirmed cases), queue & live feed |
| **Risk Analyst** | `GET/POST` | `/api/risk-analyst/transactions` | Behavioral baseline comparison (`/{id}`) & suspicious flag/review documentation (`/{id}/review`) |
| **Risk Analyst** | `GET/POST` | `/api/risk-analyst/alerts` | Fraud alert triage, assignment, false-positive justification, linking & escalation (`/{id}/action`) |
| **Risk Analyst** | `GET/POST` | `/api/risk-analyst/customers` | Explainable customer risk profiles (KYC, velocity, alert history, loan exposure) & recompute (`/{id}/assess`) |
| **Risk Analyst** | `GET/POST` | `/api/risk-analyst/accounts` | Dormancy, repeated alert & linked account monitoring + Maker-Checker `/{acc}/restriction-request` |
| **Risk Analyst** | `GET/POST` | `/api/risk-analyst/cases` | State-machine investigation workspace (`/{id}/transition`, `/{id}/notes`, multipart `/evidence`, `/evidence/{id}/download`) |
| **Risk Analyst** | `GET/POST` | `/api/risk-analyst/loans` | Verification/repayment loan risk indicators & `/{loanId}/escalate` |
| **Risk Analyst** | `GET/POST` | `/api/risk-analyst/rules` | Read-only risk engine catalog, `/{id}/change-request` proposal & Admin-only `rule-change-requests/{ref}/decision` |
| **Risk Analyst** | `GET` | `/api/risk-analyst/reports` | Period risk reports, `/reports/export` (masked CSV `****XXXX`) & `/audit-logs` |
| **System Admin** | `GET` | `/api/system-admin/dashboard` | 8 live operational KPIs, Actuator health, Micrometer telemetry & analytics charts |
| **System Admin** | `GET/POST/PUT` | `/api/system-admin/users` | Search accounts, inspect masked PII (`/{username}`), create, update & `/status` w/ session revoke |
| **System Admin** | `GET/POST/PUT` | `/api/system-admin/roles/matrix` | RBAC permission matrix, non-financial custom role creation, assignment & `/privileged-requests/{ref}/decision` |
| **System Admin** | `GET/POST/PUT` | `/api/system-admin/branches` | Technical branch provisioning, hours/IFSC config & status toggles (no vault/limit authority) |
| **System Admin** | `GET/PUT/POST` | `/api/system-admin/configs` | Typed settings & feature flags, Maker-Checker `/config-requests/{ref}/decision` & `/rollback` |
| **System Admin** | `GET/POST/PUT` | `/api/system-admin/security/overview` | Failed/suspicious auth, live JWT `/sessions/{id}/revoke`, `/incidents` lifecycle & `/reauthenticate` |
| **System Admin** | `GET/POST/PUT` | `/api/system-admin/integrations` | Masked secret registry (`****`), live DB/Actuator `/probe`, `/notifications` & `/announcements` |
| **System Admin** | `GET/POST` | `/api/system-admin/backups` | Honest `pg_dump`/runtime backup status (`NOT_CONFIGURED` if unconfigured) & dual-control `/recovery-requests` |
| **System Admin** | `GET` | `/api/system-admin/audit-logs/search` | Immutable `@Immutable` technical audit search & `/audit-logs/export` CSV report |

---

## Enterprise System Administrator Module Architecture (Migration V13)

Flyway migration `V13__system_admin_module_schema.sql` introduces the `SYSTEM_ADMIN` role, **47 granular `SYSTEM_*` permissions**, `roles.is_system_role`/`hierarchy_level`, `users.status`/`verification_status`, `system_admin_profiles` (`nisha_deshmukh` `SYSADM01` Primary Admin, `kabir_sen` `SYSADM02` Delegated Admin), JWT-tracked `user_sessions`, typed `system_configurations`, `configuration_change_requests`, `system_announcements`, `notification_templates`, `integration_configurations`, `security_incidents`, `privileged_access_requests`, `backup_executions`, `recovery_requests`, and immutable `system_audit_logs`.

* **Strict Technical vs. Financial Separation of Duties:** `SYSTEM_ADMIN` is blocked (`403 Forbidden`) from financial postings, balance/limit changes, account freezes, loan approvals/disbursements, teller/branch approvals, fraud alert resolutions, and assigning restricted financial permissions to custom roles.
* **No Self-Lockout, Last-Admin Guard & Maker-Checker Governance:** Prevents self-suspension, revoking/suspending the last active `SYSTEM_ADMIN`, and self-approving sensitive configuration weakenings, privileged role grants, or DR recovery requests (`PRIMARY_SYSTEM_ADMIN` + step-up `/reauthenticate` required). Live session revocation immediately invalidates active JWT `jti` tokens (`401 Unauthorized`).

---

## Enterprise Risk Analyst Module Architecture (Migration V12)

Flyway migration `V12__risk_analyst_module_schema.sql` introduces **35 granular `RISK_*` permissions**, `risk_analyst_profiles` (`kavya_nair` `RA401` on `BR001`, `arjun_rao` `RA402` on `BR002`), explainable `customer_risk_profiles`, investigation workbench (`risk_investigations`, `risk_case_notes`, `risk_evidence`), `risk_rules`, `risk_rule_change_requests`, `risk_escalations`, and immutable `risk_audit_logs`.

* **Segregation of Duties & Dual Control:** `RISK_ANALYST` cannot directly freeze/unfreeze accounts, edit limits, approve/disburse loans, alter customer balances, or approve production rule changes (`RISK_RULE_CHANGE_APPROVE` reserved for `ADMIN`). Account restrictions route through `BranchApprovalRequest` Maker-Checker review.
* **Branch Isolation & Strict Investigation State Machine:** Branch-assigned analysts are restricted to their assigned branch (`403 Forbidden` cross-branch). Investigation statuses enforce valid transitions (`NEW -> ASSIGNED -> UNDER_INVESTIGATION -> AWAITING_INFORMATION -> ESCALATED -> RESOLVED -> CLOSED`).

---

## Branch Manager Module Architecture (Migration V11)

Flyway migration `V11__branch_manager_module_schema.sql` introduces the `BRANCH_MANAGER` role, **40 granular `BRANCH_*` permissions**, extended branch configuration columns on `branches`, `branch_manager_profiles` (`vikram_mehta` `BMGR101` on `BR001`, `sanjay_kapoor` `BMGR201` on `BR002`), centralized `branch_approval_requests`, `fraud_alert_escalations`, `employee_assignments`, and immutable `branch_audit_logs`.

* **Branch Isolation & Authority Limits:** Branch Managers are locked strictly to their assigned branch (`403 Forbidden` on cross-branch queries) and delegated limits (`delegated_txn_limit`, `delegated_loan_limit`); requests above delegated authority must be escalated to HQ.
* **Maker-Checker & Immutable Evidence:** Managers cannot self-approve requests they initiated, cannot directly alter account balances or completed transactions, and can acknowledge/escalate fraud alerts without altering forensic `risk_assessments`.

---

## Bank Loan Officer Module Architecture (Migration V10)

Flyway migration `V10__loan_officer_module_schema.sql` introduces 25 granular `LOAN_*` permissions (`role_permissions`), `loan_officer_profiles` (linking `EMP_ID`, `OFFICER_ID`, `branch_id`, `department`, and approval ceilings), and 8 lifecycle tables (`loan_documents`, `loan_document_verifications`, `loan_credit_assessments`, `loan_approval_requests`, `loan_disbursements`, `loan_follow_ups`, `loan_communications`, `loan_audit_logs`).

* **Maker-Checker & Authority Controls:** `LOAN_OFFICER` submits underwriting recommendations (`APPROVAL_PENDING`) and disbursement readiness checks, while final sanction (`LOAN_FINAL_APPROVE`) and ledger release (`LOAN_DISBURSEMENT_APPROVE`) require independent `BANK_MANAGER` or `ADMIN` authorization (self-approval rejected).
* **Financial Calculations:** Reducing-balance `EMI = P * r * (1+r)^n / ((1+r)^n - 1)`, `DTI = (Total Monthly Debt / Gross Monthly Income) * 100`, and `LTV = (Requested Loan / Collateral Value) * 100`.
* **Branch & Assignment Isolation:** Officers access only their assigned branch's customers and unassigned or officer-assigned loan files; `LN_SEED_BR2_01` / `CUST2001` in `BR002` return `403 Forbidden` to `BR001` staff.

---

## Bank Teller Module Architecture (Migration V9)

Flyway migration `V9__teller_module_schema.sql` adds fine-grained authority RBAC (`permissions`, `role_permissions`), multi-branch assignment & isolation (`branches`, `teller_profiles`), atomic counter cash management (`teller_drawers`, `cash_drawer_transactions`, `cash_reconciliations`), cheque clearing (`cheques`), lifecycle service requests (`service_requests`), disputes (`customer_complaints`), reversal requests (`transaction_reversal_requests`), and dual-control audit queues (`teller_approval_requests`).

* **Segregation of Duties:** Tellers cannot self-approve reversals, clear/bounce cheques, approve KYC verification, resolve escalated complaints, or verify their own EOD drawer reconciliations; `BANK_MANAGER` and `ADMIN` enforce dual control and cannot approve requests they themselves initiated.
* **Branch Isolation:** Staff assigned to `BR001` are blocked with HTTP `403` from querying or transacting on `BR002` customer records and accounts.

For full architectural designs and Mermaid diagrams, consult [ARCHITECTURE.md](ARCHITECTURE.md).

---

## Running with Docker (Full-Stack Container Deployment)

This repository runs end-to-end as a three-container stack (`postgres:16-alpine`, Spring Boot `Java 17`, and `React 18 + Nginx`) without installing Java, Maven, PostgreSQL, or Node.js on the host:

```bash
# 1. Clone from GitHub and start PostgreSQL, Backend, and Frontend containers
git clone https://github.com/KARTIK25054/Banking-Transaction-System-Engine.git
cd Banking-Transaction-System-Engine
docker compose up --build
```

- **Provisioned Containers (`docker-compose.yml`):**
  - **`bank-postgres`** (`postgres:16-alpine` on port `5432`, database `banking_db`, persistent volume `pgdata`)
  - **`bank-backend`** (`Spring Boot 3.3.5` on port `8080`, automatically applies Flyway migrations `V1`–`V14` and demo seed data on startup)
  - **`bank-frontend`** (`React 18` SPA served by Nginx on port `3000`, proxying `/api` and `/ws` to `bank-backend`)
- **Verify Live Stack & Logs:**
  ```bash
  docker compose ps
  curl http://localhost:8080/actuator/health
  docker compose logs -f bank-backend
  ```
- **Access UI & Stop Stack:**
  - Open `http://localhost:3000` (sign in with demo user `aarav_sharma` / password `password`).
  - Stop containers cleanly with `docker compose down` (or `docker compose down -v` to reset the `pgdata` volume).
