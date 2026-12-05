package com.bank.transaction.simulation;

import com.bank.transaction.service.DatabaseConsistencyVerifier;
import com.bank.transaction.service.SimulationDataManager;
import com.bank.transaction.service.TransactionSimulationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

import java.io.File;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Isolated 50,000-transaction multi-worker performance & consistency benchmark suite.
 * Tagged with "benchmark" so ordinary `mvn test` runs skip it unless explicitly requested.
 */
@Tag("benchmark")
@SpringBootTest
@ActiveProfiles("benchmark")
@DisplayName("50,000-Transaction Concurrency & Consistency Benchmark Suite")
class Simulation50kBenchmarkSuite {

    private static final PostgreSQLContainer<?> SIM_POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("banking_sim_test")
                    .withUsername("sim_bank_user")
                    .withPassword("sim_bank_pass")
                    .withCommand("postgres", "-c", "max_connections=300", "-c", "shared_buffers=256MB");

    static {
        SIM_POSTGRES.start();
    }

    @DynamicPropertySource
    static void registerSimulationDatasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", SIM_POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", SIM_POSTGRES::getUsername);
        registry.add("spring.datasource.password", SIM_POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        // Size Hikari pool above 2x max concurrency (100 workers + inner REQUIRES_NEW)
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "220");
        registry.add("spring.datasource.hikari.minimum-idle", () -> "20");
        registry.add("spring.datasource.hikari.connection-timeout", () -> "60000");
        registry.add("spring.jpa.properties.hibernate.format_sql", () -> "false");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.flyway.baseline-on-migrate", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("banking.logging.benchmark-per-txn-details", () -> "false");
        registry.add("logging.file.path", () -> "target/simulation-50k-logs");
        // Override application.yml DEBUG default so high-volume workers do not contend on synchronous ConsoleAppender I/O
        registry.add("logging.level.com.bank.transaction", () -> "WARN");
        registry.add("logging.level.com.bank.transaction.fraud", () -> "ERROR");
        registry.add("logging.level.com.bank.transaction.service.TransactionSimulationService", () -> "INFO");
        registry.add("logging.level.TRANSACTION_SUMMARY_LOGGER", () -> "INFO");
    }

    @Autowired private SimulationDataManager dataManager;
    @Autowired private TransactionSimulationService simulationService;
    @Autowired private DatabaseConsistencyVerifier consistencyVerifier;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("Execute 50,000 transactions across 1, 10, 25, 50, and 100 workers and verify SQL consistency")
    void runFull50kMultiWorkerMatrix() throws Exception {
        int volume = Integer.getInteger("simulation.volume", 50_000);
        long seed = Long.getLong("simulation.seed", 20261205L);
        String workerSpec = System.getProperty("simulation.workers", "1,10,25,50,100");
        String[] parts = workerSpec.split(",");
        int[] workerLevels = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            workerLevels[i] = Integer.parseInt(parts[i].trim());
        }

        List<Map<String, Object>> ledger = new ArrayList<>();
        ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
        File outFile = new File("target/simulation-50k-benchmark-results.json");

        for (int workers : workerLevels) {
            String runId = "SIM50K-" + workers + "W";
            dataManager.cleanupRunTransactions("SIM50K-");
            jdbcTemplate.execute("VACUUM ANALYZE transactions, transaction_audit, failed_transactions, risk_assessments, fraud_alerts, notification_outbox, accounts");
            SimulationDataManager.SimulationDataset dataset =
                    dataManager.provisionIsolatedDataset(20, 100, new BigDecimal("1000000.00"));

            TransactionSimulationService.SimulationMetrics metrics = simulationService.runSeededSimulation(
                    new TransactionSimulationService.SimulationConfig(runId, volume, workers, seed, true),
                    dataset
            );

            DatabaseConsistencyVerifier.ConsistencyReport consistency =
                    consistencyVerifier.verifySimulationRun(runId, dataset);

            assertEquals(volume, metrics.totalSubmitted(), "Submitted mismatch for " + workers + " workers");
            assertEquals(0, metrics.unexpectedFailureCount(), "Unexpected failures observed for " + workers + " workers");
            assertTrue(metrics.rejectedCount() > 0, "Expected seeded rejections (insufficient/frozen)");
            assertTrue(metrics.duplicateHitsCount() > 0, "Expected seeded duplicate idempotency hits");
            assertTrue(consistency.balancedInvariantPassed(),
                    "Database consistency failed for " + workers + " workers: " + consistency);

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("metrics", metrics);
            row.put("consistency", consistency);
            ledger.add(row);

            mapper.writeValue(outFile, ledger);
        }
    }
}
