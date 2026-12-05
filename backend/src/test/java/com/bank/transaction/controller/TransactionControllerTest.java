package com.bank.transaction.controller;

import com.bank.transaction.config.SecurityConfig;
import com.bank.transaction.dto.DepositRequest;
import com.bank.transaction.dto.TransactionResponse;
import com.bank.transaction.dto.TransferRequest;
import com.bank.transaction.dto.WithdrawalRequest;
import com.bank.transaction.exception.InsufficientBalanceException;
import com.bank.transaction.exception.MfaRequiredException;
import com.bank.transaction.model.TransactionStatus;
import com.bank.transaction.model.TransactionType;
import com.bank.transaction.security.CustomUserDetailsService;
import com.bank.transaction.security.JwtAuthenticationEntryPoint;
import com.bank.transaction.security.JwtTokenProvider;
import com.bank.transaction.service.AdaptiveMfaService;
import com.bank.transaction.service.SecurityEventService;
import com.bank.transaction.service.SystemSessionService;
import com.bank.transaction.service.TransactionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(TransactionController.class)
@Import({SecurityConfig.class, JwtAuthenticationEntryPoint.class})
@DisplayName("TransactionController WebMvcTest Suite")
class TransactionControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockBean private TransactionService transactionService;
    @MockBean private AdaptiveMfaService adaptiveMfaService;
    @MockBean private JwtTokenProvider tokenProvider;
    @MockBean private CustomUserDetailsService userDetailsService;
    @MockBean private SecurityEventService securityEventService;
    @MockBean private SystemSessionService systemSessionService;

    @Test
    @WithMockUser(username = "teller1", roles = "TELLER")
    @DisplayName("Should allow TELLER to process deposit and return 201 Created")
    void deposit_TellerRole_Returns201() throws Exception {
        DepositRequest request = new DepositRequest("TXN_D1", "ACC1001", new BigDecimal("500.00"), "teller1");
        TransactionResponse response = new TransactionResponse();
        response.setTransactionId("TXN_D1");
        response.setType(TransactionType.DEPOSIT);
        response.setStatus(TransactionStatus.SUCCESS);
        response.setAmount(new BigDecimal("500.00"));

        when(transactionService.processDeposit(any(DepositRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/transactions/deposit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.transactionId").value("TXN_D1"))
                .andExpect(jsonPath("$.data.status").value("SUCCESS"));
    }

    @Test
    @WithMockUser(username = "loan1", roles = "LOAN_OFFICER")
    @DisplayName("Should forbid LOAN_OFFICER from initiating deposit directly")
    void deposit_LoanOfficerForbidden_Returns403() throws Exception {
        DepositRequest request = new DepositRequest("TXN_D2", "ACC1001", new BigDecimal("500.00"), "loan1");

        mockMvc.perform(post("/api/transactions/deposit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "cust1", roles = "CUSTOMER")
    @DisplayName("Should map InsufficientBalanceException on withdrawal to 400 Bad Request")
    void withdrawal_InsufficientBalance_Returns400() throws Exception {
        WithdrawalRequest request = new WithdrawalRequest("TXN_W1", "ACC1001", new BigDecimal("99999.00"), "cust1");
        when(transactionService.processWithdrawal(any(WithdrawalRequest.class)))
                .thenThrow(new InsufficientBalanceException("Insufficient balance"));

        mockMvc.perform(post("/api/transactions/withdrawal")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INSUFFICIENT_BALANCE"));
    }

    @Test
    @WithMockUser(username = "cust1", roles = "CUSTOMER")
    @DisplayName("Should enforce adaptive MFA challenge with 428 Precondition Required on high-value transfer")
    void transfer_AdaptiveMfaTriggered_Returns428() throws Exception {
        TransferRequest request = new TransferRequest("TXN_T1", "ACC_A", "ACC_B", new BigDecimal("35000.00"), "cust1");
        doThrow(new MfaRequiredException("OTP verification required", Map.of("challengeId", "CH-55")))
                .when(adaptiveMfaService)
                .enforceTransferVerification(eq("cust1"), any(TransferRequest.class), any());

        mockMvc.perform(post("/api/transactions/transfer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isPreconditionRequired())
                .andExpect(jsonPath("$.data.challengeId").value("CH-55"));
    }
}
