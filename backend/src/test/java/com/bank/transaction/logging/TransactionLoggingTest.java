package com.bank.transaction.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bank.transaction.config.MdcLoggingFilter;
import com.bank.transaction.exception.GlobalExceptionHandler;
import com.bank.transaction.service.TransactionLoggingService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.logstash.logback.encoder.LogstashEncoder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("SLF4J + Logback Structured Transaction Logging Tests")
class TransactionLoggingTest {

    private Logger serviceLogger;
    private Logger summaryLogger;
    private Logger exceptionLogger;
    private ListAppender<ILoggingEvent> listAppender;
    private TransactionLoggingService loggingService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        MDC.clear();
        loggingService = new TransactionLoggingService(false);

        listAppender = new ListAppender<>();
        listAppender.start();

        serviceLogger = (Logger) LoggerFactory.getLogger(TransactionLoggingService.class);
        serviceLogger.addAppender(listAppender);

        summaryLogger = (Logger) LoggerFactory.getLogger("TRANSACTION_SUMMARY_LOGGER");
        summaryLogger.addAppender(listAppender);

        exceptionLogger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
        exceptionLogger.addAppender(listAppender);
    }

    @AfterEach
    void tearDown() {
        serviceLogger.detachAppender(listAppender);
        summaryLogger.detachAppender(listAppender);
        exceptionLogger.detachAppender(listAppender);
        listAppender.stop();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        MDC.clear();
    }

    @Test
    @DisplayName("Should initialize SLF4J bound directly to Logback LoggerContext")
    void slf4jInitialization_BoundToLogback() {
        assertInstanceOf(LoggerContext.class, LoggerFactory.getILoggerFactory());
    }

    @Test
    @DisplayName("Should mask account identifiers and emails without exposing full sensitive values")
    void maskSensitiveValues_NeverExposesRawIdentifiers() {
        assertEquals("****4321", TransactionLoggingService.maskAccountIdentifier("ACC987654321"));
        assertEquals("****", TransactionLoggingService.maskAccountIdentifier("1234"));
        assertEquals("NA", TransactionLoggingService.maskAccountIdentifier(null));
        assertEquals("j***@bank.com", TransactionLoggingService.maskEmail("john.doe@bank.com"));
    }

    @Test
    @DisplayName("Should defer SUCCESS log until afterCommit and NOT emit before DB commit")
    void scheduleCommitAwareOutcomeLog_EmitsOnlyAfterCommit() {
        TransactionSynchronizationManager.initSynchronization();
        MDC.put(MdcLoggingFilter.MDC_CORRELATION_ID_KEY, "CORR-COMMIT-01");

        loggingService.scheduleCommitAwareOutcomeLog(
                "TXN-10001", "FUND_TRANSFER", "ACC000111222", "ACC999888777", new BigDecimal("5000.00"), 125L);

        // Before commit: ZERO INFO logs emitted
        assertTrue(listAppender.list.stream().noneMatch(e -> e.getLevel() == Level.INFO));

        // Simulate Spring transaction commit
        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            sync.afterCommit();
        }

        List<ILoggingEvent> infoEvents = listAppender.list.stream()
                .filter(e -> e.getLevel() == Level.INFO)
                .toList();
        assertEquals(1, infoEvents.size());
        String formatted = infoEvents.get(0).getFormattedMessage();
        assertTrue(formatted.contains("TXN-10001"));
        assertTrue(formatted.contains("****1222"));
        assertTrue(formatted.contains("****8777"));
        assertFalse(formatted.contains("ACC000111222"));
        assertFalse(formatted.contains("ACC999888777"));
    }

    @Test
    @DisplayName("Should emit ROLLED_BACK warning instead of SUCCESS when transaction rolls back")
    void scheduleCommitAwareOutcomeLog_RollbackEmitsWarningOnly() {
        TransactionSynchronizationManager.initSynchronization();

        loggingService.scheduleCommitAwareOutcomeLog(
                "TXN-ROLL-01", "WITHDRAWAL", "ACC555666777", null, new BigDecimal("900.00"), 42L);

        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        }

        assertEquals(0, listAppender.list.stream().filter(e -> e.getLevel() == Level.INFO).count());
        List<ILoggingEvent> warnEvents = listAppender.list.stream()
                .filter(e -> e.getLevel() == Level.WARN)
                .toList();
        assertEquals(1, warnEvents.size());
        assertTrue(warnEvents.get(0).getFormattedMessage().contains("ROLLED_BACK"));
        assertTrue(warnEvents.get(0).getFormattedMessage().contains("****6777"));
        assertFalse(warnEvents.get(0).getFormattedMessage().contains("ACC555666777"));
    }

    @Test
    @DisplayName("Should serialize structured transaction event via LogstashEncoder with machine-readable JSON fields")
    void logstashJsonEncoder_SerializesStructuredFieldsWithoutRawAccountNumbers() throws Exception {
        LoggerContext ctx = (LoggerContext) LoggerFactory.getILoggerFactory();
        LogstashEncoder encoder = new LogstashEncoder();
        encoder.setContext(ctx);
        encoder.setCustomFields("{\"application\":\"banking-transaction-system\"}");
        encoder.start();

        try {
            MDC.put(MdcLoggingFilter.MDC_CORRELATION_ID_KEY, "CORR-JSON-99");
            MDC.put(MdcLoggingFilter.MDC_SIMULATION_RUN_ID_KEY, "SIM-001");

            // Allow per-txn event during SIM-001 via verbose instance
            TransactionLoggingService verboseService = new TransactionLoggingService(true);
            verboseService.logTransactionCommitted(
                    "TXN-JSON-1", "FUND_TRANSFER", "ACC1111222233", "ACC4444555566", new BigDecimal("2500.00"), 88L);

            assertFalse(listAppender.list.isEmpty());
            ILoggingEvent event = listAppender.list.get(0);
            byte[] encoded = encoder.encode(event);
            JsonNode json = objectMapper.readTree(new String(encoded, StandardCharsets.UTF_8));

            assertEquals("banking-transaction-system", json.path("application").asText());
            assertEquals("CORR-JSON-99", json.path("correlationId").asText());
            assertEquals("SIM-001", json.path("simulationRunId").asText());
            assertEquals("TXN-JSON-1", json.path("transactionReference").asText());
            assertEquals("FUND_TRANSFER", json.path("transactionType").asText());
            assertEquals("****2233", json.path("sourceAccount").asText());
            assertEquals("****5566", json.path("destinationAccount").asText());
            assertEquals("SUCCESS", json.path("status").asText());
            assertEquals(88L, json.path("processingTimeMs").asLong());
        } finally {
            encoder.stop();
        }
    }

    @Test
    @DisplayName("Should emit simulation summary log with throughput, P95, P99, and counts")
    void logSimulationSummary_LogsRunMetrics() {
        loggingService.logSimulationSummary("SIM-50K-RUN", 50000, 49850, 150, 0, 12500L, 4000.0, 4.5, 11L, 19L);

        assertEquals(1, listAppender.list.size());
        String msg = listAppender.list.get(0).getFormattedMessage();
        assertTrue(msg.contains("SIM-50K-RUN"));
        assertTrue(msg.contains("50000"));
        assertTrue(msg.contains("49850"));
        assertTrue(msg.contains("p95LatencyMs=11"));
        assertTrue(msg.contains("p99LatencyMs=19"));
    }

    @Test
    @DisplayName("Should log rejected transactions at WARN and unexpected exceptions via GlobalExceptionHandler at ERROR")
    void logTransactionFailureAndException_EmitsAppropriateLevels() {
        loggingService.logTransactionFailure(
                "TXN-FAIL-1", "WITHDRAWAL", "ACC001122334", null, new BigDecimal("999.00"),
                15L, "INSUFFICIENT_BALANCE", "Low funds", false);

        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        handler.handleGeneralException(new RuntimeException("Simulated DB timeout"));

        assertTrue(listAppender.list.stream().anyMatch(e -> e.getLevel() == Level.WARN
                && e.getFormattedMessage().contains("INSUFFICIENT_BALANCE")
                && !e.getFormattedMessage().contains("ACC001122334")));
        assertTrue(listAppender.list.stream().anyMatch(e -> e.getLevel() == Level.ERROR
                && e.getFormattedMessage().contains("INTERNAL_SERVER_ERROR")));
    }
}
