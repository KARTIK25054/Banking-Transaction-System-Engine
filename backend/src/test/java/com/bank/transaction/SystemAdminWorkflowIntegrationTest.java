package com.bank.transaction;

import com.bank.transaction.dto.AuthResponse;
import com.bank.transaction.dto.LoginRequest;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.model.User;
import com.bank.transaction.repository.UserRepository;
import com.bank.transaction.service.AuthService;
import com.bank.transaction.service.SystemAccessService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class SystemAdminWorkflowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    @Autowired
    private SystemAccessService systemAccessService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ObjectMapper objectMapper;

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

    private String loginJwt(String username) {
        AuthResponse res = authService.login(new LoginRequest(username, "password"));
        assertNotNull(res.getAccessToken());
        return res.getAccessToken();
    }

    @Test
    @DisplayName("Phase 3/5: Dashboard KPIs, authentic Actuator monitoring snapshot, and system usage reports")
    void testDashboardMonitoringAndReports() throws Exception {
        String primaryJwt = loginJwt("nisha_deshmukh");

        mockMvc.perform(get("/api/system-admin/dashboard")
                        .header("Authorization", "Bearer " + primaryJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalRegisteredUsers", greaterThanOrEqualTo(5)))
                .andExpect(jsonPath("$.data.activeUsers", greaterThanOrEqualTo(5)))
                .andExpect(jsonPath("$.data.totalBranches", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.healthOverview.backendApi").value("Operational"))
                .andExpect(jsonPath("$.data.healthOverview.databaseConnectivity").value("Operational"))
                .andExpect(jsonPath("$.data.infrastructureMetrics").isMap());

        mockMvc.perform(get("/api/system-admin/monitoring")
                        .header("Authorization", "Bearer " + primaryJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.health.backendApi").value("Operational"))
                .andExpect(jsonPath("$.data.metrics.memoryUsedMb", notNullValue()));

        mockMvc.perform(get("/api/system-admin/reports?type=SYSTEM_USAGE")
                        .header("Authorization", "Bearer " + primaryJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reportType").value("SYSTEM_USAGE"));
    }

    @Test
    @DisplayName("Phase 3: User management lifecycle, masked PII, self-lockout & last-active-admin guards, custom role SoD, & Maker-Checker role grant")
    void testUsersRolesAndGovernance() throws Exception {
        String primaryJwt = loginJwt("nisha_deshmukh");
        String delegatedJwt = loginJwt("kabir_sen");
        String suffix = String.valueOf(System.currentTimeMillis() % 100000);
        String newUsername = "ops_staff_" + suffix;

        // 1. Create technical staff user
        mockMvc.perform(post("/api/system-admin/users")
                        .header("Authorization", "Bearer " + primaryJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + newUsername + "\",\"email\":\"" + newUsername + "@apexbank.test\","
                                + "\"temporaryPassword\":\"TempPass@123\",\"roleName\":\"TELLER\",\"branchCode\":\"BR001\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(newUsername))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        // 2. Inspect customer detail & ensure PII is masked and secrets absent
        mockMvc.perform(get("/api/system-admin/users/aarav_sharma")
                        .header("Authorization", "Bearer " + primaryJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("aarav_sharma"))
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.email", containsString("***")));

        // 3. Suspend & unlock newly created user
        mockMvc.perform(post("/api/system-admin/users/" + newUsername + "/status")
                        .header("Authorization", "Bearer " + primaryJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"SUSPEND\",\"reason\":\"Routine onboarding verification hold\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUSPENDED"));

        mockMvc.perform(post("/api/system-admin/users/" + newUsername + "/status")
                        .header("Authorization", "Bearer " + primaryJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"UNLOCK\",\"reason\":\"Verification completed successfully\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        // 4. Self-lockout guard blocks self-suspension
        mockMvc.perform(post("/api/system-admin/users/nisha_deshmukh/status")
                        .header("Authorization", "Bearer " + primaryJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"SUSPEND\",\"reason\":\"Self suspend test\",\"reauthPassword\":\"password\"}"))
                .andExpect(status().isBadRequest());

        // 5. Last-active-SYSTEM_ADMIN guard blocks removing the final enabled SYSTEM_ADMIN
        java.util.List<String> otherActiveAdmins = userRepository.findAll().stream()
                .filter(u -> u.isEnabled() && !u.getUsername().equals("nisha_deshmukh"))
                .filter(u -> u.getRoles().stream().anyMatch(r -> "SYSTEM_ADMIN".equals(r.getName())))
                .map(User::getUsername)
                .toList();
        for (String adminUser : otherActiveAdmins) {
            mockMvc.perform(post("/api/system-admin/users/" + adminUser + "/status")
                            .header("Authorization", "Bearer " + primaryJwt)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"action\":\"SUSPEND\",\"reason\":\"Temporary test hold\",\"reauthPassword\":\"password\"}"))
                    .andExpect(status().isOk());
        }

        try {
            User nishaUser = userRepository.findByUsername("nisha_deshmukh").orElseThrow();
            assertThrows(InvalidTransactionException.class, () ->
                    systemAccessService.assertNotLastActiveSystemAdmin(nishaUser));
        } finally {
            for (String adminUser : otherActiveAdmins) {
                mockMvc.perform(post("/api/system-admin/users/" + adminUser + "/status")
                                .header("Authorization", "Bearer " + primaryJwt)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"action\":\"ACTIVATE\",\"reason\":\"Restore admin\"}"))
                        .andExpect(status().isOk());
            }
        }

        // Refresh delegated JWT after suspension invalidated earlier sessions
        delegatedJwt = loginJwt("kabir_sen");

        // 6. Role matrix + separation-of-duties forbids creating custom role with financial permissions
        mockMvc.perform(get("/api/system-admin/roles/matrix")
                        .header("Authorization", "Bearer " + primaryJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roles", not(empty())))
                .andExpect(jsonPath("$.data.permissions", not(empty())));

        String customRole = "TECH_AUDITOR_" + suffix;
        mockMvc.perform(post("/api/system-admin/roles")
                        .header("Authorization", "Bearer " + primaryJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + customRole + "\",\"description\":\"Forbidden financial attempt\","
                                + "\"hierarchyLevel\":25,\"permissionNames\":[\"SYSTEM_DASHBOARD_VIEW\",\"CASH_DEPOSIT\"],"
                                + "\"reauthPassword\":\"password\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/system-admin/roles")
                        .header("Authorization", "Bearer " + primaryJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + customRole + "\",\"description\":\"Read-only infrastructure viewer\","
                                + "\"hierarchyLevel\":25,\"permissionNames\":[\"SYSTEM_DASHBOARD_VIEW\",\"SYSTEM_MONITORING_VIEW\"],"
                                + "\"reauthPassword\":\"password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value(customRole));

        // 7. Delegated admin requesting privileged role enters Maker-Checker queue; primary admin approves
        MvcResult parRes = mockMvc.perform(post("/api/system-admin/users/" + newUsername + "/roles")
                        .header("Authorization", "Bearer " + delegatedJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"ASSIGN\",\"roleName\":\"BRANCH_MANAGER\",\"reason\":\"Backup branch supervisor onboarding\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING_APPROVAL"))
                .andReturn();

        String requestRef = objectMapper.readTree(parRes.getResponse().getContentAsString())
                .path("data").path("requestRef").asText();
        assertFalse(requestRef.isBlank());

        mockMvc.perform(post("/api/system-admin/privileged-requests/" + requestRef + "/decision")
                        .header("Authorization", "Bearer " + primaryJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVED\",\"reviewNotes\":\"Verified HR clearance\",\"reauthPassword\":\"password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));
    }

    @Test
    @DisplayName("Phase 4/5: Technical branches, config Maker-Checker & rollback, security incidents, integrations, announcements, honest backups, & CSV audit export")
    void testBranchesConfigsSecurityOpsAndBackups() throws Exception {
        String primaryJwt = loginJwt("nisha_deshmukh");
        String delegatedJwt = loginJwt("kabir_sen");
        String suffix = String.valueOf(System.currentTimeMillis() % 10000);
        String branchCode = "BR" + suffix;

        // 1. Branch technical provisioning & toggle
        mockMvc.perform(post("/api/system-admin/branches")
                        .header("Authorization", "Bearer " + primaryJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"branchCode\":\"" + branchCode + "\",\"branchName\":\"Tech Ops Hub " + suffix + "\","
                                + "\"city\":\"Bengaluru\",\"ifscCode\":\"APEX000" + suffix + "\","
                                + "\"operatingHours\":\"Mon-Fri 09:00 - 17:00\",\"operationalStatus\":\"OPEN\","
                                + "\"reason\":\"Provision regional ops center\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.branchCode").value(branchCode));

        mockMvc.perform(post("/api/system-admin/branches/" + branchCode + "/status")
                        .header("Authorization", "Bearer " + primaryJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false,\"reason\":\"Planned cabling upgrade\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("INACTIVE"));

        // 2. Configuration typed validation, Maker-Checker approval, & rollback
        mockMvc.perform(put("/api/system-admin/configs/security.password_min_length")
                        .header("Authorization", "Bearer " + primaryJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"proposedValue\":\"5\",\"reason\":\"Invalid weak length\",\"reauthPassword\":\"password\"}"))
                .andExpect(status().isBadRequest());

        MvcResult cfgRes = mockMvc.perform(put("/api/system-admin/configs/session.jwt_expiration_minutes")
                        .header("Authorization", "Bearer " + delegatedJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"proposedValue\":\"720\",\"reason\":\"Tighten session lifetime\",\"reauthPassword\":\"password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING_APPROVAL"))
                .andReturn();

        String cfgRef = objectMapper.readTree(cfgRes.getResponse().getContentAsString())
                .path("data").path("requestRef").asText();

        mockMvc.perform(post("/api/system-admin/config-requests/" + cfgRef + "/decision")
                        .header("Authorization", "Bearer " + primaryJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVED\",\"reviewNotes\":\"Tightening approved\",\"reauthPassword\":\"password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mockMvc.perform(post("/api/system-admin/configs/session.jwt_expiration_minutes/rollback")
                        .header("Authorization", "Bearer " + primaryJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Restore default 1440m lifetime\",\"reauthPassword\":\"password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.restoredValue").value("1440"));

        // 3. Security incident lifecycle
        MvcResult incRes = mockMvc.perform(post("/api/system-admin/security/incidents")
                        .header("Authorization", "Bearer " + primaryJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Repeated brute-force spike " + suffix + "\",\"category\":\"BRUTE_FORCE\","
                                + "\"severity\":\"HIGH\",\"sourceIp\":\"203.0.113.42\",\"description\":\"Automated credential stuffing probe\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OPEN"))
                .andReturn();

        String incidentId = objectMapper.readTree(incRes.getResponse().getContentAsString())
                .path("data").path("incidentId").asText();

        mockMvc.perform(put("/api/system-admin/security/incidents/" + incidentId)
                        .header("Authorization", "Bearer " + primaryJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONTAINED\",\"assignedTo\":\"nisha_deshmukh\",\"resolutionNotes\":\"Source IP blocked at gateway\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONTAINED"));

        // 4. Integration secret masking & live probe
        mockMvc.perform(get("/api/system-admin/integrations")
                        .header("Authorization", "Bearer " + primaryJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.integrationCode=='POSTGRES_PRIMARY')].secretMaskedRef",
                        everyItem(containsString("****"))));

        mockMvc.perform(post("/api/system-admin/integrations/POSTGRES_PRIMARY/probe")
                        .header("Authorization", "Bearer " + primaryJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.healthStatus").value("OPERATIONAL"));

        // 5. System announcement broadcast
        mockMvc.perform(post("/api/system-admin/announcements")
                        .header("Authorization", "Bearer " + primaryJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Maintenance Notice " + suffix + "\",\"message\":\"Scheduled DB vacuum window tonight\","
                                + "\"severity\":\"INFO\",\"targetAudience\":\"SYSTEM_ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recipientCount", greaterThanOrEqualTo(1)));

        // 6. Backup truthfulness check (must report NOT_CONFIGURED without fabricating success)
        mockMvc.perform(post("/api/system-admin/backups/initiate")
                        .header("Authorization", "Bearer " + primaryJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"backupType\":\"POSTGRES_LOGICAL_DUMP\",\"triggerMode\":\"MANUAL\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("NOT_CONFIGURED"));

        // 7. Immutable audit search & CSV export
        mockMvc.perform(get("/api/system-admin/audit-logs/search?module=CONFIGURATION")
                        .header("Authorization", "Bearer " + primaryJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", not(empty())));

        MvcResult csvRes = mockMvc.perform(get("/api/system-admin/audit-logs/export")
                        .header("Authorization", "Bearer " + primaryJwt))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andReturn();
        String csvBody = csvRes.getResponse().getContentAsString();
        assertTrue(csvBody.startsWith("AuditId,ActorUsername,ActorRole,Module,ActionType"));
    }
}
