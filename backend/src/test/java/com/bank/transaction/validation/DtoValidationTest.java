package com.bank.transaction.validation;

import com.bank.transaction.dto.*;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("DTO Jakarta Bean Validation Tests")
class DtoValidationTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void initValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        if (validatorFactory != null) {
            validatorFactory.close();
        }
    }

    @Test
    @DisplayName("Should reject DepositRequest with blank account number or non-positive amount")
    void depositRequest_InvalidFields_ReturnsViolations() {
        DepositRequest req = new DepositRequest("", new BigDecimal("0.00"));
        Set<ConstraintViolation<DepositRequest>> violations = validator.validate(req);

        assertEquals(2, violations.size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.00", "-50.00"})
    @DisplayName("Should reject WithdrawalRequest when amount is zero or negative")
    void withdrawalRequest_NonPositiveAmount_FailsValidation(String invalidAmount) {
        WithdrawalRequest req = new WithdrawalRequest("ACC1001", new BigDecimal(invalidAmount));
        Set<ConstraintViolation<WithdrawalRequest>> violations = validator.validate(req);

        assertFalse(violations.isEmpty());
    }

    @Test
    @DisplayName("Should reject AccountCreateRequest with invalid currency length or negative balance")
    void accountCreateRequest_InvalidCurrencyAndNegativeBalance_FailsValidation() {
        AccountCreateRequest req = new AccountCreateRequest("CUST1001", new BigDecimal("-1.00"), "IN");
        Set<ConstraintViolation<AccountCreateRequest>> violations = validator.validate(req);

        assertEquals(2, violations.size());
    }

    @Test
    @DisplayName("Should reject RegisterRequest with invalid email and short password")
    void registerRequest_InvalidEmailAndShortPassword_FailsValidation() {
        RegisterRequest req = new RegisterRequest("ab", "not-an-email", "123", "CUSTOMER");
        Set<ConstraintViolation<RegisterRequest>> violations = validator.validate(req);

        assertEquals(3, violations.size());
    }

    @Test
    @DisplayName("Should reject LoanApplicationRequest below minimum amount, term, or monthly income")
    void loanApplicationRequest_BelowThresholds_FailsValidation() {
        LoanApplicationRequest req = new LoanApplicationRequest(
                "ACC1001",
                new BigDecimal("500.00"),
                0,
                "Short",
                new BigDecimal("1000.00"),
                BigDecimal.ZERO,
                700
        );
        Set<ConstraintViolation<LoanApplicationRequest>> violations = validator.validate(req);

        assertEquals(3, violations.size());
    }

    @Test
    @DisplayName("Should accept valid TransferRequest and FraudAlertReviewRequest with zero violations")
    void validRequests_PassValidation() {
        TransferRequest transfer = new TransferRequest("ACC_A", "ACC_B", new BigDecimal("250.00"));
        FraudAlertReviewRequest review = new FraudAlertReviewRequest(com.bank.transaction.model.FraudAlertStatus.RESOLVED, "Confirmed");

        assertTrue(validator.validate(transfer).isEmpty());
        assertTrue(validator.validate(review).isEmpty());
    }
}
