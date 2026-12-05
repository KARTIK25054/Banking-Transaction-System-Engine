package com.bank.transaction.service;

import com.bank.transaction.config.MdcLoggingFilter;
import com.bank.transaction.dto.DepositRequest;
import com.bank.transaction.dto.TransactionResponse;
import com.bank.transaction.dto.TransferRequest;
import com.bank.transaction.dto.WithdrawalRequest;
import com.bank.transaction.exception.AccountFrozenException;
import com.bank.transaction.exception.InsufficientBalanceException;
import com.bank.transaction.exception.InvalidAccountException;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.exception.TransactionLimitExceededException;
import com.bank.transaction.model.Account;
import com.bank.transaction.model.Customer;
import com.bank.transaction.repository.AccountRepository;
import com.bank.transaction.repository.CustomerRepository;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Executes high-volume concurrent banking transaction workloads (1, 10, 25, 50, 100 workers
 * at 50,000+ scale) through TransactionService with seeded PRNG workloads, percentile latency
 * histograms, HikariCP pool telemetry, PostgreSQL deadlock diffs, and structured summary logging.
 */
@Service
public class TransactionSimulationService {

    private static final Logger log = LoggerFactory.getLogger(TransactionSimulationService.class);

    private final TransactionService transactionService;
    private final TransactionLoggingService loggingService;
    private final AccountRepository accountRepository;
    private final CustomerRepository customerRepository;
    private DataSource dataSource;
    private JdbcTemplate jdbcTemplate;

    public TransactionSimulationService(TransactionService transactionService,
                                        TransactionLoggingService loggingService,
                                        AccountRepository accountRepository,
                                        CustomerRepository customerRepository) {
        this.transactionService = transactionService;
        this.loggingService = loggingService;
        this.accountRepository = accountRepository;
        this.customerRepository = customerRepository;
    }

    @Autowired(required = false)
    public void setTelemetryDependencies(DataSource dataSource, JdbcTemplate jdbcTemplate) {
        this.dataSource = dataSource;
        this.jdbcTemplate = jdbcTemplate;
    }

    public record SimulationConfig(
            String simulationRunId,
            int totalTransactions,
            int threadCount,
            long randomSeed,
            boolean injectEdgeCases
    ) {}

    public record SimulationMetrics(
            String simulationRunId,
            int threadCount,
            long randomSeed,
            int totalSubmitted,
            int successfulCount,
            int rejectedCount,
            int duplicateHitsCount,
            int insufficientRejectedCount,
            int frozenRejectedCount,
            int unexpectedFailureCount,
            long totalDurationMs,
            double throughputTps,
            double avgLatencyMs,
            long minLatencyMs,
            long p50LatencyMs,
            long p95LatencyMs,
            long p99LatencyMs,
            long maxLatencyMs,
            int configuredMaxPoolSize,
            int peakActiveConnections,
            int peakWaitingThreads,
            long pgDeadlocksObserved
    ) {}

    public List<String> prepareSimulationAccounts(int accountCount, BigDecimal initialBalance) {
        Customer seedCustomer = customerRepository.findAll().stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("At least one seeded customer is required for simulation"));

        List<String> accounts = new ArrayList<>(accountCount);
        for (int i = 1; i <= accountCount; i++) {
            String accNum = String.format("ACC_SIM_%03d", i);
            accounts.add(accNum);
            Account acc = accountRepository.findByAccountNumber(accNum)
                    .orElseGet(() -> new Account(accNum, seedCustomer, initialBalance, "INR"));
            acc.setBalance(initialBalance);
            accountRepository.saveAndFlush(acc);
        }
        return accounts;
    }

    public SimulationMetrics runSimulation(String simulationRunId,
                                           int totalTransactions,
                                           int threadCount,
                                           List<String> accountNumbers) throws InterruptedException {
        if (accountNumbers == null || accountNumbers.size() < 2) {
            throw new IllegalArgumentException("At least 2 simulation accounts are required");
        }
        SimulationDataManager.SimulationDataset dataset = new SimulationDataManager.SimulationDataset(
                accountNumbers, null, null, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "legacy");
        return runSeededSimulation(new SimulationConfig(simulationRunId, totalTransactions, threadCount, 42L, false), dataset);
    }

    public SimulationMetrics runSeededSimulation(SimulationConfig config,
                                                 SimulationDataManager.SimulationDataset dataset) throws InterruptedException {
        List<String> accounts = dataset.activeAccounts();
        if (accounts == null || accounts.size() < 2) {
            throw new IllegalArgumentException("At least 2 active simulation accounts are required");
        }

        String runId = config.simulationRunId();
        int totalTransactions = config.totalTransactions();
        int threadCount = config.threadCount();
        Random rng = new Random(config.randomSeed());

        // Pre-generate repeatable workload descriptors deterministically using the seed
        record WorkItem(int index, String txnRef, int kind, String src, String dst, BigDecimal amount, boolean isDuplicateProbe) {}
        List<WorkItem> items = new ArrayList<>(totalTransactions);
        int poolSize = accounts.size();
        for (int i = 0; i < totalTransactions; i++) {
            boolean duplicateProbe = config.injectEdgeCases() && i > 20 && (i % 100 == 17);
            boolean insufficientProbe = config.injectEdgeCases() && dataset.lowBalanceAccount() != null && !duplicateProbe && (i % 100 == 37);
            boolean frozenProbe = config.injectEdgeCases() && dataset.frozenAccount() != null && !duplicateProbe && !insufficientProbe && (i % 100 == 57);

            String txnRef = duplicateProbe
                    ? runId + "-TXN-" + (i - 15) // Re-submit an earlier transaction ID to exercise IdempotencyManager
                    : runId + "-TXN-" + i;

            int kind;
            String src;
            String dst;
            BigDecimal amount;

            if (insufficientProbe) {
                kind = 1; // withdrawal
                src = dataset.lowBalanceAccount();
                dst = null;
                amount = new BigDecimal("5000.00");
            } else if (frozenProbe) {
                kind = 1; // withdrawal
                src = dataset.frozenAccount();
                dst = null;
                amount = new BigDecimal("100.00");
            } else {
                int roll = rng.nextInt(100);
                kind = roll < 30 ? 0 : (roll < 60 ? 1 : 2); // 30% deposit, 30% withdrawal, 40% transfer
                int srcIdx = rng.nextInt(poolSize);
                int dstIdx = (srcIdx + 1 + rng.nextInt(poolSize - 1)) % poolSize;
                src = accounts.get(srcIdx);
                dst = kind == 2 ? accounts.get(dstIdx) : null;
                amount = BigDecimal.valueOf(10 + rng.nextInt(2490)).setScale(2, RoundingMode.HALF_UP);
            }

            items.add(new WorkItem(i, txnRef, kind, src, dst, amount, duplicateProbe));
        }

        String runCorrelation = loggingService.ensureCorrelationId();
        MDC.put(MdcLoggingFilter.MDC_SIMULATION_RUN_ID_KEY, runId);
        log.info("Starting seeded simulation: runId={}, totalTransactions={}, workers={}, seed={}, injectEdgeCases={}",
                runId, totalTransactions, threadCount, config.randomSeed(), config.injectEdgeCases());

        long deadlocksBefore = readPgDeadlockCount();
        AtomicInteger peakActiveConn = new AtomicInteger(0);
        AtomicInteger peakWaiting = new AtomicInteger(0);
        int maxPoolSize = readConfiguredMaxPoolSize();

        ScheduledExecutorService poolSampler = Executors.newSingleThreadScheduledExecutor();
        poolSampler.scheduleAtFixedRate(() -> sampleHikariPool(peakActiveConn, peakWaiting), 0, 50, TimeUnit.MILLISECONDS);

        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch doneGate = new CountDownLatch(totalTransactions);

        long[] latenciesMs = new long[totalTransactions];
        AtomicInteger successCounter = new AtomicInteger();
        AtomicInteger rejectedCounter = new AtomicInteger();
        AtomicInteger duplicateHitCounter = new AtomicInteger();
        AtomicInteger insufficientCounter = new AtomicInteger();
        AtomicInteger frozenCounter = new AtomicInteger();
        AtomicInteger unexpectedCounter = new AtomicInteger();

        Map<String, String> parentMdc = MDC.getCopyOfContextMap();

        for (WorkItem item : items) {
            pool.submit(() -> {
                Map<String, String> prev = MDC.getCopyOfContextMap();
                if (parentMdc != null) {
                    MDC.setContextMap(parentMdc);
                }
                MDC.put(MdcLoggingFilter.MDC_SIMULATION_RUN_ID_KEY, runId);
                MDC.put(MdcLoggingFilter.MDC_CORRELATION_ID_KEY, runCorrelation);

                long t0 = System.nanoTime();
                try {
                    startGate.await();
                    TransactionResponse resp;
                    if (item.kind() == 0) {
                        resp = transactionService.processDeposit(
                                new DepositRequest(item.txnRef(), item.src(), item.amount(), "SIM_RUNNER"));
                    } else if (item.kind() == 1) {
                        resp = transactionService.processWithdrawal(
                                new WithdrawalRequest(item.txnRef(), item.src(), item.amount(), "SIM_RUNNER"));
                    } else {
                        resp = transactionService.processTransfer(
                                new TransferRequest(item.txnRef(), item.src(), item.dst(), item.amount(), "SIM_RUNNER"));
                    }
                    if (item.isDuplicateProbe() && resp != null) {
                        duplicateHitCounter.incrementAndGet();
                    } else {
                        successCounter.incrementAndGet();
                    }
                } catch (AccountFrozenException ex) {
                    rejectedCounter.incrementAndGet();
                    frozenCounter.incrementAndGet();
                } catch (InsufficientBalanceException ex) {
                    rejectedCounter.incrementAndGet();
                    insufficientCounter.incrementAndGet();
                } catch (InvalidAccountException
                         | InvalidTransactionException
                         | TransactionLimitExceededException expectedReject) {
                    rejectedCounter.incrementAndGet();
                } catch (Exception unexpected) {
                    unexpectedCounter.incrementAndGet();
                    log.error("Unexpected simulation error for txnRef={}: {}", item.txnRef(), unexpected.getMessage(), unexpected);
                } finally {
                    latenciesMs[item.index()] = (System.nanoTime() - t0) / 1_000_000L;
                    if (prev != null) {
                        MDC.setContextMap(prev);
                    } else {
                        MDC.clear();
                    }
                    doneGate.countDown();
                }
            });
        }

        long wallStart = System.currentTimeMillis();
        startGate.countDown();
        boolean finished = doneGate.await(90, TimeUnit.MINUTES);
        long totalDurationMs = Math.max(1L, System.currentTimeMillis() - wallStart);

        poolSampler.shutdownNow();
        pool.shutdownNow();
        MDC.remove(MdcLoggingFilter.MDC_SIMULATION_RUN_ID_KEY);

        if (!finished) {
            throw new IllegalStateException("Simulation timed out before completing all " + totalTransactions + " transactions");
        }

        long deadlocksAfter = readPgDeadlockCount();
        long deadlocksDelta = (deadlocksBefore >= 0 && deadlocksAfter >= 0) ? Math.max(0L, deadlocksAfter - deadlocksBefore) : -1L;

        Arrays.sort(latenciesMs);
        long sumLatency = 0L;
        for (long l : latenciesMs) {
            sumLatency += l;
        }
        double avgLatency = totalTransactions > 0 ? (double) sumLatency / totalTransactions : 0.0;
        long min = totalTransactions > 0 ? latenciesMs[0] : 0L;
        long p50 = percentile(latenciesMs, 0.50);
        long p95 = percentile(latenciesMs, 0.95);
        long p99 = percentile(latenciesMs, 0.99);
        long max = totalTransactions > 0 ? latenciesMs[totalTransactions - 1] : 0L;
        double tps = (totalTransactions * 1000.0) / totalDurationMs;

        SimulationMetrics metrics = new SimulationMetrics(
                runId,
                threadCount,
                config.randomSeed(),
                totalTransactions,
                successCounter.get(),
                rejectedCounter.get(),
                duplicateHitCounter.get(),
                insufficientCounter.get(),
                frozenCounter.get(),
                unexpectedCounter.get(),
                totalDurationMs,
                tps,
                avgLatency,
                min,
                p50,
                p95,
                p99,
                max,
                maxPoolSize,
                peakActiveConn.get(),
                peakWaiting.get(),
                deadlocksDelta
        );

        loggingService.logSimulationSummary(
                metrics.simulationRunId(),
                metrics.totalSubmitted(),
                metrics.successfulCount() + metrics.duplicateHitsCount(),
                metrics.rejectedCount(),
                metrics.unexpectedFailureCount(),
                metrics.totalDurationMs(),
                metrics.throughputTps(),
                metrics.avgLatencyMs(),
                metrics.p95LatencyMs(),
                metrics.p99LatencyMs()
        );
        return metrics;
    }

    private int readConfiguredMaxPoolSize() {
        if (dataSource instanceof HikariDataSource hikari) {
            return hikari.getMaximumPoolSize();
        }
        return -1;
    }

    private void sampleHikariPool(AtomicInteger peakActive, AtomicInteger peakWaiting) {
        if (dataSource instanceof HikariDataSource hikari) {
            HikariPoolMXBean mx = hikari.getHikariPoolMXBean();
            if (mx != null) {
                peakActive.accumulateAndGet(mx.getActiveConnections(), Math::max);
                peakWaiting.accumulateAndGet(mx.getThreadsAwaitingConnection(), Math::max);
            }
        }
    }

    private long readPgDeadlockCount() {
        if (jdbcTemplate == null) {
            return -1L;
        }
        try {
            Long val = jdbcTemplate.queryForObject(
                    "SELECT deadlocks FROM pg_stat_database WHERE datname = current_database()", Long.class);
            return val != null ? val : -1L;
        } catch (Exception ex) {
            return -1L;
        }
    }

    private static long percentile(long[] sorted, double quantile) {
        if (sorted.length == 0) {
            return 0L;
        }
        int idx = Math.min(sorted.length - 1, (int) Math.floor(sorted.length * quantile));
        return sorted[idx];
    }
}
