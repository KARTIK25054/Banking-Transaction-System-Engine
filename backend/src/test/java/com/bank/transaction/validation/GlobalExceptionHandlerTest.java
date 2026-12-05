package com.bank.transaction.validation;

import com.bank.transaction.exception.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@DisplayName("GlobalExceptionHandler HTTP Contract Tests")
class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @RestController
    @RequestMapping("/test-errors")
    static class ProbeController {
        @GetMapping("/customer-missing")
        public void customerMissing() {
            throw new CustomerNotFoundException("Customer missing");
        }

        @GetMapping("/account-missing")
        public void accountMissing() {
            throw new AccountNotFoundException("Account missing");
        }

        @GetMapping("/account-frozen")
        public void accountFrozen() {
            throw new AccountFrozenException("Account is frozen");
        }

        @GetMapping("/insufficient")
        public void insufficient() {
            throw new InsufficientBalanceException("Low funds");
        }

        @GetMapping("/limit")
        public void limit() {
            throw new TransactionLimitExceededException("Limit exceeded");
        }

        @GetMapping("/duplicate")
        public void duplicate() {
            throw new DuplicateTransactionException("Duplicate TXN");
        }

        @GetMapping("/mfa")
        public void mfa() {
            throw new MfaRequiredException("MFA needed", Map.of("challengeId", "CH-1"));
        }

        @GetMapping("/locked")
        public void locked() {
            throw new AccountLockedException("Locked account");
        }

        @GetMapping("/rate-limit")
        public void rateLimit() {
            throw new RateLimitExceededException("Too many OTPs");
        }

        @GetMapping("/forbidden")
        public void forbidden() {
            throw new AccessDeniedException("Forbidden");
        }

        @GetMapping("/unauthorized")
        public void unauthorized() {
            throw new BadCredentialsException("Invalid credentials");
        }

        @PostMapping("/validate")
        public void validateBody(@Valid @RequestBody ProbePayload payload) {}
    }

    static class ProbePayload {
        @NotBlank(message = "Field required")
        public String name;
    }

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ProbeController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("Should return HTTP 404 for CustomerNotFoundException and AccountNotFoundException")
    void notFoundExceptions_Return404() throws Exception {
        mockMvc.perform(get("/test-errors/customer-missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("CUSTOMER_NOT_FOUND"));

        mockMvc.perform(get("/test-errors/account-missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_NOT_FOUND"));
    }

    @Test
    @DisplayName("Should return HTTP 403 for AccountFrozenException and AccessDeniedException")
    void forbiddenExceptions_Return403() throws Exception {
        mockMvc.perform(get("/test-errors/account-frozen"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_FROZEN"));

        mockMvc.perform(get("/test-errors/forbidden"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));
    }

    @Test
    @DisplayName("Should return HTTP 400 with field errors for MethodArgumentNotValidException")
    void validationException_Return400WithFieldMap() throws Exception {
        mockMvc.perform(post("/test-errors/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.data.name").value("Field required"));
    }

    @Test
    @DisplayName("Should return 400, 401, 409, 423, 428, and 429 for domain & security exceptions")
    void domainAndSecurityStatusMappings() throws Exception {
        mockMvc.perform(get("/test-errors/insufficient"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INSUFFICIENT_BALANCE"));

        mockMvc.perform(get("/test-errors/limit"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("TRANSACTION_LIMIT_EXCEEDED"));

        mockMvc.perform(get("/test-errors/duplicate"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE_TRANSACTION"));

        mockMvc.perform(get("/test-errors/mfa"))
                .andExpect(status().isPreconditionRequired())
                .andExpect(jsonPath("$.data.challengeId").value("CH-1"));

        mockMvc.perform(get("/test-errors/locked"))
                .andExpect(status().isLocked());

        mockMvc.perform(get("/test-errors/rate-limit"))
                .andExpect(status().isTooManyRequests());

        mockMvc.perform(get("/test-errors/unauthorized"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));
    }
}
