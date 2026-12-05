package com.bank.transaction.controller;

import com.bank.transaction.config.SecurityConfig;
import com.bank.transaction.dto.AccountCreateRequest;
import com.bank.transaction.dto.AccountResponse;
import com.bank.transaction.dto.AccountStatusUpdateRequest;
import com.bank.transaction.model.AccountStatus;
import com.bank.transaction.security.CustomUserDetailsService;
import com.bank.transaction.security.JwtAuthenticationEntryPoint;
import com.bank.transaction.security.JwtTokenProvider;
import com.bank.transaction.service.AccountService;
import com.bank.transaction.service.SecurityEventService;
import com.bank.transaction.service.SystemSessionService;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AccountController.class)
@Import({SecurityConfig.class, JwtAuthenticationEntryPoint.class})
@DisplayName("AccountController WebMvcTest Suite")
class AccountControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockBean private AccountService accountService;
    @MockBean private JwtTokenProvider tokenProvider;
    @MockBean private CustomUserDetailsService userDetailsService;
    @MockBean private SecurityEventService securityEventService;
    @MockBean private SystemSessionService systemSessionService;

    @Test
    @DisplayName("Should reject unauthenticated account creation with 401 Unauthorized")
    void createAccount_Unauthenticated_Returns401() throws Exception {
        AccountCreateRequest request = new AccountCreateRequest("CUST1", new BigDecimal("1000.00"), "INR");

        mockMvc.perform(post("/api/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));
    }

    @Test
    @WithMockUser(username = "teller1", roles = "TELLER")
    @DisplayName("Should allow TELLER to create account and return 201 Created")
    void createAccount_TellerRole_Returns201() throws Exception {
        AccountCreateRequest request = new AccountCreateRequest("CUST1", new BigDecimal("2500.00"), "INR");
        AccountResponse response = new AccountResponse();
        response.setId(10L);
        response.setAccountNumber("ACC1001");
        response.setCustomerNumber("CUST1");
        response.setBalance(new BigDecimal("2500.00"));
        response.setStatus(AccountStatus.ACTIVE);

        when(accountService.createAccount(any(AccountCreateRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accountNumber").value("ACC1001"));
    }

    @Test
    @WithMockUser(username = "cust1", roles = "CUSTOMER")
    @DisplayName("Should reject CUSTOMER trying to create an account with 403 Forbidden")
    void createAccount_CustomerRole_Returns403() throws Exception {
        AccountCreateRequest request = new AccountCreateRequest("CUST1", new BigDecimal("2500.00"), "INR");

        mockMvc.perform(post("/api/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));
    }

    @Test
    @WithMockUser(username = "teller1", roles = "TELLER")
    @DisplayName("Should return 400 VALIDATION_FAILED when AccountCreateRequest has negative initial balance")
    void createAccount_InvalidRequest_Returns400() throws Exception {
        AccountCreateRequest invalid = new AccountCreateRequest("", new BigDecimal("-50.00"), "IN");

        mockMvc.perform(post("/api/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"));
    }

    @Test
    @WithMockUser(username = "bm1", roles = "BRANCH_MANAGER")
    @DisplayName("Should allow BRANCH_MANAGER to freeze/update account status")
    void updateAccountStatus_BranchManager_Returns200() throws Exception {
        AccountStatusUpdateRequest request = new AccountStatusUpdateRequest(AccountStatus.FROZEN, "AML Hold", "bm1");
        AccountResponse response = new AccountResponse();
        response.setAccountNumber("ACC1001");
        response.setStatus(AccountStatus.FROZEN);

        when(accountService.updateAccountStatus(eq("ACC1001"), any(AccountStatusUpdateRequest.class)))
                .thenReturn(response);

        mockMvc.perform(put("/api/accounts/ACC1001/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("FROZEN"));
    }

    @Test
    @WithMockUser(username = "teller1", roles = "TELLER")
    @DisplayName("Should forbid TELLER from freezing/updating account status")
    void updateAccountStatus_TellerForbidden_Returns403() throws Exception {
        AccountStatusUpdateRequest request = new AccountStatusUpdateRequest(AccountStatus.FROZEN, "Try freeze", "teller1");

        mockMvc.perform(put("/api/accounts/ACC1001/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }
}
