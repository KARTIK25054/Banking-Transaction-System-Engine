package com.bank.transaction.service;

import com.bank.transaction.config.MdcLoggingFilter;
import com.bank.transaction.dto.DepositRequest;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Executes high-volume concurrent banking transaction workloads (from small smoke batches
 * up to 50,000+ transactions) with full MDC correlation/simulation run tracking and
 * non-overwhelming structured summary telemetry.
 */
@Service
public class TransactionSimulationService {

    private static final Logger log = LoggerFactory.getLogger(TransactionSimulationService.class);

    private final TransactionService transactionService;
    private final TransactionLoggingService loggingService;
    private final AccountRepository accountRepository;
    private final CustomerRepository customerRepository;

    public TransactionSimulationService(TransactionService transactionService,
                                        TransactionLoggingService loggingService,
                                        AccountRepository accountRepository,
                                        CustomerRepository customerRepository) {
        this.transactionService = transactionService;
        this.loggingService = loggingService;
        this.accountRepository = accountRepository;
        this.customerRepository = customerRepository;
    }

    public record SimulationMetrics(
            String simulationRunId,
            int totalSubmitted,
            int successfulCount,
            int rejectedCount,
            int unexpectedFailureCount,
            long totalDurationMs,
            double throughputTps,
            double avgLatencyMs,
            long p95LatencyMs,
            long p99LatencyMs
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

        String runCorrelation = loggingService.ensureCorrelationId();
        MDC.put(MdcLoggingFilter.MDC_SIMULATION_RUN_ID_KEY, simulationRunId);
        log.info("Starting transaction simulation run: runId={}, totalTransactions={}, threads={}, accounts={}",
                simulationRunId, totalTransactions, threadCount, accountNumbers.size());

        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch doneGate = new CountDownLatch(totalTransactions);

        AtomicInteger successCounter = new AtomicInteger();
        AtomicInteger rejectedCounter = new AtomicInteger();
        AtomicInteger unexpectedCounter = new AtomicInteger();
        List<Long> latenciesMs = new CopyOnWriteArrayList<>();

        Map<String, String> parentMdc = MDC.getCopyOfContextMap();
        int accountPoolSize = accountNumbers.size();

        for (int i = 0; i < totalTransactions; i++) {
            final int index = i;
            pool.submit(() -> {
                Map<String, String> prev = MDC.getCopyOfContextMap();
                if (parentMdc != null) {
                    MDC.setContextMap(parentMdc);
                }
                MDC.put(MdcLoggingFilter.MDC_SIMULATION_RUN_ID_KEY, simulationRunId);
                MDC.put(MdcLoggingFilter.MDC_CORRELATION_ID_KEY, runCorrelation);

                long t0 = System.nanoTime();
                String txnRef = simulationRunId + "-TXN-" + index;
                String src = accountNumbers.get((index * 7) % accountPoolSize);
                String dst = accountNumbers.get((index * 7 + 1) % accountPoolSize);

                try {
                    startGate.await();
                    int mod = index % 3;
                    if (mod == 0) {
                        transactionService.processDeposit(
                                new DepositRequest(txnRef, src, new BigDecimal("25.00"), "SIM_RUNNER"));
                    } else if (mod == 1) {
                        transactionService.processWithdrawal(
                                new WithdrawalRequest(txnRef, src, new BigDecimal("10.00"), "SIM_RUNNER"));
                    } else {
                        transactionService.processTransfer(
                                new TransferRequest(txnRef, src, dst, new BigDecimal("5.00"), "SIM_RUNNER"));
                    }
                    successCounter.incrementAndGet();
                } catch (InsufficientBalanceException
                         | AccountFrozenException
                         | InvalidAccountException
                         | InvalidTransactionException
                         | TransactionLimitExceededException expectedReject) {
                    rejectedCounter.incrementAndGet();
                } catch (Exception unexpected) {
                    unexpectedCounter.incrementAndGet();
                    log.error("Unexpected simulation error for txnRef={}: {}", txnRef, unexpected.getMessage(), unexpected);
                } finally {
                    long elapsedMs = (System.nanoTime() - t0) / 1_000_000L;
                    latenciesMs.add(elapsedMs);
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
        boolean finished = doneGate.await(15, TimeUnit.MINUTES);
        long totalDurationMs = Math.max(1L, System.currentTimeMillis() - wallStart);
        pool.shutdownNow();
        MDC.remove(MdcLoggingFilter.MDC_SIMULATION_RUN_ID_KEY);

        if (!finished) {
            throw new IllegalStateException("Simulation timed out before completing all " + totalTransactions + " transactions");
        }

        List<Long> sorted = new ArrayList<>(latenciesMs);
        Collections.sort(sorted);

        double avgLatency = sorted.stream().mapToLong(Long::longValue).average().orElse(0.0);
        long p95 = percentile(sorted, 0.95);
        long p99 = percentile(sorted, 0.99);
        double tps = (totalTransactions * 1000.0) / totalDurationMs;

        SimulationMetrics metrics = new SimulationMetrics(
                simulationRunId,
                totalTransactions,
                successCounter.get(),
                rejectedCounter.get(),
                unexpectedCounter.get(),
                totalDurationMs,
                tps,
                avgLatency,
                p95,
                p99
        );

        loggingService.logSimulationSummary(
                metrics.simulationRunId(),
                metrics.totalSubmitted(),
                metrics.successfulCount(),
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

    private static long percentile(List<Long> sorted, double quantile) {
        if (sorted.isEmpty()) {
            return 0L;
        }
        int idx = Math.min(sorted.size() - 1, (int) Math.floor(sorted.size() * quantile));
        return sorted.get(idx);
    }
}
