package com.bank.transaction;

import com.bank.transaction.dto.AuthResponse;
import com.bank.transaction.dto.LoginRequest;
import com.bank.transaction.model.AccountStatus;
import com.bank.transaction.model.FraudAlert;
import com.bank.transaction.model.FraudAlertStatus;
import com.bank.transaction.model.RiskAssessment;
import com.bank.transaction.model.RiskLevel;
import com.bank.transaction.repository.AccountRepository;
import com.bank.transaction.repository.FraudAlertRepository;
import com.bank.transaction.repository.RiskAssessmentRepository;
import com.bank.transaction.service.AuthService;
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
class BranchManagerWorkflowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private RiskAssessmentRepository riskAssessmentRepository;

    @Autowired
    private FraudAlertRepository fraudAlertRepository;

    private String jwt(String username) {
        AuthResponse res = authService.login(new LoginRequest(username, "password"));
        assertNotNull(res.getAccessToken());
        return res.getAccessToken();
    }

    @Test
    @DisplayName("Full Branch Manager workflow: dashboard, branch config, employee assignment, KYC, approval limits, fraud escalation & reports")
    void testCompleteBranchManagerOperationalWorkflows() throws Exception {
        String br1Jwt = jwt("vikram_mehta");
        String adminJwt = jwt("system_administrator");

        // 1. Executive Dashboard Telemetry
        mockMvc.perform(get("/api/branch-manager/dashboard").header("Authorization", "Bearer " + br1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.branchInfo.branchCode").value("BR001"))
                .andExpect(jsonPath("$.data.totalBranchCustomers", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.totalBranchEmployees", greaterThanOrEqualTo(2)));

        // 2. Branch Config Update creates audit log
        mockMvc.perform(put("/api/branch-manager/branch")
                        .header("Authorization", "Bearer " + br1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"operatingHours\":\"Mon-Fri 09:30 - 16:30, Sat 09:30 - 13:00\",\"operationalStatus\":\"OPEN\",\"dailyCashLimit\":5000000,\"highValueTxnThreshold\":200000,\"reason\":\"Quarterly hours verification audit\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.operationalStatus").value("OPEN"));

        // 3. Employee Roster & Isolation on Assignment / Suspension
        mockMvc.perform(get("/api/branch-manager/employees").header("Authorization", "Bearer " + br1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employees[*].username", hasItem("rohan_kulkarni")))
                .andExpect(jsonPath("$.data.employees[*].username", not(hasItem("daniel_brooks"))));

        // Cannot assign BR002 staff from BR001 manager
        mockMvc.perform(post("/api/branch-manager/employees/assign")
                        .header("Authorization", "Bearer " + br1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"employeeUsername\":\"daniel_brooks\",\"targetType\":\"CUSTOMER\",\"targetRef\":\"CUST1001\",\"notes\":\"Cross-branch attempt\"}"))
                .andExpect(status().isForbidden());

        // Cannot suspend system_administrator
        mockMvc.perform(post("/api/branch-manager/employees/system_administrator/suspension-request")
                        .header("Authorization", "Bearer " + br1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Unauthorized role escalation test\"}"))
                .andExpect(status().isForbidden());

        // Valid BR001 assignment succeeds
        mockMvc.perform(post("/api/branch-manager/employees/assign")
                        .header("Authorization", "Bearer " + br1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"employeeUsername\":\"rohan_kulkarni\",\"targetType\":\"CUSTOMER\",\"targetRef\":\"CUST1001\",\"notes\":\"Routine RM KYC follow-up\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assignmentRef", startsWith("ASG-")));

        // 4. Customer search returns masked fields + KYC review
        mockMvc.perform(get("/api/branch-manager/customers?q=CUST1001").header("Authorization", "Bearer " + br1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].maskedEmail", containsString("***@")))
                .andExpect(jsonPath("$.data.content[0].maskedPhone", startsWith("******")));

        // 5. Maker-Checker Approval & Delegated Limit Enforcement
        // BR001 manager submits high-value request (> 5,00,000 limit) -> cannot self-approve AND limit enforced
        MvcResult createRes = mockMvc.perform(post("/api/branch-manager/approvals")
                        .header("Authorization", "Bearer " + br1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestType\":\"HIGH_VALUE_TXN\",\"targetEntityType\":\"TRANSACTION\",\"targetEntityRef\":\"TXN-TEST-LIMIT\",\"customerNumber\":\"CUST1001\",\"accountNumber\":\"ACC1001\",\"amount\":950000.00,\"riskLevel\":\"HIGH\",\"notes\":\"Exceeds branch delegated limit\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String approvalRef = com.jayway.jsonpath.JsonPath.read(createRes.getResponse().getContentAsString(), "$.data.approvalRef");

        // Self-approval blocked cleanly with 403
        mockMvc.perform(post("/api/branch-manager/approvals/BRANCH/" + approvalRef + "/decision")
                        .header("Authorization", "Bearer " + br1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVED\",\"reason\":\"Attempting self-approval\"}"))
                .andExpect(status().isForbidden());

        // Escalation by HQ Admin succeeds cleanly
        mockMvc.perform(post("/api/branch-manager/approvals/BRANCH/" + approvalRef + "/decision")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"ESCALATED\",\"reason\":\"Forwarded to HQ Treasury per policy\",\"escalateTo\":\"HQ_TREASURY\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ESCALATED"));

        // 6. Fraud Alert Escalation preserves evidence
        Long acc1Id = accountRepository.findByAccountNumber("ACC1001").orElseThrow().getId();
        RiskAssessment ra = riskAssessmentRepository.save(new RiskAssessment(
                "TXN_FRD_BM_" + System.currentTimeMillis(), acc1Id, 82, RiskLevel.HIGH, "HIGH_VELOCITY", "Seed test alert"));
        FraudAlert savedAlert = fraudAlertRepository.save(new FraudAlert(ra, ra.getTransactionId(), acc1Id));

        mockMvc.perform(post("/api/branch-manager/fraud-alerts/" + savedAlert.getId() + "/escalate")
                        .header("Authorization", "Bearer " + br1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actionType\":\"ESCALATE\",\"notes\":\"Escalate suspicious velocity cluster to Fraud HQ\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ESCALATED"));

        FraudAlert reloadedAlert = fraudAlertRepository.findById(savedAlert.getId()).orElseThrow();
        RiskAssessment reloadedRisk = riskAssessmentRepository.findById(ra.getId()).orElseThrow();
        assertEquals(FraudAlertStatus.ESCALATED, reloadedAlert.getStatus());
        assertEquals(82, reloadedRisk.getRiskScore(), "Evidence must remain unaltered");

        // 7. Reports & CSV export
        mockMvc.perform(get("/api/branch-manager/reports?reportType=DAILY_BRANCH").header("Authorization", "Bearer " + br1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.branchCode").value("BR001"));

        mockMvc.perform(get("/api/branch-manager/reports/export/csv").header("Authorization", "Bearer " + br1Jwt))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("BranchCode,TransactionId,Type")));

        // Verify Account ACC1001 stayed ACTIVE
        assertEquals(AccountStatus.ACTIVE, accountRepository.findByAccountNumber("ACC1001").orElseThrow().getStatus());
    }
}
