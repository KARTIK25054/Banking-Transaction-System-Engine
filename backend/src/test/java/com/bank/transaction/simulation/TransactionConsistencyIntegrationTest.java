package com.bank.transaction.simulation;

import com.bank.transaction.common.AbstractPostgresIntegrationTest;
import com.bank.transaction.dto.DepositRequest;
import com.bank.transaction.dto.TransactionResponse;
import com.bank.transaction.dto.TransferRequest;
import com.bank.transaction.dto.WithdrawalRequest;
import com.bank.transaction.exception.AccountFrozenException;
import com.bank.transaction.exception.InsufficientBalanceException;
import com.bank.transaction.model.Account;
import com.bank.transaction.model.AccountStatus;
import com.bank.transaction.repository.AccountRepository;
import com.bank.transaction.repository.FailedTransactionRepository;
import com.bank.transaction.repository.TransactionRepository;
import com.bank.transaction.service.DatabaseConsistencyVerifier;
import com.bank.transaction.service.SimulationDataManager;
import com.bank.transaction.service.TransactionService;
import com.bank.transaction.service.TransactionSimulationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@DisplayName("PostgreSQL Concurrency, Atomicity, Rollback & Consistency Tests")
class TransactionConsistencyIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired private SimulationDataManager dataManager;
    @Autowired private TransactionService transactionService;
    @Autowired private TransactionSimulationService simulationService;
    @Autowired private DatabaseConsistencyVerifier consistencyVerifier;
    @Autowired private AccountRepository accountRepository;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private FailedTransactionRepository failedTransactionRepository;

    private SimulationDataManager.SimulationDataset dataset;

    @BeforeEach
    void initIsolatedFixtures() {
        dataManager.cleanupRunTransactions("CONSIST-");
        dataset = dataManager.provisionIsolatedDataset(5, 10, new BigDecimal("10000.00"));
    }

    @Test
    @DisplayName("Concurrent bidirectional cross-transfers preserve total system balance with zero deadlocks")
    void concurrentBidirectionalTransfers_ZeroDeadlocksAndBalancedPool() throws Exception {
        String accA = dataset.activeAccounts().get(0);
        String accB = dataset.activeAccounts().get(1);

        int ops = 40;
        ExecutorService pool = Executors.newFixedThreadPool(16);
        CountDownLatch gate = new CountDownLatch(1);
        List<Future<Boolean>> futures = new ArrayList<>();

        for (int i = 0; i < ops; i++) {
            final int idx = i;
            futures.add(pool.submit(() -> {
                gate.await();
                String src = (idx % 2 == 0) ? accA : accB;
                String dst = (idx % 2 == 0) ? accB : accA;
                transactionService.processTransfer(
                        new TransferRequest("CONSIST-XFER-" + idx, src, dst, new BigDecimal("50.00"), "consistency_test"));
                return true;
            }));
        }

        gate.countDown();
        for (Future<Boolean> f : futures) {
            assertTrue(f.get(30, TimeUnit.SECONDS));
        }
        pool.shutdownNow();

        Account finalA = accountRepository.findByAccountNumber(accA).orElseThrow();
        Account finalB = accountRepository.findByAccountNumber(accB).orElseThrow();
        assertEquals(0, new BigDecimal("20000.00").compareTo(finalA.getBalance().add(finalB.getBalance())));
    }

    @Test
    @DisplayName("Simultaneous deposits and withdrawals on the same account prevent lost updates")
    void concurrentSameAccountUpdates_NoLostUpdates() throws Exception {
        String hotAccount = dataset.activeAccounts().get(2); // 10,000.00 initial
        int threads = 20;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch gate = new CountDownLatch(1);
        List<Future<Void>> futures = new ArrayList<>();

        // 10 deposits of 200.00 (+2000) and 10 withdrawals of 100.00 (-1000) => net +1000.00 = 11,000.00
        for (int i = 0; i < threads; i++) {
            final int idx = i;
            futures.add(pool.submit(() -> {
                gate.await();
                if (idx % 2 == 0) {
                    transactionService.processDeposit(
                            new DepositRequest("CONSIST-HOT-DEP-" + idx, hotAccount, new BigDecimal("200.00"), "hot_test"));
                } else {
                    transactionService.processWithdrawal(
                            new WithdrawalRequest("CONSIST-HOT-WD-" + idx, hotAccount, new BigDecimal("100.00"), "hot_test"));
                }
                return null;
            }));
        }

        gate.countDown();
        for (Future<Void> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdownNow();

        Account updated = accountRepository.findByAccountNumber(hotAccount).orElseThrow();
        assertEquals(0, new BigDecimal("11000.00").compareTo(updated.getBalance()));
    }

    @Test
    @DisplayName("Transaction rollback on frozen destination preserves sender balance intact and logs failure")
    void transferToFrozenDestination_RollsBackSenderAndPersistsFailure() {
        String senderAcc = dataset.activeAccounts().get(3);
        BigDecimal before = accountRepository.findByAccountNumber(senderAcc).orElseThrow().getBalance();

        assertThrows(AccountFrozenException.class, () -> transactionService.processTransfer(
                new TransferRequest("CONSIST-ROLLBACK-FRZ", senderAcc, dataset.frozenAccount(), new BigDecimal("500.00"), "rollback_test")));

        BigDecimal after = accountRepository.findByAccountNumber(senderAcc).orElseThrow().getBalance();
        assertEquals(0, before.compareTo(after));
        assertTrue(transactionRepository.findByTransactionId("CONSIST-ROLLBACK-FRZ").isEmpty());
        assertFalse(failedTransactionRepository.findByTransactionId("CONSIST-ROLLBACK-FRZ").isEmpty());
    }

    @Test
    @DisplayName("Concurrent duplicate transaction burst debits account once and rejects insufficient funds safely")
    void duplicateStormAndInsufficientFunds_MaintainStrictConsistency() throws Exception {
        String acc = dataset.activeAccounts().get(4);
        ExecutorService pool = Executors.newFixedThreadPool(12);
        CountDownLatch gate = new CountDownLatch(1);
        List<Future<TransactionResponse>> storm = new ArrayList<>();

        for (int i = 0; i < 12; i++) {
            storm.add(pool.submit(() -> {
                gate.await();
                return transactionService.processWithdrawal(
                        new WithdrawalRequest("CONSIST-IDEM-STORM", acc, new BigDecimal("300.00"), "idem_test"));
            }));
        }
        gate.countDown();
        for (Future<TransactionResponse> f : storm) {
            assertEquals("CONSIST-IDEM-STORM", f.get(20, TimeUnit.SECONDS).getTransactionId());
        }
        pool.shutdownNow();

        assertEquals(0, new BigDecimal("9700.00").compareTo(accountRepository.findByAccountNumber(acc).orElseThrow().getBalance()));

        assertThrows(InsufficientBalanceException.class, () -> transactionService.processWithdrawal(
                new WithdrawalRequest("CONSIST-INSUFF", dataset.lowBalanceAccount(), new BigDecimal("500.00"), "insuff_test")));
        assertEquals(0, new BigDecimal("50.00").compareTo(
                accountRepository.findByAccountNumber(dataset.lowBalanceAccount()).orElseThrow().getBalance()));
    }

    @Test
    @DisplayName("Seeded mixed simulation passes full SQL DatabaseConsistencyVerifier invariants")
    void seededMiniSimulation_PassesDatabaseConsistencyVerifier() throws Exception {
        String runId = "CONSIST-MINI";
        TransactionSimulationService.SimulationMetrics metrics = simulationService.runSeededSimulation(
                new TransactionSimulationService.SimulationConfig(runId, 200, 10, 12345L, true),
                dataset
        );

        assertEquals(200, metrics.totalSubmitted());
        assertEquals(0, metrics.unexpectedFailureCount());
        assertTrue(metrics.rejectedCount() > 0);
        assertTrue(metrics.duplicateHitsCount() > 0);

        DatabaseConsistencyVerifier.ConsistencyReport report = consistencyVerifier.verifySimulationRun(runId, dataset);
        assertTrue(report.balancedInvariantPassed(), "Consistency verifier failed: " + report);
        assertEquals(0L, report.duplicateTransactionIds());
        assertEquals(0L, report.negativeBalanceAccounts());
        assertEquals(0L, report.brokenTransfers());
        assertEquals(report.committedTransactionsCount(), report.transactionAuditSuccessCount());
    }
}
