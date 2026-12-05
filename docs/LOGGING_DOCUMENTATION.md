# Banking Transaction Management System — Structured Logging Documentation

**Stack:** SLF4J API + Logback Classic (`1.5.x` via Spring Boot `3.3.5`) + `net.logstash.logback:logstash-logback-encoder:8.0`  
**Zero Log4j2:** Uses Spring Boot's native Logback backend cleanly without conflicting logging bridges.

---

## 1. Logging Architecture

```
HTTP Request ──► MdcLoggingFilter (X-Correlation-Id ─► MDC)
                     │
                     ▼
        JwtAuthenticationFilter (user ─► MDC)
                     │
                     ▼
     Service Layer (TransactionServiceImpl, AccountServiceImpl, LoanServiceImpl, ApprovalService, RiskMonitoringService)
                     │
                     ├──► TransactionLoggingService (8-step structured events + account masking + afterCommit hook)
                     └──► ConcurrentTransactionExecutor / LoggingConfig MdcTaskDecorator (@Async propagation)
                     │
                     ▼
             Logback Classic (logback-spring.xml)
               ├── CONSOLE (human-readable pattern)
               ├── ASYNC_APP_FILE ──► logs/banking-application.log (Size + Date rolled .log.gz)
               ├── ASYNC_JSON_FILE ─► logs/banking-structured.json (LogstashEncoder JSON, rolled .json.gz)
               └── ERROR_FILE ──────► logs/banking-error.log (ThresholdFilter ERROR, rolled .log.gz)
```

---

## 2. SLF4J & Logback Roles

- **SLF4J (`org.slf4j.Logger`, `org.slf4j.MDC`):** Vendor-neutral logging facade used across all controllers, filters, services, and exception handlers (`0` raw `System.out` or `printStackTrace` calls).
- **Logback (`ch.qos.logback.classic`):** Active logging implementation configured in [logback-spring.xml](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/backend/src/main/resources/logback-spring.xml), driving appenders, filters, profile-based log levels, async buffering, and rolling policies.
- **Logstash Logback Encoder (`net.logstash.logback.encoder.LogstashEncoder`):** Serializes SLF4J events, `MDC` keys, and `StructuredArguments.kv(...)` pairs cleanly to machine-readable JSON without manual JSON string concatenation.

---

## 3. Log Levels & Environment Profiles

| Level | Usage Policy in Banking Services |
|---|---|
| `TRACE` | Fine-grained database outcome telemetry & high-frequency simulation steps when troubleshooting. |
| `DEBUG` | Internal lifecycle steps (request received, account/request validation passed, ledger staged, outbox enqueue). Enabled in `dev`/default profile. |
| `INFO` | Business milestones (commit-verified `SUCCESS` transaction receipts, simulation run summaries, account freeze/unfreeze, approval creation). |
| `WARN` | Expected business rejections (`INSUFFICIENT_BALANCE`, `ACCOUNT_FROZEN`, `TRANSACTION_LIMIT_EXCEEDED`), transaction rollbacks, risk/fraud triggers, MFA bypass blocks. |
| `ERROR` | Unexpected system/database failures caught by `GlobalExceptionHandler` or unexpected exceptions in background workers (`banking-error.log`). |

Profile tuning in [logback-spring.xml](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/backend/src/main/resources/logback-spring.xml):
- **`!prod & !benchmark` (`dev`, `default`, `isolated`):** `com.bank.transaction=DEBUG`, root `INFO`.
- **`prod`:** `com.bank.transaction=INFO`, `org.springframework.web=WARN`, `org.hibernate.SQL=WARN`, root `INFO`.
- **`benchmark`:** Sets `com.bank.transaction=WARN` (silences per-transaction console/INFO noise) while preserving `com.bank.transaction.security=INFO`, `com.bank.transaction.benchmark=INFO`, `TRANSACTION_SUMMARY_LOGGER=INFO`, and `ERROR_FILE`.

---

## 4. Structured JSON Logging & Commit-Safe Lifecycle

Transaction logs use [TransactionLoggingService.java](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/backend/src/main/java/com/bank/transaction/service/TransactionLoggingService.java) with `StructuredArguments.kv(...)` to emit:

- `timestamp` (ISO-8601 UTC)
- `level`
- `application` (`banking-transaction-system`)
- `correlationId`
- `simulationRunId` (during benchmark/simulation runs)
- `transactionReference`
- `transactionType` (`DEPOSIT`, `WITHDRAWAL`, `FUND_TRANSFER`)
- `sourceAccount` / `destinationAccount` (masked)
- `amount`
- `status` (`SUCCESS`, `REJECTED`, `ROLLED_BACK`, `FAILED`, `VALIDATION_FAILED`)
- `processingTimeMs`
- `errorCategory` / `errorMessage` (on failures/rejections)

### Transaction Lifecycle & Post-Commit Safety
[TransactionServiceImpl.java](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/backend/src/main/java/com/bank/transaction/service/TransactionServiceImpl.java) logs all 8 stages:
1. Request received (`DEBUG`)
2. Request/limit validation (`DEBUG` / `WARN`)
3. Account status validation (`DEBUG` / `WARN`)
4. Transaction processing started (`DEBUG`)
5. Database save outcome (`TRACE`)
6. Ledger balance update staged (`DEBUG`)
7. **Commit-aware completion (`TransactionSynchronizationManager.registerSynchronization`)**: `SUCCESS` (`INFO`) is emitted **inside `afterCommit()`**, never before commit; rollbacks trigger `afterCompletion(STATUS_ROLLED_BACK)` -> `ROLLED_BACK` (`WARN`).
8. Total `processingTimeMs` recorded alongside `durationMs` in MDC.

Sample structured JSON output:
```json
{"timestamp":"2026-12-04T17:19:44.946Z","message":"Transaction completed: ...","logger":"com.bank.transaction.service.TransactionLoggingService","thread":"main","level":"INFO","correlationId":"CORR-JSON-99","simulationRunId":"SIM-001","transactionReference":"TXN-JSON-1","transactionType":"FUND_TRANSFER","sourceAccount":"****2233","destinationAccount":"****5566","amount":2500.00,"status":"SUCCESS","processingTimeMs":88,"application":"banking-transaction-system"}
```

---

## 5. Correlation ID & MDC Context Management

- **HTTP Filter ([MdcLoggingFilter.java](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/backend/src/main/java/com/bank/transaction/config/MdcLoggingFilter.java)):**
  - Runs at `Ordered.HIGHEST_PRECEDENCE`.
  - Reads `X-Correlation-Id` header; validates against `^[A-Za-z0-9._-]{1,64}$` to block CRLF/log injection; generates `CORR-<12chars>` when absent or invalid.
  - Populates `MDC` (`correlationId`, `clientIp`, `requestUri`) and echoes `X-Correlation-Id` on the HTTP response.
  - Clears all request, transaction, and simulation MDC keys in a `finally` block.
- **Async Thread Propagation ([LoggingConfig.java](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/backend/src/main/java/com/bank/transaction/config/LoggingConfig.java), [ConcurrentTransactionExecutor.java](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/backend/src/main/java/com/bank/transaction/concurrency/ConcurrentTransactionExecutor.java)):**
  - Captures `MDC.getCopyOfContextMap()` before dispatch, binds onto worker threads, and restores previous/empty context in `finally` to prevent cross-request leakage.

---

## 6. Log Files, Rotation & Retention

Default directory: `backend/logs/` (configurable via `LOG_PATH` / `logging.file.path`).

| Appender | Active File | Archive Pattern | Max File Size | Retention | Cap |
|---|---|---|---|---|---|
| `ASYNC_APP_FILE` -> `APP_FILE` | `logs/banking-application.log` | `logs/banking-application-%d{yyyy-MM-dd}.%i.log.gz` | `10MB` | `30` days | `500MB` |
| `ASYNC_JSON_FILE` -> `JSON_FILE` | `logs/banking-structured.json` | `logs/banking-structured-%d{yyyy-MM-dd}.%i.json.gz` | `10MB` | `30` days | `500MB` |
| `ERROR_FILE` | `logs/banking-error.log` | `logs/banking-error-%d{yyyy-MM-dd}.%i.log.gz` | `10MB` | `30` days | `200MB` |

Both `APP_FILE` and `JSON_FILE` are wrapped in non-blocking Logback `AsyncAppender` (`queueSize=8192`, `neverBlock=true`) so burst I/O does not stall banking worker threads. Rotation was directly observed during load execution (`banking-application-2026-12-04.0..5.log.gz` and `banking-structured-2026-12-04.0..9.json.gz`).

---

## 7. Sensitive Data Masking Rules

- Raw passwords, JWTs, MFA/OTP secrets, PAN/card details, and unmasked customer identifiers are **never logged**.
- `TransactionLoggingService.maskAccountIdentifier(String)` masks account identifiers as `****<last4>` (e.g., `ACC987654321` -> `****4321`, short values -> `****`).
- `TransactionLoggingService.maskEmail(String)` masks email addresses (`john.doe@bank.com` -> `j***@bank.com`).
- Applied across `TransactionServiceImpl`, `AccountServiceImpl`, `LoanServiceImpl`, `ApprovalService`, and `RiskMonitoringService`.

---

## 8. How to Inspect Logs

```powershell
# Follow structured JSON records for a specific correlation ID
Get-Content backend\logs\banking-structured.json | Select-String "CORR-"

# Parse JSON log lines and filter by failed/rejected transactions
Get-Content backend\logs\banking-structured.json | ForEach-Object { $_ | ConvertFrom-Json } |
  Where-Object { $_.status -in @("REJECTED", "FAILED", "ROLLED_BACK") } |
  Select-Object timestamp, transactionReference, status, errorCategory, processingTimeMs

# View ERROR-only rolling log
Get-Content backend\logs\banking-error.log -Tail 50
```

---

## 9. Integration with 50,000-Transaction Simulation

- Implemented in [TransactionSimulationService.java](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/backend/src/main/java/com/bank/transaction/service/TransactionSimulationService.java) and triggered via [HighConcurrencyBenchmarkTest.java](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/backend/src/test/java/com/bank/transaction/benchmark/HighConcurrencyBenchmarkTest.java) or [benchmark-harness.ps1](file:///C:/Users/kfork/.gemini/antigravity/scratch/banking-transaction-system/benchmark-harness.ps1).
- Each run binds `simulationRunId` into worker MDC, tracks per-transaction latencies, separates business rejections from unexpected exceptions, and logs a structured summary via `TRANSACTION_SUMMARY_LOGGER` (`totalSubmitted`, `successfulCount`, `rejectedCount`, `unexpectedFailureCount`, `totalDurationMs`, `throughputTps`, `avgLatencyMs`, `p95LatencyMs`, `p99LatencyMs`).
- **Benchmarking Configuration Findings:**
  - Verbose small simulation (`SIM-SMALL-500`, `dev` profile, `BENCHMARK_LOG_PER_TXN=true`, `10` threads): `500 / 500` succeeded in `5,251 ms` (`95.22 TPS`, `avgLatency=103.34 ms`, `P95=377 ms`, `P99=612 ms`), emitting full structured logs.
  - High-volume execution (`SIM-50K-BENCH`, `50,000` target, `20` threads): Exercised Logback `10MB` `SizeAndTimeBasedRollingPolicy` into `.log.gz` and `.json.gz` archives and surfaced `BankingHikariCP` connection starvation at `20` threads when outer transactions (`20`) and `REQUIRES_NEW` audit/fraud transactions (`+20`) exceed `maximum-pool-size=30`. Setting concurrency `<= 10` threads (or raising `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE>=45`) alongside `SPRING_PROFILES_ACTIVE=benchmark` avoids connection timeouts and keeps console I/O overhead minimal without disabling security or `ERROR` logging.
