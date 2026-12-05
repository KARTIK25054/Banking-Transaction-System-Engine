package com.bank.transaction.controller;

import com.bank.transaction.config.SecurityConfig;
import com.bank.transaction.dto.LoanApplicationRequest;
import com.bank.transaction.dto.LoanResponse;
import com.bank.transaction.model.LoanStatus;
import com.bank.transaction.security.CustomUserDetailsService;
import com.bank.transaction.security.JwtAuthenticationEntryPoint;
import com.bank.transaction.security.JwtTokenProvider;
import com.bank.transaction.service.LoanService;
import com.bank.transaction.service.SecurityEventService;
import com.bank.transaction.service.SystemSessionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(LoanController.class)
@Import({SecurityConfig.class, JwtAuthenticationEntryPoint.class})
@DisplayName("LoanController WebMvcTest Suite")
class LoanControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockBean private LoanService loanService;
    @MockBean private JwtTokenProvider tokenProvider;
    @MockBean private CustomUserDetailsService userDetailsService;
    @MockBean private SecurityEventService securityEventService;
    @MockBean private SystemSessionService systemSessionService;

    @Test
    @WithMockUser(username = "cust_alice", roles = "CUSTOMER")
    @DisplayName("Should permit CUSTOMER to submit loan application and receive 201 Created")
    void applyForLoan_Customer_Returns201() throws Exception {
        LoanApplicationRequest req = new LoanApplicationRequest("ACC1001", new BigDecimal("50000.00"), 12, "Medical");
        LoanResponse res = new LoanResponse();
        res.setLoanId("LN_901");
        res.setStatus(LoanStatus.PENDING);

        when(loanService.applyForLoan(eq("cust_alice"), any(LoanApplicationRequest.class))).thenReturn(res);

        mockMvc.perform(post("/api/loans/apply")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.loanId").value("LN_901"))
                .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    @WithMockUser(username = "teller1", roles = "TELLER")
    @DisplayName("Should deny TELLER applying on /api/loans/apply")
    void applyForLoan_TellerForbidden_Returns403() throws Exception {
        LoanApplicationRequest req = new LoanApplicationRequest("ACC1001", new BigDecimal("50000.00"), 12, "Medical");

        mockMvc.perform(post("/api/loans/apply")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "officer1", roles = "LOAN_OFFICER")
    @DisplayName("Should permit LOAN_OFFICER to list loan portfolio")
    void getLoans_LoanOfficer_Returns200() throws Exception {
        LoanResponse loan = new LoanResponse();
        loan.setLoanId("LN_101");
        when(loanService.getLoans(any(), any(), any())).thenReturn(new PageImpl<>(List.of(loan)));

        mockMvc.perform(get("/api/loans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].loanId").value("LN_101"));
    }

    @Test
    @WithMockUser(username = "cust_alice", roles = "CUSTOMER")
    @DisplayName("Should block CUSTOMER from listing all bank loans via /api/loans")
    void getLoans_CustomerForbidden_Returns403() throws Exception {
        mockMvc.perform(get("/api/loans"))
                .andExpect(status().isForbidden());
    }
}
