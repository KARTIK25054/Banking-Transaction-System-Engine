package com.bank.transaction.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Post-simulation PostgreSQL verifier auditing transaction counts, duplicates, audit parity,
 * failed records, balance invariants, and frozen account protection using actual schema tables.
 */
@Service
public class DatabaseConsistencyVerifier {

    private final JdbcTemplate jdbcTemplate;

    public DatabaseConsistencyVerifier(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public record ConsistencyReport(
            String runPrefix,
            long committedTransactionsCount,
            long depositSuccessCount,
            long withdrawalSuccessCount,
            long transferSuccessCount,
            long transactionAuditSuccessCount,
            long failedTransactionRecordsCount,
            long outboxEventCount,
            long duplicateTransactionIds,
            long invalidStatusTransactions,
            long brokenTransfers,
            long negativeBalanceAccounts,
            BigDecimal sumDeposits,
            BigDecimal sumWithdrawals,
            BigDecimal expectedPoolBalance,
            BigDecimal actualPoolBalance,
            BigDecimal frozenAccountBalance,
            boolean balancedInvariantPassed
    ) {}

    @Transactional(readOnly = true)
    public ConsistencyReport verifySimulationRun(String runPrefix, SimulationDataManager.SimulationDataset dataset) {
        String likeTxn = runPrefix + "%";
        String likeAcc = SimulationDataManager.SIM_ACCOUNT_PREFIX + "%";

        long committedCount = queryLong("SELECT COUNT(*) FROM transactions WHERE transaction_id LIKE ? AND status = 'SUCCESS'", likeTxn);
        long depCount = queryLong("SELECT COUNT(*) FROM transactions WHERE transaction_id LIKE ? AND type = 'DEPOSIT' AND status = 'SUCCESS'", likeTxn);
        long wdCount = queryLong("SELECT COUNT(*) FROM transactions WHERE transaction_id LIKE ? AND type = 'WITHDRAWAL' AND status = 'SUCCESS'", likeTxn);
        long xferCount = queryLong("SELECT COUNT(*) FROM transactions WHERE transaction_id LIKE ? AND type = 'TRANSFER' AND status = 'SUCCESS'", likeTxn);

        long auditSuccessCount = queryLong(
                "SELECT COUNT(*) FROM transaction_audit WHERE transaction_id LIKE ? AND result = 'SUCCESS'", likeTxn);
        long failedCount = queryLong(
                "SELECT COUNT(*) FROM failed_transactions WHERE transaction_id LIKE ?", likeTxn);
        long outboxCount = queryLong(
                "SELECT COUNT(*) FROM notification_outbox WHERE payload_json LIKE ?", "%" + runPrefix + "%");

        long duplicates = queryLong(
                "SELECT COUNT(*) FROM (SELECT transaction_id FROM transactions WHERE transaction_id LIKE ? GROUP BY transaction_id HAVING COUNT(*) > 1) dup",
                likeTxn);
        long invalidStatuses = queryLong(
                "SELECT COUNT(*) FROM transactions WHERE transaction_id LIKE ? AND status NOT IN ('SUCCESS', 'FAILED', 'REJECTED')",
                likeTxn);
        long brokenTransfers = queryLong(
                "SELECT COUNT(*) FROM transactions WHERE transaction_id LIKE ? AND type = 'TRANSFER' AND (source_account_id IS NULL OR destination_account_id IS NULL OR source_account_id = destination_account_id)",
                likeTxn);
        long negativeBalances = queryLong("SELECT COUNT(*) FROM accounts WHERE balance < 0");

        BigDecimal sumDeposits = queryDecimal(
                "SELECT COALESCE(SUM(amount), 0.00) FROM transactions WHERE transaction_id LIKE ? AND type = 'DEPOSIT' AND status = 'SUCCESS'",
                likeTxn);
        BigDecimal sumWithdrawals = queryDecimal(
                "SELECT COALESCE(SUM(amount), 0.00) FROM transactions WHERE transaction_id LIKE ? AND type = 'WITHDRAWAL' AND status = 'SUCCESS'",
                likeTxn);

        BigDecimal expectedFinalBalance = dataset.totalInitialBalance()
                .add(sumDeposits)
                .subtract(sumWithdrawals);

        BigDecimal actualFinalBalance = queryDecimal(
                "SELECT COALESCE(SUM(balance), 0.00) FROM accounts WHERE account_number LIKE ?", likeAcc);

        BigDecimal frozenBalance = queryDecimal(
                "SELECT COALESCE(balance, 0.00) FROM accounts WHERE account_number = ?", dataset.frozenAccount());

        boolean balanced = duplicates == 0
                && invalidStatuses == 0
                && brokenTransfers == 0
                && negativeBalances == 0
                && committedCount == auditSuccessCount
                && expectedFinalBalance.compareTo(actualFinalBalance) == 0
                && frozenBalance.compareTo(dataset.initialFrozenBalance()) == 0;

        return new ConsistencyReport(
                runPrefix,
                committedCount,
                depCount,
                wdCount,
                xferCount,
                auditSuccessCount,
                failedCount,
                outboxCount,
                duplicates,
                invalidStatuses,
                brokenTransfers,
                negativeBalances,
                sumDeposits,
                sumWithdrawals,
                expectedFinalBalance,
                actualFinalBalance,
                frozenBalance,
                balanced
        );
    }

    private long queryLong(String sql, Object... args) {
        Long val = jdbcTemplate.queryForObject(sql, Long.class, args);
        return val != null ? val : 0L;
    }

    private BigDecimal queryDecimal(String sql, Object... args) {
        BigDecimal val = jdbcTemplate.queryForObject(sql, BigDecimal.class, args);
        return Objects.requireNonNullElse(val, BigDecimal.ZERO).setScale(2);
    }
}
