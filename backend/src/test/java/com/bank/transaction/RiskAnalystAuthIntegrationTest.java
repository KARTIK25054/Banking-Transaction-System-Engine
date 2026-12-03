package com.bank.transaction;

import com.bank.transaction.dto.AuthResponse;
import com.bank.transaction.dto.LoginRequest;
import com.bank.transaction.model.AccountStatus;
import com.bank.transaction.repository.AccountRepository;
import com.bank.transaction.service.AuthService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class RiskAnalystAuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    @Autowired
    private AccountRepository accountRepository;

    private String loginJwt(String username) {
        AuthResponse res = authService.login(new LoginRequest(username, "password"));
        assertNotNull(res.getAccessToken());
        return res.getAccessToken();
    }

    @Test
    @DisplayName("Phase 2: Risk Analyst login metadata, 34 granular RISK_* permissions (excluding RISK_RULE_CHANGE_APPROVE)")
    void testRiskAnalystProfileAndPermissions() throws Exception {
        AuthResponse raLogin = authService.login(new LoginRequest("kavya_nair", "password"));
        assertEquals("EMP4010", raLogin.getEmployeeId());
        assertEquals("RA401", raLogin.getAnalystId());
        assertEquals("BR001", raLogin.getBranchCode());
        assertTrue(raLogin.getRoles().contains("ROLE_RISK_ANALYST"));
        assertTrue(raLogin.getPermissions().contains("RISK_DASHBOARD_VIEW"));
        assertTrue(raLogin.getPermissions().contains("RISK_CASE_CREATE"));
        assertTrue(raLogin.getPermissions().contains("RISK_RULE_CHANGE_REQUEST"));
        assertFalse(raLogin.getPermissions().contains("RISK_RULE_CHANGE_APPROVE"),
                "Ordinary Risk Analysts must NOT hold production rule approval power");

        String jwtBr1 = raLogin.getAccessToken();
        mockMvc.perform(get("/api/risk-analyst/profile").header("Authorization", "Bearer " + jwtBr1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.analystId").value("RA401"))
                .andExpect(jsonPath("$.data.branchCode").value("BR001"))
                .andExpect(jsonPath("$.data.crossBranchScope").value(false));
    }

    @Test
    @DisplayName("Phase 2: Branch-level data isolation & unauthorized direct account freeze prevention")
    void testBranchIsolationAndMakerCheckerRestrictionRequest() throws Exception {
        String jwtBr1 = loginJwt("kavya_nair");
        String jwtBr2 = loginJwt("arjun_rao");
        String jwtCustomer = loginJwt("aarav_sharma");
        String jwtTeller = loginJwt("rohan_kulkarni");
        String jwtAdmin = loginJwt("system_administrator");

        // 1. Cross-branch query isolation
        mockMvc.perform(get("/api/risk-analyst/scope?branchCode=BR002").header("Authorization", "Bearer " + jwtBr1))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/risk-analyst/scope?branchCode=BR001").header("Authorization", "Bearer " + jwtBr2))
                .andExpect(status().isForbidden());

        // BR002 analyst sees only BR002
        mockMvc.perform(get("/api/risk-analyst/scope").header("Authorization", "Bearer " + jwtBr2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].branchCode").value("BR002"));

        // 2. Unauthorized direct freeze/unfreeze/status/limits must return 403 Forbidden for RISK_ANALYST
        mockMvc.perform(post("/api/accounts/ACC1001/freeze")
                        .header("Authorization", "Bearer " + jwtBr1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Direct bypass attempt\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/accounts/ACC1001/unfreeze")
                        .header("Authorization", "Bearer " + jwtBr1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Direct bypass attempt\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/accounts/ACC1001/limits")
                        .header("Authorization", "Bearer " + jwtBr1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dailyLimit\":1000,\"perTransactionLimit\":500}"))
                .andExpect(status().isForbidden());

        // 3. Risk Analyst CAN submit Maker-Checker restriction recommendation within own branch (masked output)
        mockMvc.perform(post("/api/risk-analyst/accounts/ACC1001/restriction-request")
                        .header("Authorization", "Bearer " + jwtBr1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actionType\":\"FREEZE\",\"riskLevel\":\"HIGH\",\"reason\":\"Unusual rapid burst transfers under review\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.approvalRef", startsWith("RSK-APR-")))
                .andExpect(jsonPath("$.data.maskedAccountNumber").value("****1001"))
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        // Account ACC1001 remains ACTIVE until Manager/Admin approves
        assertEquals(AccountStatus.ACTIVE, accountRepository.findByAccountNumber("ACC1001").orElseThrow().getStatus());

        // Cross-branch restriction request blocked (BR001 analyst targeting BR002 account ACC2101)
        mockMvc.perform(post("/api/risk-analyst/accounts/ACC2101/restriction-request")
                        .header("Authorization", "Bearer " + jwtBr1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actionType\":\"FREEZE\",\"reason\":\"Cross branch attempt\"}"))
                .andExpect(status().isForbidden());

        // Non-analyst roles denied Risk Analyst endpoints
        mockMvc.perform(get("/api/risk-analyst/profile").header("Authorization", "Bearer " + jwtCustomer))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/risk-analyst/audit-logs").header("Authorization", "Bearer " + jwtTeller))
                .andExpect(status().isForbidden());

        // Admin has cross-branch scope
        mockMvc.perform(get("/api/risk-analyst/scope?branchCode=BR002").header("Authorization", "Bearer " + jwtAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].branchCode").value("BR002"));
    }
}
