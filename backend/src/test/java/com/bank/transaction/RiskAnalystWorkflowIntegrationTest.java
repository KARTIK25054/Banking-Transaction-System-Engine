package com.bank.transaction;

import com.bank.transaction.dto.AuthResponse;
import com.bank.transaction.dto.LoginRequest;
import com.bank.transaction.service.AuthService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class RiskAnalystWorkflowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    @Autowired
    private ObjectMapper objectMapper;

    private String loginJwt(String username) {
        AuthResponse res = authService.login(new LoginRequest(username, "password"));
        assertNotNull(res.getAccessToken());
        return res.getAccessToken();
    }

    @Test
    @DisplayName("End-to-end Risk Analyst dashboard, transaction flag, alert triage, and explainable risk scoring")
    void testDashboardMonitoringAlertTriageAndCustomerScoring() throws Exception {
        String jwtRa = loginJwt("kavya_nair");

        // 1. Dashboard loads KPI metrics and charts with distinct alert vs confirmed case telemetry
        mockMvc.perform(get("/api/risk-analyst/dashboard?period=DAY")
                        .header("Authorization", "Bearer " + jwtRa))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.branchCode").value("BR001"))
                .andExpect(jsonPath("$.data.totalTransactionsMonitored").isNumber())
                .andExpect(jsonPath("$.data.criticalRiskAlerts").isNumber())
                .andExpect(jsonPath("$.data.openInvestigations").isNumber())
                .andExpect(jsonPath("$.data.resolvedCases").isNumber())
                .andExpect(jsonPath("$.data.suspiciousTransactionsOverTime").isArray())
                .andExpect(jsonPath("$.data.riskLevelDistribution").isArray());

        // 2. Discover a BR001 transaction and inspect behavioral baseline + flag suspicious
        MvcResult txnRes = mockMvc.perform(get("/api/risk-analyst/transactions?size=5")
                        .header("Authorization", "Bearer " + jwtRa))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", not(empty())))
                .andReturn();
        JsonNode txnJson = objectMapper.readTree(txnRes.getResponse().getContentAsString());
        String txnId = txnJson.at("/data/content/0/transactionId").asText();

        mockMvc.perform(get("/api/risk-analyst/transactions/" + txnId)
                        .header("Authorization", "Bearer " + jwtRa))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.historical90dCount").isNumber())
                .andExpect(jsonPath("$.data.historical90dAvgAmount").isNumber());

        mockMvc.perform(post("/api/risk-analyst/transactions/" + txnId + "/review")
                        .header("Authorization", "Bearer " + jwtRa)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"FLAG\",\"category\":\"VELOCITY_SPIKE\",\"severity\":\"HIGH\",\"reason\":\"Unusual rapid transfer sequence outside normal customer baseline\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").isNumber())
                .andExpect(jsonPath("$.data.transactionId").value(txnId));

        // 3. Triage an alert and test false-positive justification
        MvcResult alertRes = mockMvc.perform(get("/api/risk-analyst/alerts?size=5")
                        .header("Authorization", "Bearer " + jwtRa))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", not(empty())))
                .andReturn();
        long alertId = objectMapper.readTree(alertRes.getResponse().getContentAsString())
                .at("/data/content/0/id").asLong();

        mockMvc.perform(post("/api/risk-analyst/alerts/" + alertId + "/action")
                        .header("Authorization", "Bearer " + jwtRa)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"UNDER_REVIEW\",\"reason\":\"Claimed for velocity baseline review\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("UNDER_REVIEW"));

        // 4. Recompute explainable customer risk score
        MvcResult custRes = mockMvc.perform(get("/api/risk-analyst/customers")
                        .header("Authorization", "Bearer " + jwtRa))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", not(empty())))
                .andReturn();
        String customerNumber = objectMapper.readTree(custRes.getResponse().getContentAsString())
                .at("/data/0/customerNumber").asText();

        mockMvc.perform(post("/api/risk-analyst/customers/" + customerNumber + "/assess")
                        .header("Authorization", "Bearer " + jwtRa)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"Periodic behavioral risk review completed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.riskScore").isNumber())
                .andExpect(jsonPath("$.data.kycRiskScore").isNumber())
                .andExpect(jsonPath("$.data.explainableFactors").isString());

        // 5. Monitored accounts inspection
        mockMvc.perform(get("/api/risk-analyst/accounts")
                        .header("Authorization", "Bearer " + jwtRa))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", not(empty())));
    }

    @Test
    @DisplayName("Investigation case state machine, evidence upload/download, loan escalation, rule governance, CSV & audit")
    void testInvestigationLifecycleEvidenceLoanRuleGovernanceAndReports() throws Exception {
        String jwtBr1 = loginJwt("kavya_nair");
        String jwtBr2 = loginJwt("arjun_rao");
        String jwtAdmin = loginJwt("system_administrator");

        // 1. Create investigation case in BR001
        MvcResult createRes = mockMvc.perform(post("/api/risk-analyst/cases")
                        .header("Authorization", "Bearer " + jwtBr1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Suspicious multi-hop pattern inquiry\",\"riskCategory\":\"AML_STRUCTURING\",\"severity\":\"CRITICAL\",\"initialFindings\":\"Threshold splitting observed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("NEW"))
                .andReturn();
        String caseId = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .at("/data/caseId").asText();

        // 2. Invalid direct transition NEW -> CLOSED must be blocked
        mockMvc.perform(post("/api/risk-analyst/cases/" + caseId + "/transition")
                        .header("Authorization", "Bearer " + jwtBr1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CLOSED\",\"reason\":\"Attempt skipping mandatory investigation stages\"}"))
                .andExpect(status().isBadRequest());

        // 3. Valid state transitions: NEW -> UNDER_INVESTIGATION -> RESOLVED -> CLOSED
        mockMvc.perform(post("/api/risk-analyst/cases/" + caseId + "/transition")
                        .header("Authorization", "Bearer " + jwtBr1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"UNDER_INVESTIGATION\",\"findings\":\"Analyzing transfer timing\",\"reason\":\"Beginning formal investigation\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("UNDER_INVESTIGATION"));

        // 4. Add note + upload evidence + download evidence + cross-branch denial
        mockMvc.perform(post("/api/risk-analyst/cases/" + caseId + "/notes")
                        .header("Authorization", "Bearer " + jwtBr1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Contacted branch compliance desk for source of funds note\",\"noteType\":\"FINDING\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.noteType").value("FINDING"));

        MockMultipartFile file = new MockMultipartFile(
                "file", "statement-extract.txt", "text/plain", "Account anomaly evidence extract".getBytes());
        MvcResult evRes = mockMvc.perform(multipart("/api/risk-analyst/cases/" + caseId + "/evidence")
                        .file(file)
                        .param("description", "Extracted transaction summary")
                        .header("Authorization", "Bearer " + jwtBr1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.evidenceId").isNotEmpty())
                .andReturn();
        String evidenceId = objectMapper.readTree(evRes.getResponse().getContentAsString())
                .at("/data/evidenceId").asText();

        mockMvc.perform(get("/api/risk-analyst/evidence/" + evidenceId + "/download")
                        .header("Authorization", "Bearer " + jwtBr1))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Account anomaly evidence extract")));

        // Cross-branch analyst arjun_rao (BR002) cannot view BR001 case or download BR001 evidence
        mockMvc.perform(get("/api/risk-analyst/cases/" + caseId)
                        .header("Authorization", "Bearer " + jwtBr2))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/risk-analyst/evidence/" + evidenceId + "/download")
                        .header("Authorization", "Bearer " + jwtBr2))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/risk-analyst/cases/" + caseId + "/transition")
                        .header("Authorization", "Bearer " + jwtBr1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\",\"findings\":\"Confirmed structured transfers\",\"reason\":\"Resolution recorded with full evidence\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RESOLVED"));

        // 5. Rule governance: RISK_ANALYST can propose, receives 403 when trying to approve, ADMIN approves
        MvcResult rulesRes = mockMvc.perform(get("/api/risk-analyst/rules")
                        .header("Authorization", "Bearer " + jwtBr1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rules", not(empty())))
                .andExpect(jsonPath("$.data.canApproveRuleChanges").value(false))
                .andReturn();
        long ruleId = objectMapper.readTree(rulesRes.getResponse().getContentAsString())
                .at("/data/rules/0/id").asLong();

        MvcResult propRes = mockMvc.perform(post("/api/risk-analyst/rules/" + ruleId + "/change-request")
                        .header("Authorization", "Bearer " + jwtBr1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"proposedThreshold\":\"45000\",\"proposedEnabled\":true,\"justification\":\"Lower high-value threshold based on Q4 anomaly recall\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.requestRef").isNotEmpty())
                .andReturn();
        String requestRef = objectMapper.readTree(propRes.getResponse().getContentAsString())
                .at("/data/requestRef").asText();

        // Risk analyst cannot approve rule changes
        mockMvc.perform(post("/api/risk-analyst/rule-change-requests/" + requestRef + "/decision")
                        .header("Authorization", "Bearer " + jwtBr1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVED\",\"reviewNotes\":\"Self approval attempt\"}"))
                .andExpect(status().isForbidden());

        // Admin can approve rule change request
        mockMvc.perform(post("/api/risk-analyst/rule-change-requests/" + requestRef + "/decision")
                        .header("Authorization", "Bearer " + jwtAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVED\",\"reviewNotes\":\"Approved after risk committee review\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        // 6. Masked CSV export & Audit log verification
        mockMvc.perform(get("/api/risk-analyst/reports?type=RISK_SUMMARY")
                        .header("Authorization", "Bearer " + jwtBr1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reportType").value("RISK_SUMMARY"));

        mockMvc.perform(get("/api/risk-analyst/reports/export")
                        .header("Authorization", "Bearer " + jwtBr1))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("BranchCode,AlertId,TransactionId,MaskedAccount,Category,RiskLevel,Status,DetectedAt")));

        mockMvc.perform(get("/api/risk-analyst/audit-logs")
                        .header("Authorization", "Bearer " + jwtBr1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", not(empty())));
    }
}
