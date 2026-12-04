package com.bank.transaction;

import com.bank.transaction.dto.AuthResponse;
import com.bank.transaction.dto.LoginRequest;
import com.bank.transaction.repository.UserRepository;
import com.bank.transaction.security.JwtTokenProvider;
import com.bank.transaction.service.AuthService;
import com.bank.transaction.service.SystemAccessService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class SystemAdminAuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private SystemAccessService systemAccessService;

    @Autowired
    private UserRepository userRepository;

    @org.junit.jupiter.api.BeforeEach
    void ensureSeededAdminsEnabled() {
        for (String adminUsername : java.util.List.of("nisha_deshmukh", "kabir_sen")) {
            userRepository.findByUsername(adminUsername).ifPresent(u -> {
                if (!u.isEnabled() || !"ACTIVE".equalsIgnoreCase(u.getStatus())) {
                    u.setEnabled(true);
                    u.setStatus("ACTIVE");
                    u.setSuspendedReason(null);
                    userRepository.save(u);
                }
            });
        }
    }

    private AuthResponse login(String username) {
        AuthResponse res = authService.login(new LoginRequest(username, "password"));
        assertNotNull(res.getAccessToken());
        return res;
    }

    @Test
    @DisplayName("Phase 2: SYSTEM_ADMIN primary vs delegated profile enrichment & granular SYSTEM_* permissions")
    void testSystemAdminProfilesAndPermissions() throws Exception {
        AuthResponse primary = login("nisha_deshmukh");
        assertEquals("EMP9001", primary.getEmployeeId());
        assertEquals("SYSADM01", primary.getSystemAdminId());
        assertEquals("PRIMARY_SYSTEM_ADMIN", primary.getAdminTier());
        assertTrue(primary.getRoles().contains("ROLE_SYSTEM_ADMIN"));
        assertFalse(primary.getRoles().contains("ROLE_ADMIN"));
        assertTrue(primary.getPermissions().contains("SYSTEM_DASHBOARD_VIEW"));
        assertTrue(primary.getPermissions().contains("SYSTEM_SECURITY_CONFIG_UPDATE"));
        assertTrue(primary.getPermissions().contains("SYSTEM_RECOVERY_APPROVE"));

        mockMvc.perform(get("/api/system-admin/profile")
                        .header("Authorization", "Bearer " + primary.getAccessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.adminId").value("SYSADM01"))
                .andExpect(jsonPath("$.data.primaryAdmin").value(true))
                .andExpect(jsonPath("$.data.financialAuthorityGranted").value(false))
                .andExpect(jsonPath("$.data.restrictedPrivilegedOperations", hasSize(0)));

        AuthResponse delegated = login("kabir_sen");
        assertEquals("SYSADM02", delegated.getSystemAdminId());
        assertEquals("DELEGATED_SYSTEM_ADMIN", delegated.getAdminTier());

        mockMvc.perform(get("/api/system-admin/profile")
                        .header("Authorization", "Bearer " + delegated.getAccessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.primaryAdmin").value(false))
                .andExpect(jsonPath("$.data.restrictedPrivilegedOperations", hasItem("SYSTEM_RECOVERY_APPROVE")));
    }

    @Test
    @DisplayName("Phase 2: Critical separation of duties - SYSTEM_ADMIN denied on financial, loan, teller, branch, and fraud endpoints")
    void testSystemAdminBlockedFromFinancialOperations() throws Exception {
        String sysAdminJwt = login("nisha_deshmukh").getAccessToken();

        // Financial transactions blocked
        mockMvc.perform(post("/api/transactions/deposit")
                        .header("Authorization", "Bearer " + sysAdminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountNumber\":\"ACC1001\",\"amount\":500}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/transactions/transfer")
                        .header("Authorization", "Bearer " + sysAdminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceAccountNumber\":\"ACC1001\",\"destinationAccountNumber\":\"ACC2004\",\"amount\":500}"))
                .andExpect(status().isForbidden());

        // Direct account freeze and balance/limit controls blocked
        mockMvc.perform(post("/api/accounts/ACC1001/freeze")
                        .header("Authorization", "Bearer " + sysAdminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Attempt by sysadmin\"}"))
                .andExpect(status().isForbidden());

        // Loan review / approval / disbursement blocked
        mockMvc.perform(get("/api/loans")
                        .header("Authorization", "Bearer " + sysAdminJwt))
                .andExpect(status().isForbidden());

        // Teller & Branch Manager operational endpoints blocked
        mockMvc.perform(get("/api/teller/dashboard")
                        .header("Authorization", "Bearer " + sysAdminJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/branch-manager/dashboard")
                        .header("Authorization", "Bearer " + sysAdminJwt))
                .andExpect(status().isForbidden());

        // Fraud alerts endpoint blocked
        mockMvc.perform(get("/api/fraud/alerts")
                        .header("Authorization", "Bearer " + sysAdminJwt))
                .andExpect(status().isForbidden());

        // Non-system-admin roles (customer, teller, risk analyst) blocked from /api/system-admin/**
        String customerJwt = login("aarav_sharma").getAccessToken();
        mockMvc.perform(get("/api/system-admin/profile")
                        .header("Authorization", "Bearer " + customerJwt))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Phase 2: Delegated admin ceiling, step-up reauthentication, separation-of-duties guard, & live JWT session revocation")
    void testPrivilegedControlsAndLiveSessionRevocation() throws Exception {
        AuthResponse primary = login("nisha_deshmukh");
        AuthResponse delegated = login("kabir_sen");
        AuthResponse targetCustomer = login("aarav_sharma");

        String primaryJwt = primary.getAccessToken();
        String delegatedJwt = delegated.getAccessToken();
        String customerJwt = targetCustomer.getAccessToken();
        String customerSessionId = jwtTokenProvider.getSessionIdFromToken(customerJwt);
        assertNotNull(customerSessionId);

        // Delegated admin blocked on primary-only security operation even with password
        mockMvc.perform(post("/api/system-admin/privileged-action/verify-tier")
                        .header("Authorization", "Bearer " + delegatedJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"password\"}"))
                .andExpect(status().isForbidden());

        // Primary admin blocked with wrong password, succeeds with valid password
        mockMvc.perform(post("/api/system-admin/reauthenticate")
                        .header("Authorization", "Bearer " + primaryJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"wrong_pw\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/system-admin/privileged-action/verify-tier")
                        .header("Authorization", "Bearer " + primaryJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verified").value(true));

        // Separation-of-duties helper rejects assigning financial permission to technical roles
        assertThrows(AccessDeniedException.class, () ->
                systemAccessService.assertNonFinancialPermissionsOnly(List.of("SYSTEM_USER_VIEW", "CASH_DEPOSIT")));

        // Verify customer JWT works before session revocation, then revoke via System Admin & confirm rejection (401)
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + customerJwt))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/system-admin/sessions/" + customerSessionId + "/revoke")
                        .header("Authorization", "Bearer " + primaryJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Suspicious concurrent access detected\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REVOKED"));

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + customerJwt))
                .andExpect(status().isUnauthorized());

        // Audit logs capture the session revocation immutably
        mockMvc.perform(get("/api/system-admin/audit-logs")
                        .header("Authorization", "Bearer " + primaryJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", not(empty())))
                .andExpect(jsonPath("$.data.content[0].actionType").isNotEmpty());
    }
}
