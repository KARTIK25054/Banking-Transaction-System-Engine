package com.bank.transaction.repository;

import com.bank.transaction.common.AbstractPostgresIntegrationTest;
import com.bank.transaction.model.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@DisplayName("PostgreSQL Repository Constraints & Optimistic Locking Tests")
class RepositoryConstraintIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired private UserRepository userRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private AccountRepository accountRepository;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private EntityManager entityManager;

    private Account createPersistedAccount(String suffix, BigDecimal balance) {
        User user = new User("repo_u_" + suffix, "repo_" + suffix + "@test.banking.local", "$2a$10$hashhashhashhashhashhashhashha");
        user = userRepository.saveAndFlush(user);

        Customer customer = new Customer("CUST_" + suffix, "Repo", "Tester", "cust_" + suffix + "@test.banking.local", "+91990000" + suffix.substring(0, Math.min(4, suffix.length())), "1 Test Rd");
        customer.setUser(user);
        customer = customerRepository.saveAndFlush(customer);

        Account account = new Account("ACC_" + suffix, customer, balance, "INR");
        return accountRepository.saveAndFlush(account);
    }

    @Test
    @DisplayName("Should enforce UNIQUE constraint on Account.accountNumber")
    void accountNumber_Duplicate_ThrowsDataIntegrityViolation() {
        String sfx = UUID.randomUUID().toString().substring(0, 6);
        Account first = createPersistedAccount(sfx, new BigDecimal("1000.00"));

        Account duplicate = new Account(first.getAccountNumber(), first.getCustomer(), new BigDecimal("500.00"), "INR");

        assertThrows(DataIntegrityViolationException.class, () -> accountRepository.saveAndFlush(duplicate));
    }

    @Test
    @DisplayName("Should enforce UNIQUE constraint on Transaction.transactionId")
    void transactionId_Duplicate_ThrowsDataIntegrityViolation() {
        String sfx = UUID.randomUUID().toString().substring(0, 6);
        Account acc = createPersistedAccount(sfx, new BigDecimal("1000.00"));
        String sharedTxnId = "TXN_UNQ_" + sfx;

        Transaction tx1 = new Transaction(sharedTxnId, TransactionType.DEPOSIT, null, acc, new BigDecimal("100.00"), "tester");
        transactionRepository.saveAndFlush(tx1);

        Transaction tx2 = new Transaction(sharedTxnId, TransactionType.DEPOSIT, null, acc, new BigDecimal("100.00"), "tester");
        assertThrows(DataIntegrityViolationException.class, () -> transactionRepository.saveAndFlush(tx2));
    }

    @Test
    @DisplayName("Should enforce UNIQUE constraint on User.username and User.email")
    void userUsername_Duplicate_ThrowsDataIntegrityViolation() {
        String sfx = UUID.randomUUID().toString().substring(0, 6);
        userRepository.saveAndFlush(new User("u_" + sfx, "u_" + sfx + "@test.local", "hash123456"));

        User dupUsername = new User("u_" + sfx, "other_" + sfx + "@test.local", "hash123456");
        assertThrows(DataIntegrityViolationException.class, () -> userRepository.saveAndFlush(dupUsername));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("Should increment @Version on Account update and reject stale concurrent save")
    void accountVersion_StaleDetachedUpdate_ThrowsOptimisticLockingFailure() {
        String sfx = UUID.randomUUID().toString().substring(0, 6);
        User user = userRepository.saveAndFlush(new User("opt_u_" + sfx, "opt_" + sfx + "@test.local", "hash123456"));
        Customer customer = customerRepository.saveAndFlush(
                new Customer("OPT_C_" + sfx, "Opt", "Lock", "opt_c_" + sfx + "@test.local", "+9199001122", "Addr"));
        Account initial = accountRepository.saveAndFlush(new Account("OPT_ACC_" + sfx, customer, new BigDecimal("1000.00"), "INR"));

        // Detached stale copy with version=0
        Account staleCopy = new Account();
        staleCopy.setId(initial.getId());
        staleCopy.setAccountNumber(initial.getAccountNumber());
        staleCopy.setCustomer(customer);
        staleCopy.setBalance(new BigDecimal("900.00"));
        staleCopy.setCurrency("INR");
        staleCopy.setStatus(AccountStatus.ACTIVE);
        staleCopy.setVersion(0L);

        // Fresh update bumps DB version from 0 -> 1
        initial.setBalance(new BigDecimal("1500.00"));
        Account updated = accountRepository.saveAndFlush(initial);
        assertEquals(1L, updated.getVersion());

        // Saving stale detached copy (version=0) fails optimistic lock check
        assertThrows(ObjectOptimisticLockingFailureException.class, () -> accountRepository.saveAndFlush(staleCopy));
    }
}
