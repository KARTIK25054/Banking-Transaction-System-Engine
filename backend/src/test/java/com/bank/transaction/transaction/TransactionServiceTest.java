package com.bank.transaction.transaction;

import com.bank.transaction.common.TestDataFactory;
import com.bank.transaction.dto.DepositRequest;
import com.bank.transaction.dto.TransactionResponse;
import com.bank.transaction.dto.TransferRequest;
import com.bank.transaction.dto.WithdrawalRequest;
import com.bank.transaction.exception.*;
import com.bank.transaction.fraud.FraudDetectionEngine;
import com.bank.transaction.idempotency.IdempotencyManager;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.AccountRepository;
import com.bank.transaction.repository.AccountTransactionLimitRepository;
import com.bank.transaction.repository.TransactionRepository;
import com.bank.transaction.service.OutboxService;
import com.bank.transaction.service.TransactionAuditService;
import com.bank.transaction.service.TransactionServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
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
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("TransactionService Unit Tests")
class TransactionServiceTest {

    @Mock private AccountRepository accountRepository;
    @Mock private TransactionRepository transactionRepository;
    @Mock private AccountTransactionLimitRepository limitRepository;
    @Mock private TransactionAuditService auditService;
    @Mock private IdempotencyManager idempotencyManager;
    @Mock private FraudDetectionEngine fraudDetectionEngine;
    @Mock private OutboxService outboxService;

    @InjectMocks
    private TransactionServiceImpl transactionService;

    private Account accountA;
    private Account accountB;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        Customer custA = TestDataFactory.customer(1L, "CUST_A", TestDataFactory.user(1L, "alice", RoleName.CUSTOMER));
        Customer custB = TestDataFactory.customer(2L, "CUST_B", TestDataFactory.user(2L, "bob", RoleName.CUSTOMER));
        accountA = TestDataFactory.activeAccount(10L, "ACC_A", custA, new BigDecimal("10000.00"));
        accountB = TestDataFactory.activeAccount(20L, "ACC_B", custB, new BigDecimal("2000.00"));

        lenient().when(idempotencyManager.executeIdempotent(anyString(), any())).thenAnswer(inv -> {
            @SuppressWarnings("unchecked")
            Supplier<TransactionResponse> supplier = inv.getArgument(1);
            return supplier.get();
        });
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Should deposit funds atomically, record audit, and emit high-risk alert when fraud risk is CRITICAL")
    void processDeposit_HighRisk_CreditsBalanceAndPublishesAlert() {
        DepositRequest request = new DepositRequest("TXN_DEP_1", "ACC_A", new BigDecimal("50000.00"), "teller1");
        RiskAssessment critical = new RiskAssessment("TXN_DEP_1", 10L, 90, RiskLevel.CRITICAL, "HIGH_AMOUNT", "Unusual");

        when(accountRepository.findByAccountNumberWithPessimisticLock("ACC_A")).thenReturn(Optional.of(accountA));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(fraudDetectionEngine.evaluateTransaction(any())).thenReturn(critical);

        TransactionResponse response = transactionService.processDeposit(request);

        assertEquals(new BigDecimal("60000.00"), accountA.getBalance());
        assertEquals(new BigDecimal("60000.00"), response.getDestinationNewBalance());
        verify(auditService).recordAudit(eq("TXN_DEP_1"), eq(10L), eq("DEPOSIT"), eq("SUCCESS"), anyLong());
        verify(outboxService, times(2)).publishNotificationEvent(any());
    }

    @Test
    @DisplayName("Should fail withdrawal with InsufficientBalanceException when amount exceeds balance")
    void processWithdrawal_InsufficientBalance_ThrowsAndRecordsFailure() {
        WithdrawalRequest request = new WithdrawalRequest("TXN_WD_FAIL", "ACC_A", new BigDecimal("25000.00"), "teller1");

        when(accountRepository.findByAccountNumberWithPessimisticLock("ACC_A")).thenReturn(Optional.of(accountA));
        when(limitRepository.findByAccountId(10L)).thenReturn(Optional.empty());

        assertThrows(InsufficientBalanceException.class, () -> transactionService.processWithdrawal(request));

        assertEquals(new BigDecimal("10000.00"), accountA.getBalance());
        verify(auditService).recordFailure(eq("TXN_WD_FAIL"), eq(10L), eq("INSUFFICIENT_BALANCE"), anyString(), isNull());
        verify(transactionRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should enforce per-transaction limit on withdrawal")
    void processWithdrawal_ExceedsPerTxnLimit_ThrowsTransactionLimitExceededException() {
        WithdrawalRequest request = new WithdrawalRequest("TXN_WD_LIM", "ACC_A", new BigDecimal("5000.00"), "alice");
        AccountTransactionLimit limits = TestDataFactory.limits(accountA, new BigDecimal("10000.00"), new BigDecimal("2000.00"));

        when(accountRepository.findByAccountNumberWithPessimisticLock("ACC_A")).thenReturn(Optional.of(accountA));
        when(limitRepository.findByAccountId(10L)).thenReturn(Optional.of(limits));

        assertThrows(TransactionLimitExceededException.class, () -> transactionService.processWithdrawal(request));
        verify(auditService).recordFailure(eq("TXN_WD_LIM"), eq(10L), eq("LIMIT_EXCEEDED"), anyString(), isNull());
    }

    @Test
    @DisplayName("Should reject transactions on FROZEN accounts with AccountFrozenException")
    void processWithdrawal_FrozenAccount_ThrowsAccountFrozenException() {
        accountA.setStatus(AccountStatus.FROZEN);
        WithdrawalRequest request = new WithdrawalRequest("TXN_WD_FRZ", "ACC_A", new BigDecimal("100.00"), "alice");

        when(accountRepository.findByAccountNumberWithPessimisticLock("ACC_A")).thenReturn(Optional.of(accountA));

        assertThrows(AccountFrozenException.class, () -> transactionService.processWithdrawal(request));
        verify(auditService).recordFailure(eq("TXN_WD_FRZ"), eq(10L), eq("ACCOUNT_FROZEN"), anyString(), isNull());
    }

    @Test
    @DisplayName("Should reject transfer when source and destination accounts are identical")
    void processTransfer_SameAccount_ThrowsInvalidTransactionException() {
        TransferRequest request = new TransferRequest("TXN_SAME", "ACC_A", "ACC_A", new BigDecimal("500.00"), "alice");

        assertThrows(InvalidTransactionException.class, () -> transactionService.processTransfer(request));
        verifyNoInteractions(accountRepository, transactionRepository);
    }

    @Test
    @DisplayName("Should acquire pessimistic locks in deterministic ascending account ID order during transfer")
    void processTransfer_ValidAccounts_LocksAscendingOrderAndTransfersAtomically() {
        // Transfer from account ID 20 (ACC_B) to account ID 10 (ACC_A) to verify lower ID (10) locks before higher ID (20)
        TransferRequest request = new TransferRequest("TXN_XFER_1", "ACC_B", "ACC_A", new BigDecimal("1250.00"), "bob");

        when(accountRepository.findIdByAccountNumber("ACC_B")).thenReturn(Optional.of(20L));
        when(accountRepository.findIdByAccountNumber("ACC_A")).thenReturn(Optional.of(10L));
        when(accountRepository.findByIdWithPessimisticLock(10L)).thenReturn(Optional.of(accountA));
        when(accountRepository.findByIdWithPessimisticLock(20L)).thenReturn(Optional.of(accountB));
        when(limitRepository.findByAccountId(20L)).thenReturn(Optional.empty());
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(fraudDetectionEngine.evaluateTransaction(any())).thenReturn(new RiskAssessment("TXN_XFER_1", 20L, 10, RiskLevel.LOW, "NONE", "Normal"));

        TransactionResponse response = transactionService.processTransfer(request);

        InOrder lockOrder = inOrder(accountRepository);
        lockOrder.verify(accountRepository).findByIdWithPessimisticLock(10L);
        lockOrder.verify(accountRepository).findByIdWithPessimisticLock(20L);

        assertEquals(new BigDecimal("750.00"), accountB.getBalance());
        assertEquals(new BigDecimal("11250.00"), accountA.getBalance());
        assertEquals(new BigDecimal("750.00"), response.getSourceNewBalance());
        assertEquals(new BigDecimal("11250.00"), response.getDestinationNewBalance());
    }

    @Test
    @DisplayName("Should reject customer attempting to initiate withdrawal from another customer's account")
    void processWithdrawal_OtherCustomerAuthenticated_ThrowsAccessDenied() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("bob", "pw", List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
        );
        WithdrawalRequest request = new WithdrawalRequest("TXN_IDOR", "ACC_A", new BigDecimal("100.00"), "bob");
        when(accountRepository.findByAccountNumberWithPessimisticLock("ACC_A")).thenReturn(Optional.of(accountA));

        assertThrows(AccessDeniedException.class, () -> transactionService.processWithdrawal(request));
        verify(transactionRepository, never()).save(any());
    }
}
