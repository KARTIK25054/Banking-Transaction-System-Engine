package com.bank.transaction.common;

import com.bank.transaction.model.*;

import java.math.BigDecimal;
import java.util.Set;

/**
 * Lightweight domain fixture builder for unit, WebMvc, repository, and integration tests.
 */
public final class TestDataFactory {

    private TestDataFactory() {}

    public static Role role(RoleName roleName) {
        return new Role(roleName, "Test role " + roleName.name());
    }

    public static User user(Long id, String username, RoleName... roleNames) {
        User user = new User(username, username + "@test.banking.local", "$2a$10$hashedPasswordForTestOnly");
        user.setId(id);
        for (RoleName rn : roleNames) {
            user.getRoles().add(role(rn));
        }
        return user;
    }

    public static Branch branch(Long id, String code, String name) {
        Branch branch = new Branch();
        branch.setId(id);
        branch.setBranchCode(code);
        branch.setBranchName(name);
        branch.setCity("Mumbai");
        branch.setIfscCode("BANK0" + code);
        branch.setStatus("ACTIVE");
        branch.setOperationalStatus("OPEN");
        return branch;
    }

    public static Customer customer(Long id, String customerNumber, User user) {
        Customer customer = new Customer(
                customerNumber,
                "Test",
                "Customer",
                customerNumber.toLowerCase() + "@test.banking.local",
                "+919900001122",
                "100 Financial Plaza"
        );
        customer.setId(id);
        customer.setUser(user);
        return customer;
    }

    public static Account activeAccount(Long id, String accountNumber, Customer customer, BigDecimal balance) {
        Account account = new Account(accountNumber, customer, balance, "INR");
        account.setId(id);
        account.setStatus(AccountStatus.ACTIVE);
        account.setVersion(0L);
        return account;
    }

    public static AccountTransactionLimit limits(Account account, BigDecimal dailyLimit, BigDecimal perTxnLimit) {
        return new AccountTransactionLimit(account, dailyLimit, perTxnLimit);
    }

    public static Transaction transaction(String txnId, TransactionType type, Account source, Account dest, BigDecimal amount) {
        return new Transaction(txnId, type, source, dest, amount, "tester");
    }

    public static Loan pendingLoan(Long id, String loanId, Customer customer, Account account, BigDecimal amount) {
        Loan loan = new Loan(
                loanId,
                customer,
                account,
                amount,
                new BigDecimal("8.50"),
                12,
                "Business expansion",
                new BigDecimal("100000.00"),
                new BigDecimal("10000.00"),
                760
        );
        loan.setId(id);
        return loan;
    }

    public static Notification notification(Long id, User user, String type, String title, String message) {
        Notification notification = new Notification(user, type, title, message);
        notification.setId(id);
        return notification;
    }

    public static User adminUser(Long id, String username) {
        User u = user(id, username, RoleName.SYSTEM_ADMIN);
        u.setRoles(Set.of(role(RoleName.SYSTEM_ADMIN)));
        return u;
    }
}
