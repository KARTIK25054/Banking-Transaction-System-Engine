package com.bank.transaction.loan;

import com.bank.transaction.common.TestDataFactory;
import com.bank.transaction.dto.*;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.*;
import com.bank.transaction.service.LoanFinancialCalculator;
import com.bank.transaction.service.LoanServiceImpl;
import com.bank.transaction.service.OutboxService;
import com.bank.transaction.service.TransactionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("LoanService Unit Tests")
class LoanServiceTest {

    @Mock private LoanRepository loanRepository;
    @Mock private LoanRepaymentScheduleRepository scheduleRepository;
    @Mock private LoanStatusHistoryRepository historyRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private AccountRepository accountRepository;
    @Mock private UserRepository userRepository;
    @Mock private TransactionService transactionService;
    @Mock private OutboxService outboxService;

    private LoanServiceImpl loanService;

    private User customerUser;
    private Customer customer;
    private Account account;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        loanService = new LoanServiceImpl(
                loanRepository, scheduleRepository, historyRepository,
                customerRepository, accountRepository, userRepository,
                transactionService, new LoanFinancialCalculator(), outboxService
        );
        customerUser = TestDataFactory.user(1L, "applicant1", RoleName.CUSTOMER);
        customer = TestDataFactory.customer(10L, "CUST_LN_1", customerUser);
        account = TestDataFactory.activeAccount(20L, "ACC_LN_1", customer, new BigDecimal("50000.00"));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Should flag high-value loan > 500000 as requiresAdminApproval and compute EMI/DTI")
    void applyForLoan_HighValue_SetsRequiresAdminApprovalTrue() {
        LoanApplicationRequest request = new LoanApplicationRequest(
                "ACC_LN_1", new BigDecimal("750000.00"), 24, "Home renovation",
                new BigDecimal("200000.00"), BigDecimal.ZERO, 770
        );
        when(userRepository.findByUsername("applicant1")).thenReturn(Optional.of(customerUser));
        when(customerRepository.findByUserId(1L)).thenReturn(Optional.of(customer));
        when(accountRepository.findByAccountNumber("ACC_LN_1")).thenReturn(Optional.of(account));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> {
            Loan l = inv.getArgument(0);
            l.setId(99L);
            return l;
        });

        LoanResponse response = loanService.applyForLoan("applicant1", request);

        assertTrue(response.isRequiresAdminApproval());
        assertEquals(LoanStatus.PENDING, response.getStatus());
        assertTrue(response.getEmiAmount().compareTo(BigDecimal.ZERO) > 0);
        verify(historyRepository).save(any(LoanStatusHistory.class));
        verify(outboxService).publishNotificationEvent(any());
    }

    @Test
    @DisplayName("Should block loan officer from approving high-value loan requiring ADMIN authority")
    void reviewLoan_HighValueByLoanOfficer_ThrowsInvalidTransactionException() {
        Loan highValueLoan = TestDataFactory.pendingLoan(1L, "LN_HV", customer, account, new BigDecimal("800000.00"));
        highValueLoan.setRequiresAdminApproval(true);
        LoanReviewRequest approveRequest = new LoanReviewRequest(LoanStatus.APPROVED, "Looks good", null, null);

        when(loanRepository.findByLoanId("LN_HV")).thenReturn(Optional.of(highValueLoan));

        assertThrows(InvalidTransactionException.class,
                () -> loanService.reviewLoan("LN_HV", "loan_officer", false, approveRequest));
        verify(loanRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should prevent conflict of interest self-approval of own loan application")
    void reviewLoan_SelfApproval_ThrowsInvalidTransactionException() {
        Loan loan = TestDataFactory.pendingLoan(1L, "LN_SELF", customer, account, new BigDecimal("50000.00"));
        LoanReviewRequest review = new LoanReviewRequest(LoanStatus.APPROVED, "Self approve", null, null);
        when(loanRepository.findByLoanId("LN_SELF")).thenReturn(Optional.of(loan));

        assertThrows(InvalidTransactionException.class,
                () -> loanService.reviewLoan("LN_SELF", "applicant1", true, review));
    }

    @Test
    @DisplayName("Should disburse APPROVED loan, trigger atomic deposit, and persist repayment schedule")
    void disburseLoan_ApprovedLoan_CreditsAccountAndGeneratesSchedule() {
        Loan loan = TestDataFactory.pendingLoan(1L, "LN_OK", customer, account, new BigDecimal("120000.00"));
        loan.setStatus(LoanStatus.APPROVED);
        loan.setEmiAmount(new BigDecimal("10466.38"));

        when(loanRepository.findByLoanId("LN_OK")).thenReturn(Optional.of(loan));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        LoanResponse response = loanService.disburseLoan("LN_OK", "loan_officer");

        assertEquals(LoanStatus.DISBURSED, response.getStatus());
        verify(transactionService).processDeposit(any(DepositRequest.class));
        verify(scheduleRepository).saveAll(argThat(iterable -> {
            int count = 0;
            for (LoanRepaymentSchedule ignored : iterable) count++;
            return count == 12;
        }));
    }

    @Test
    @DisplayName("Should mark loan as PAID once full outstanding balance is repaid")
    void repayInstallment_FullPayoff_MarksLoanPaid() {
        Loan loan = TestDataFactory.pendingLoan(1L, "LN_REPAY", customer, account, new BigDecimal("10000.00"));
        loan.setStatus(LoanStatus.DISBURSED);
        loan.setOutstandingBalance(new BigDecimal("5000.00"));

        LoanRepaymentSchedule pendingInstallment = new LoanRepaymentSchedule(
                loan, 1, java.time.LocalDate.now().plusMonths(1), new BigDecimal("5000.00"), BigDecimal.ZERO, new BigDecimal("5000.00"));

        when(loanRepository.findByLoanId("LN_REPAY")).thenReturn(Optional.of(loan));
        when(scheduleRepository.findByLoanIdAndStatusOrderByInstallmentNumberAsc(1L, "PENDING")).thenReturn(List.of(pendingInstallment));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        LoanResponse response = loanService.repayInstallment("LN_REPAY", "applicant1", new LoanRepaymentRequest(new BigDecimal("5000.00"), "ACC_LN_1"));

        assertEquals(LoanStatus.PAID, response.getStatus());
        assertEquals(0, BigDecimal.ZERO.compareTo(response.getOutstandingBalance()));
        verify(transactionService).processWithdrawal(any(WithdrawalRequest.class));
    }
}
