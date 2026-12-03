package com.bank.transaction;

import com.bank.transaction.dto.AuthResponse;
import com.bank.transaction.dto.LoginRequest;
import com.bank.transaction.service.AuthService;
import com.bank.transaction.service.BranchAccessService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class BranchManagerAuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    @Autowired
    private BranchAccessService branchAccessService;

    private String loginJwt(String username) {
        AuthResponse res = authService.login(new LoginRequest(username, "password"));
        assertNotNull(res.getAccessToken(), "Expected non-mfa JWT token for test user " + username);
        return res.getAccessToken();
    }

    @Test
    @DisplayName("Phase 2: Branch Manager login metadata, granular BRANCH_* permissions, and self-approval guard")
    void testBranchManagerLoginProfileAndMakerCheckerGuard() throws Exception {
        AuthResponse br1Login = authService.login(new LoginRequest("vikram_mehta", "password"));
        assertEquals("EMP1010", br1Login.getEmployeeId());
        assertEquals("BMGR101", br1Login.getManagerId());
        assertEquals("BR001", br1Login.getBranchCode());
        assertTrue(br1Login.getRoles().contains("ROLE_BRANCH_MANAGER"));
        assertTrue(br1Login.getPermissions().contains("BRANCH_DASHBOARD_VIEW"));
        assertTrue(br1Login.getPermissions().contains("BRANCH_FRAUD_ALERT_ESCALATE"));

        String jwtBr1 = br1Login.getAccessToken();
        mockMvc.perform(get("/api/branch-manager/profile").header("Authorization", "Bearer " + jwtBr1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.managerId").value("BMGR101"))
                .andExpect(jsonPath("$.data.branchCode").value("BR001"))
                .andExpect(jsonPath("$.data.permissions", hasItem("BRANCH_LOAN_APPROVE")));

        mockMvc.perform(get("/api/branch-manager/branch").header("Authorization", "Bearer " + jwtBr1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.branchCode").value("BR001"))
                .andExpect(jsonPath("$.data.highValueTxnThreshold").value(200000.00));

        assertThrows(AccessDeniedException.class, () ->
                branchAccessService.assertNotSelfApproval("vikram_mehta", "vikram_mehta", "branch request"));
    }

    @Test
    @DisplayName("Phase 2: Branch-level data isolation blocks cross-branch access for Branch Managers")
    void testCrossBranchIsolationAndRoleDenials() throws Exception {
        String jwtBr1 = loginJwt("vikram_mehta");
        String jwtBr2 = loginJwt("sanjay_kapoor");
        String jwtLoanOfficer = loginJwt("ananya_verma");
        String jwtTeller = loginJwt("rohan_kulkarni");
        String jwtCustomer = loginJwt("aarav_sharma");
        String jwtAdmin = loginJwt("system_administrator");

        // BR001 manager cannot inspect BR002; BR002 manager cannot inspect BR001
        mockMvc.perform(get("/api/branch-manager/branch?branchCode=BR002").header("Authorization", "Bearer " + jwtBr1))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/branch-manager/branch?branchCode=BR001").header("Authorization", "Bearer " + jwtBr2))
                .andExpect(status().isForbidden());

        // BR002 manager sees only BR002
        mockMvc.perform(get("/api/branch-manager/branches").header("Authorization", "Bearer " + jwtBr2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].branchCode").value("BR002"));

        // Non-manager roles are denied Branch Manager endpoints
        mockMvc.perform(get("/api/branch-manager/profile").header("Authorization", "Bearer " + jwtLoanOfficer))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/branch-manager/branch").header("Authorization", "Bearer " + jwtTeller))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/branch-manager/audit-logs").header("Authorization", "Bearer " + jwtCustomer))
                .andExpect(status().isForbidden());

        // Admin can inspect all branches
        mockMvc.perform(get("/api/branch-manager/branch?branchCode=BR002").header("Authorization", "Bearer " + jwtAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.branchCode").value("BR002"));
    }
}
