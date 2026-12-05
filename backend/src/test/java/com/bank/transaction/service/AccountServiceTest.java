package com.bank.transaction.service;

import com.bank.transaction.common.TestDataFactory;
import com.bank.transaction.dto.AccountCreateRequest;
import com.bank.transaction.dto.AccountResponse;
import com.bank.transaction.dto.AccountStatusHistoryResponse;
import com.bank.transaction.dto.AccountStatusUpdateRequest;
import com.bank.transaction.exception.AccountNotFoundException;
import com.bank.transaction.exception.CustomerNotFoundException;
import com.bank.transaction.exception.InvalidAccountException;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("AccountService Unit Tests")
class AccountServiceTest {

    @Mock private AccountRepository accountRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private AccountTransactionLimitRepository limitRepository;
    @Mock private AccountStatusHistoryRepository statusHistoryRepository;
    @Mock private FailedTransactionRepository failedTransactionRepository;
    @Mock private FraudAlertRepository fraudAlertRepository;
    @Mock private TransactionRepository transactionRepository;

    @InjectMocks
    private AccountServiceImpl accountService;

    private User customerUser;
    private Customer customer;
    private Account activeAccount;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        customerUser = TestDataFactory.user(10L, "alice_cust", RoleName.CUSTOMER);
        customer = TestDataFactory.customer(1L, "CUST1001", customerUser);
        activeAccount = TestDataFactory.activeAccount(100L, "ACC1001", customer, new BigDecimal("5000.00"));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Should create active account, limits, and initial status history for existing customer")
    void createAccount_ValidRequest_CreatesAccountAndAuditHistory() {
        AccountCreateRequest request = new AccountCreateRequest("CUST1001", new BigDecimal("1500.00"), "INR");
        when(customerRepository.findByCustomerNumber("CUST1001")).thenReturn(Optional.of(customer));
        when(accountRepository.existsByAccountNumber(anyString())).thenReturn(false);
        when(accountRepository.save(any(Account.class))).thenAnswer(inv -> {
            Account saved = inv.getArgument(0);
            saved.setId(200L);
            return saved;
        });

        AccountResponse response = accountService.createAccount(request);

        assertNotNull(response);
        assertEquals("CUST1001", response.getCustomerNumber());
        assertEquals(new BigDecimal("1500.00"), response.getBalance());
        assertEquals(AccountStatus.ACTIVE, response.getStatus());
        verify(limitRepository).save(any(AccountTransactionLimit.class));
        verify(statusHistoryRepository).save(any(AccountStatusHistory.class));
    }

    @Test
    @DisplayName("Should throw CustomerNotFoundException when customer number does not exist")
    void createAccount_MissingCustomer_ThrowsException() {
        AccountCreateRequest request = new AccountCreateRequest("CUST_MISSING", BigDecimal.TEN, "INR");
        when(customerRepository.findByCustomerNumber("CUST_MISSING")).thenReturn(Optional.empty());

        assertThrows(CustomerNotFoundException.class, () -> accountService.createAccount(request));
        verifyNoInteractions(accountRepository, limitRepository, statusHistoryRepository);
    }

    @Test
    @DisplayName("Should reject negative initial balance with InvalidAccountException")
    void createAccount_NegativeBalance_ThrowsInvalidAccountException() {
        AccountCreateRequest request = new AccountCreateRequest("CUST1001", new BigDecimal("-100.00"), "INR");
        when(customerRepository.findByCustomerNumber("CUST1001")).thenReturn(Optional.of(customer));

        assertThrows(InvalidAccountException.class, () -> accountService.createAccount(request));
        verify(accountRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should allow customer to view own account and block viewing another customer's account")
    void getAccountByAccountNumber_EnforcesCustomerOwnership() {
        when(accountRepository.findByAccountNumber("ACC1001")).thenReturn(Optional.of(activeAccount));
        when(limitRepository.findByAccountId(100L)).thenReturn(Optional.empty());

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("alice_cust", "n/a", List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
        );
        AccountResponse ownResponse = assertDoesNotThrow(() -> accountService.getAccountByAccountNumber("ACC1001"));
        assertEquals("ACC1001", ownResponse.getAccountNumber());

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("bob_other", "n/a", List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
        );
        assertThrows(AccessDeniedException.class, () -> accountService.getAccountByAccountNumber("ACC1001"));
    }

    @Test
    @DisplayName("Should freeze active account and record AccountStatusHistory transition")
    void freezeAccount_ActiveAccount_TransitionsToFrozen() {
        when(accountRepository.findByAccountNumber("ACC1001")).thenReturn(Optional.of(activeAccount));
        when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));
        when(limitRepository.findByAccountId(100L)).thenReturn(Optional.empty());

        AccountResponse response = accountService.freezeAccount("ACC1001", "Suspicious velocity", "risk_analyst");

        assertEquals(AccountStatus.FROZEN, response.getStatus());
        verify(statusHistoryRepository).save(argThat(h ->
                h.getPreviousStatus() == AccountStatus.ACTIVE
                        && h.getNewStatus() == AccountStatus.FROZEN
                        && "risk_analyst".equals(h.getChangedBy())));
    }

    @Test
    @DisplayName("Should reject redundant status transition when account already holds target status")
    void updateAccountStatus_SameStatus_ThrowsInvalidAccountException() {
        when(accountRepository.findByAccountNumber("ACC1001")).thenReturn(Optional.of(activeAccount));
        AccountStatusUpdateRequest request = new AccountStatusUpdateRequest(AccountStatus.ACTIVE, "No-op", "admin");

        assertThrows(InvalidAccountException.class, () -> accountService.updateAccountStatus("ACC1001", request));
        verify(accountRepository, never()).save(any());
        verifyNoInteractions(statusHistoryRepository);
    }

    @Test
    @DisplayName("Should throw AccountNotFoundException when retrieving status history for unknown account")
    void getAccountStatusHistory_MissingAccount_ThrowsNotFound() {
        when(accountRepository.findByAccountNumber("MISSING")).thenReturn(Optional.empty());

        assertThrows(AccountNotFoundException.class, () -> accountService.getAccountStatusHistory("MISSING"));
        verifyNoInteractions(statusHistoryRepository);
    }

    @Test
    @DisplayName("Should map account status history entries chronologically")
    void getAccountStatusHistory_ValidAccount_ReturnsMappedHistory() {
        AccountStatusHistory entry = new AccountStatusHistory(activeAccount, AccountStatus.ACTIVE, AccountStatus.FROZEN, "AML hold", "system_admin");
        when(accountRepository.findByAccountNumber("ACC1001")).thenReturn(Optional.of(activeAccount));
        when(statusHistoryRepository.findByAccountIdOrderByCreatedAtDesc(100L)).thenReturn(List.of(entry));

        List<AccountStatusHistoryResponse> history = accountService.getAccountStatusHistory("ACC1001");

        assertEquals(1, history.size());
        assertEquals(AccountStatus.FROZEN, history.get(0).getNewStatus());
        assertEquals("AML hold", history.get(0).getReason());
    }
}
