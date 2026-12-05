package com.bank.transaction.loan;

import com.bank.transaction.common.TestDataFactory;
import com.bank.transaction.dto.LoanEligibilityAssessmentResponse;
import com.bank.transaction.model.*;
import com.bank.transaction.service.LoanFinancialCalculator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("LoanFinancialCalculator Unit Tests")
class LoanFinancialCalculatorTest {

    private LoanFinancialCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new LoanFinancialCalculator();
    }

    @ParameterizedTest(name = "Principal={0}, Rate={1}%, Term={2}m => ExpectedEMI={3}")
    @CsvSource({
            "100000.00, 12.00, 12, 8884.88",
            "120000.00, 0.00, 12, 10000.00",
            "0.00, 8.50, 12, 0.00"
    })
    @DisplayName("Should calculate exact reducing-balance EMI across standard and zero-interest inputs")
    void calculateMonthlyEmi_StandardAndBoundaryCases(String principal, String rate, int term, String expectedEmi) {
        BigDecimal actual = calculator.calculateMonthlyEmi(new BigDecimal(principal), new BigDecimal(rate), term);
        assertEquals(new BigDecimal(expectedEmi), actual);
    }

    @Test
    @DisplayName("Should return 100.00 DTI when monthly income is zero or null")
    void calculateDtiRatio_ZeroIncome_ReturnsHundredPercent() {
        BigDecimal dti = calculator.calculateDtiRatio(BigDecimal.ZERO, new BigDecimal("1000.00"), new BigDecimal("5000.00"));
        assertEquals(new BigDecimal("100.00"), dti);
    }

    @Test
    @DisplayName("Should classify PRIME eligible borrower and decline low credit score SUBPRIME borrower")
    void assessEligibility_CreditScoreAndDtiTiers() {
        LoanEligibilityAssessmentResponse prime = calculator.assessEligibility(
                new BigDecimal("150000.00"), BigDecimal.ZERO, new BigDecimal("200000.00"), new BigDecimal("8.50"), 24, 780);
        assertTrue(prime.isEligible());
        assertEquals("PRIME", prime.getRiskGrade());

        LoanEligibilityAssessmentResponse declined = calculator.assessEligibility(
                new BigDecimal("150000.00"), BigDecimal.ZERO, new BigDecimal("200000.00"), new BigDecimal("8.50"), 24, 580);
        assertFalse(declined.isEligible());
        assertEquals("SUBPRIME", declined.getRiskGrade());
    }

    @Test
    @DisplayName("Should generate exact N installments whose principal components sum precisely to loan principal")
    void generateRepaymentSchedule_SumOfPrincipalEqualsLoanAmount() {
        Customer customer = TestDataFactory.customer(1L, "CUST1", TestDataFactory.user(1L, "u1", RoleName.CUSTOMER));
        Account account = TestDataFactory.activeAccount(1L, "ACC1", customer, BigDecimal.ZERO);
        Loan loan = TestDataFactory.pendingLoan(1L, "LN1", customer, account, new BigDecimal("100000.00"));
        loan.setEmiAmount(calculator.calculateMonthlyEmi(loan.getAmount(), loan.getInterestRate(), loan.getTermMonths()));

        List<LoanRepaymentSchedule> schedules = calculator.generateRepaymentSchedule(loan, LocalDate.of(2026, 1, 1));

        assertEquals(12, schedules.size());
        BigDecimal totalPrincipal = schedules.stream()
                .map(LoanRepaymentSchedule::getPrincipalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, totalPrincipal.compareTo(loan.getAmount()));
    }
}
