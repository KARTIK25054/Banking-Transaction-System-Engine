package com.bank.transaction.service;

import com.bank.transaction.config.MdcLoggingFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static net.logstash.logback.argument.StructuredArguments.kv;

/**
 * Centralized SLF4J structured logging service for banking transaction lifecycle telemetry,
 * sensitive identifier masking, commit-safe outcome logging, and simulation summary reporting.
 */
@Service
public class TransactionLoggingService {

    private static final Logger log = LoggerFactory.getLogger(TransactionLoggingService.class);
    private static final Logger summaryLog = LoggerFactory.getLogger("TRANSACTION_SUMMARY_LOGGER");

    private final boolean benchmarkPerTxnDetails;

    @Autowired
    public TransactionLoggingService(
            @Value("${banking.logging.benchmark-per-txn-details:false}") boolean benchmarkPerTxnDetails) {
        this.benchmarkPerTxnDetails = benchmarkPerTxnDetails;
    }

    public TransactionLoggingService() {
        this(false);
    }

    /**
     * Masks raw bank account numbers so full account identifiers are never exposed in logs.
     */
    public static String maskAccountIdentifier(String accountNumber) {
        if (accountNumber == null || accountNumber.isBlank()) {
            return "NA";
        }
        String trimmed = accountNumber.trim();
        if (trimmed.length() <= 4) {
            return "****";
        }
        return "****" + trimmed.substring(trimmed.length() - 4);
    }

    /**
     * Masks potentially sensitive references/emails before logging.
     */
    public static String maskEmail(String email) {
        if (email == null || !email.contains("@")) {
            return "***";
        }
        int at = email.indexOf('@');
        if (at <= 1) {
            return "***" + email.substring(at);
        }
        return email.charAt(0) + "***" + email.substring(at);
    }

    public String ensureCorrelationId() {
        String existing = MDC.get(MdcLoggingFilter.MDC_CORRELATION_ID_KEY);
        if (existing != null && !existing.isBlank()) {
            return existing;
        }
        String generated = "CORR-" + UUID.randomUUID().toString().substring(0, 12);
        MDC.put(MdcLoggingFilter.MDC_CORRELATION_ID_KEY, generated);
        return generated;
    }

    public AutoCloseable bindTransactionContext(String txnRef, String txnType, Long primaryAccountId) {
        Map<String, String> previous = MDC.getCopyOfContextMap();
        ensureCorrelationId();
        if (txnRef != null) {
            MDC.put(MdcLoggingFilter.MDC_TXN_ID_KEY, txnRef);
        }
        if (txnType != null) {
            MDC.put(MdcLoggingFilter.MDC_OP_TYPE_KEY, txnType);
        }
        if (primaryAccountId != null) {
            MDC.put(MdcLoggingFilter.MDC_ACCOUNT_ID_KEY, String.valueOf(primaryAccountId));
        }
        return () -> {
            if (previous != null) {
                MDC.setContextMap(previous);
            } else {
                MDC.clear();
            }
        };
    }

    private boolean shouldSuppressPerTxnDetail() {
        return MDC.get(MdcLoggingFilter.MDC_SIMULATION_RUN_ID_KEY) != null && !benchmarkPerTxnDetails;
    }

    public void logRequestReceived(String txnRef, String txnType, String sourceAcc, String destAcc, BigDecimal amount) {
        if (shouldSuppressPerTxnDetail()) {
            log.trace("Transaction request received txn={}", kv("transactionReference", txnRef));
            return;
        }
        log.debug("Transaction request received: {} {} {} -> {} amount={}",
                kv("transactionReference", txnRef),
                kv("transactionType", txnType),
                kv("sourceAccount", maskAccountIdentifier(sourceAcc)),
                kv("destinationAccount", maskAccountIdentifier(destAcc)),
                kv("amount", amount));
    }

    public void logValidationResult(String txnRef, String txnType, boolean valid, String detail) {
        if (!valid) {
            log.warn("Transaction request validation failed: {} {} {} {}",
                    kv("transactionReference", txnRef),
                    kv("transactionType", txnType),
                    kv("status", "VALIDATION_FAILED"),
                    kv("errorMessage", detail));
            return;
        }
        if (!shouldSuppressPerTxnDetail()) {
            log.debug("Transaction request validation passed: {} {} {}",
                    kv("transactionReference", txnRef),
                    kv("transactionType", txnType),
                    kv("validationDetail", detail));
        }
    }

    public void logAccountValidation(String txnRef, String txnType, String accountNumber, boolean valid, String errorCategory, String detail) {
        if (!valid) {
            log.warn("Account validation rejected: {} {} {} {} {} {}",
                    kv("transactionReference", txnRef),
                    kv("transactionType", txnType),
                    kv("account", maskAccountIdentifier(accountNumber)),
                    kv("status", "REJECTED"),
                    kv("errorCategory", errorCategory),
                    kv("errorMessage", detail));
            return;
        }
        if (!shouldSuppressPerTxnDetail()) {
            log.debug("Account validation passed: {} {} {}",
                    kv("transactionReference", txnRef),
                    kv("transactionType", txnType),
                    kv("account", maskAccountIdentifier(accountNumber)));
        }
    }

    public void logProcessingStarted(String txnRef, String txnType, String sourceAcc, String destAcc, BigDecimal amount) {
        if (shouldSuppressPerTxnDetail()) {
            return;
        }
        log.debug("Transaction processing started: {} {} {} -> {} {}",
                kv("transactionReference", txnRef),
                kv("transactionType", txnType),
                kv("sourceAccount", maskAccountIdentifier(sourceAcc)),
                kv("destinationAccount", maskAccountIdentifier(destAcc)),
                kv("amount", amount));
    }

    public void logDatabaseOperationOutcome(String txnRef, String txnType, String operation, boolean committed) {
        if (shouldSuppressPerTxnDetail()) {
            return;
        }
        log.trace("Database operation outcome: {} {} {} {}",
                kv("transactionReference", txnRef),
                kv("transactionType", txnType),
                kv("dbOperation", operation),
                kv("persisted", committed));
    }

    public void logLedgerUpdateOutcome(String txnRef, String txnType, String sourceAcc, String destAcc, BigDecimal amount) {
        if (shouldSuppressPerTxnDetail()) {
            return;
        }
        log.debug("Ledger balances staged for commit: {} {} {} -> {} {}",
                kv("transactionReference", txnRef),
                kv("transactionType", txnType),
                kv("sourceAccount", maskAccountIdentifier(sourceAcc)),
                kv("destinationAccount", maskAccountIdentifier(destAcc)),
                kv("amount", amount));
    }

    /**
     * Ensures transaction SUCCESS logs are emitted only after database commit completes when a
     * Spring transaction synchronization is active, and logs rollbacks accurately if aborted.
     */
    public void scheduleCommitAwareOutcomeLog(String txnRef,
                                              String txnType,
                                              String sourceAcc,
                                              String destAcc,
                                              BigDecimal amount,
                                              long durationMs) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            Map<String, String> capturedMdc = MDC.getCopyOfContextMap();
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    runWithMdc(capturedMdc, () -> logTransactionCommitted(txnRef, txnType, sourceAcc, destAcc, amount, durationMs));
                }

                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        runWithMdc(capturedMdc, () -> logTransactionRolledBack(txnRef, txnType, sourceAcc, destAcc, amount, durationMs));
                    }
                }
            });
        } else {
            logTransactionCommitted(txnRef, txnType, sourceAcc, destAcc, amount, durationMs);
        }
    }

    public void logTransactionCommitted(String txnRef, String txnType, String sourceAcc, String destAcc, BigDecimal amount, long durationMs) {
        if (shouldSuppressPerTxnDetail()) {
            log.trace("Transaction committed txn={} dur={}ms", kv("transactionReference", txnRef), kv("processingTimeMs", durationMs));
            return;
        }
        MDC.put(MdcLoggingFilter.MDC_DURATION_MS_KEY, String.valueOf(durationMs));
        log.info("Transaction completed: {} {} {} {} {} {} {}",
                kv("transactionReference", txnRef),
                kv("transactionType", txnType),
                kv("sourceAccount", maskAccountIdentifier(sourceAcc)),
                kv("destinationAccount", maskAccountIdentifier(destAcc)),
                kv("amount", amount),
                kv("status", "SUCCESS"),
                kv("processingTimeMs", durationMs));
    }

    public void logTransactionRolledBack(String txnRef, String txnType, String sourceAcc, String destAcc, BigDecimal amount, long durationMs) {
        MDC.put(MdcLoggingFilter.MDC_DURATION_MS_KEY, String.valueOf(durationMs));
        log.warn("Transaction rolled back before commit: {} {} {} {} {} {} {}",
                kv("transactionReference", txnRef),
                kv("transactionType", txnType),
                kv("sourceAccount", maskAccountIdentifier(sourceAcc)),
                kv("destinationAccount", maskAccountIdentifier(destAcc)),
                kv("amount", amount),
                kv("status", "ROLLED_BACK"),
                kv("processingTimeMs", durationMs));
    }

    public void logTransactionFailure(String txnRef,
                                      String txnType,
                                      String sourceAcc,
                                      String destAcc,
                                      BigDecimal amount,
                                      long durationMs,
                                      String errorCategory,
                                      String errorMessage,
                                      boolean unexpectedError) {
        MDC.put(MdcLoggingFilter.MDC_DURATION_MS_KEY, String.valueOf(durationMs));
        if (unexpectedError) {
            log.error("Transaction failed unexpectedly: {} {} {} {} {} {} {} {} {}",
                    kv("transactionReference", txnRef),
                    kv("transactionType", txnType),
                    kv("sourceAccount", maskAccountIdentifier(sourceAcc)),
                    kv("destinationAccount", maskAccountIdentifier(destAcc)),
                    kv("amount", amount),
                    kv("status", "FAILED"),
                    kv("processingTimeMs", durationMs),
                    kv("errorCategory", errorCategory),
                    kv("errorMessage", errorMessage));
        } else if (!shouldSuppressPerTxnDetail()) {
            log.warn("Transaction rejected: {} {} {} {} {} {} {} {} {}",
                    kv("transactionReference", txnRef),
                    kv("transactionType", txnType),
                    kv("sourceAccount", maskAccountIdentifier(sourceAcc)),
                    kv("destinationAccount", maskAccountIdentifier(destAcc)),
                    kv("amount", amount),
                    kv("status", "REJECTED"),
                    kv("processingTimeMs", durationMs),
                    kv("errorCategory", errorCategory),
                    kv("errorMessage", errorMessage));
        }
    }

    public void logSimulationSummary(String simulationRunId,
                                     int totalSubmitted,
                                     int successfulCount,
                                     int rejectedCount,
                                     int unexpectedFailureCount,
                                     long totalDurationMs,
                                     double throughputTps,
                                     double avgLatencyMs,
                                     long p95LatencyMs,
                                     long p99LatencyMs) {
        String prevSim = MDC.get(MdcLoggingFilter.MDC_SIMULATION_RUN_ID_KEY);
        MDC.put(MdcLoggingFilter.MDC_SIMULATION_RUN_ID_KEY, simulationRunId);
        try {
            summaryLog.info("Simulation summary completed: simulationRunId={} {} {} {} {} {} {} {} {} {}",
                    simulationRunId,
                    kv("totalSubmitted", totalSubmitted),
                    kv("successfulCount", successfulCount),
                    kv("rejectedCount", rejectedCount),
                    kv("unexpectedFailureCount", unexpectedFailureCount),
                    kv("totalDurationMs", totalDurationMs),
                    kv("throughputTps", Math.round(throughputTps * 100.0) / 100.0),
                    kv("avgLatencyMs", Math.round(avgLatencyMs * 100.0) / 100.0),
                    kv("p95LatencyMs", p95LatencyMs),
                    kv("p99LatencyMs", p99LatencyMs));
        } finally {
            if (prevSim != null) {
                MDC.put(MdcLoggingFilter.MDC_SIMULATION_RUN_ID_KEY, prevSim);
            } else {
                MDC.remove(MdcLoggingFilter.MDC_SIMULATION_RUN_ID_KEY);
            }
        }
    }

    private static void runWithMdc(Map<String, String> capturedMdc, Runnable task) {
        Map<String, String> previous = MDC.getCopyOfContextMap();
        if (capturedMdc != null) {
            MDC.setContextMap(capturedMdc);
        }
        try {
            task.run();
        } finally {
            if (previous != null) {
                MDC.setContextMap(previous);
            } else {
                MDC.clear();
            }
        }
    }
}
