package com.bank.transaction.service;

import com.bank.transaction.model.*;
import com.bank.transaction.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.util.ArrayList;
import java.util.List;

/**
 * Generates and cleans up strictly isolated simulation customers, accounts, limits,
 * and frozen/low-balance probes while guarding against accidental execution against production databases.
 */
@Service
public class SimulationDataManager {

    private static final Logger log = LoggerFactory.getLogger(SimulationDataManager.class);

    public static final String SIM_CUSTOMER_PREFIX = "SIM_CUST_";
    public static final String SIM_ACCOUNT_PREFIX = "ACC_SIM_";
    public static final String LOW_BALANCE_ACCOUNT = "ACC_SIM_LOW";
    public static final String FROZEN_ACCOUNT = "ACC_SIM_FRZ";

    private final DataSource dataSource;
    private final JdbcTemplate jdbcTemplate;
    private final CustomerRepository customerRepository;
    private final AccountRepository accountRepository;
    private final AccountTransactionLimitRepository limitRepository;
    private final boolean allowNonIsolatedDb;

    public SimulationDataManager(
            DataSource dataSource,
            JdbcTemplate jdbcTemplate,
            CustomerRepository customerRepository,
            AccountRepository accountRepository,
            AccountTransactionLimitRepository limitRepository,
            @Value("${banking.simulation.allow-non-isolated:false}") boolean allowNonIsolatedDb) {
        this.dataSource = dataSource;
        this.jdbcTemplate = jdbcTemplate;
        this.customerRepository = customerRepository;
        this.accountRepository = accountRepository;
        this.limitRepository = limitRepository;
        this.allowNonIsolatedDb = allowNonIsolatedDb;
    }

    public record SimulationDataset(
            List<String> activeAccounts,
            String lowBalanceAccount,
            String frozenAccount,
            BigDecimal initialPoolBalance,
            BigDecimal initialLowBalance,
            BigDecimal initialFrozenBalance,
            String databaseUrl
    ) {
        public BigDecimal totalInitialBalance() {
            return initialPoolBalance.add(initialLowBalance).add(initialFrozenBalance);
        }
    }

    /**
     * Prevents accidental simulation runs against a non-isolated production database URL.
     */
    public String assertIsolatedEnvironment() {
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            String url = meta.getURL() != null ? meta.getURL() : "";
            boolean isIsolated = url.contains("banking_sim_test")
                    || url.contains("banking_test_db")
                    || url.contains("banking_rbac_test");
            if (!isIsolated && !allowNonIsolatedDb) {
                throw new IllegalStateException(
                        "Safety abort: Simulation refused non-isolated datasource URL (" + url
                                + "). Run with an isolated Testcontainers DB or dedicated simulation schema.");
            }
            return url;
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to verify simulation datasource isolation", ex);
        }
    }

    @Transactional
    public SimulationDataset provisionIsolatedDataset(int customerCount, int activeAccountCount, BigDecimal balancePerAccount) {
        String dbUrl = assertIsolatedEnvironment();

        List<Customer> simCustomers = new ArrayList<>(customerCount);
        for (int i = 1; i <= customerCount; i++) {
            final int idx = i;
            String custNum = String.format("%s%03d", SIM_CUSTOMER_PREFIX, idx);
            Customer c = customerRepository.findByCustomerNumber(custNum)
                    .orElseGet(() -> customerRepository.saveAndFlush(new Customer(
                            custNum,
                            "SimFirst" + idx,
                            "SimLast" + idx,
                            custNum.toLowerCase() + "@sim.banking.local",
                            String.format("+919900%06d", idx),
                            "Simulation Isolation Zone"
                    )));
            simCustomers.add(c);
        }

        List<String> activeAccounts = new ArrayList<>(activeAccountCount);
        BigDecimal totalActiveInitial = BigDecimal.ZERO;

        for (int i = 1; i <= activeAccountCount; i++) {
            String accNum = String.format("%s%03d", SIM_ACCOUNT_PREFIX, i);
            Customer owner = simCustomers.get((i - 1) % simCustomers.size());
            Account acc = accountRepository.findByAccountNumber(accNum)
                    .orElseGet(() -> new Account(accNum, owner, balancePerAccount, "INR"));
            acc.setCustomer(owner);
            acc.setBalance(balancePerAccount);
            acc.setStatus(AccountStatus.ACTIVE);
            acc = accountRepository.saveAndFlush(acc);
            ensureHighLimits(acc);
            activeAccounts.add(accNum);
            totalActiveInitial = totalActiveInitial.add(balancePerAccount);
        }

        Customer edgeOwner = simCustomers.get(0);
        BigDecimal lowInitial = new BigDecimal("50.00");
        Account lowAcc = accountRepository.findByAccountNumber(LOW_BALANCE_ACCOUNT)
                .orElseGet(() -> new Account(LOW_BALANCE_ACCOUNT, edgeOwner, lowInitial, "INR"));
        lowAcc.setBalance(lowInitial);
        lowAcc.setStatus(AccountStatus.ACTIVE);
        lowAcc = accountRepository.saveAndFlush(lowAcc);
        ensureHighLimits(lowAcc);

        BigDecimal frozenInitial = new BigDecimal("10000.00");
        Account frozenAcc = accountRepository.findByAccountNumber(FROZEN_ACCOUNT)
                .orElseGet(() -> new Account(FROZEN_ACCOUNT, edgeOwner, frozenInitial, "INR"));
        frozenAcc.setBalance(frozenInitial);
        frozenAcc.setStatus(AccountStatus.FROZEN);
        frozenAcc = accountRepository.saveAndFlush(frozenAcc);
        ensureHighLimits(frozenAcc);

        log.info("Provisioned isolated simulation dataset: customers={}, activeAccounts={}, lowBalanceAcc={}, frozenAcc={}",
                simCustomers.size(), activeAccounts.size(),
                TransactionLoggingService.maskAccountIdentifier(LOW_BALANCE_ACCOUNT),
                TransactionLoggingService.maskAccountIdentifier(FROZEN_ACCOUNT));

        return new SimulationDataset(
                activeAccounts,
                LOW_BALANCE_ACCOUNT,
                FROZEN_ACCOUNT,
                totalActiveInitial,
                lowInitial,
                frozenInitial,
                dbUrl
        );
    }

    private void ensureHighLimits(Account acc) {
        AccountTransactionLimit limit = limitRepository.findByAccountId(acc.getId())
                .orElseGet(() -> new AccountTransactionLimit(acc, new BigDecimal("50000000.00"), new BigDecimal("5000000.00")));
        limit.setDailyLimit(new BigDecimal("50000000.00"));
        limit.setPerTransactionLimit(new BigDecimal("5000000.00"));
        limitRepository.save(limit);
    }

    /**
     * Deletes strictly simulation-owned records matching the run prefix without affecting real/seeded banking records.
     */
    @Transactional
    public void cleanupRunTransactions(String txnPrefix) {
        assertIsolatedEnvironment();
        String likePattern = txnPrefix + "%";
        jdbcTemplate.update("DELETE FROM fraud_alerts WHERE transaction_id LIKE ?", likePattern);
        jdbcTemplate.update("DELETE FROM risk_assessments WHERE transaction_id LIKE ?", likePattern);
        jdbcTemplate.update("DELETE FROM transaction_audit WHERE transaction_id LIKE ?", likePattern);
        jdbcTemplate.update("DELETE FROM failed_transactions WHERE transaction_id LIKE ?", likePattern);
        jdbcTemplate.update("DELETE FROM transactions WHERE transaction_id LIKE ?", likePattern);
        jdbcTemplate.update("DELETE FROM notification_outbox WHERE payload_json LIKE ?", "%" + txnPrefix + "%");
    }
}
