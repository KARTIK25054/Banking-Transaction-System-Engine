package com.bank.transaction.controller;

import com.bank.transaction.dto.ApiResponse;
import com.bank.transaction.dto.branch.BranchRequests;
import com.bank.transaction.dto.risk.RiskWorkflowRequests;
import com.bank.transaction.service.RiskAssessmentService;
import com.bank.transaction.service.RiskInvestigationService;
import com.bank.transaction.service.RiskReportService;
import com.bank.transaction.service.RiskRuleService;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/risk-analyst")
public class RiskCaseController {

    private final RiskInvestigationService investigationService;
    private final RiskAssessmentService assessmentService;
    private final RiskRuleService ruleService;
    private final RiskReportService reportService;

    public RiskCaseController(RiskInvestigationService investigationService,
                              RiskAssessmentService assessmentService,
                              RiskRuleService ruleService,
                              RiskReportService reportService) {
        this.investigationService = investigationService;
        this.assessmentService = assessmentService;
        this.ruleService = ruleService;
        this.reportService = reportService;
    }

    @GetMapping("/cases")
    @PreAuthorize("hasAuthority('RISK_CASE_VIEW')")
    public ResponseEntity<ApiResponse<Page<Map<String, Object>>>> searchCases(
            @RequestParam(required = false) String branchCode,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String severity,
            @RequestParam(defaultValue = "false") boolean mineOnly,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Risk investigations loaded",
                investigationService.searchCases(authentication.getName(), branchCode, status, severity, mineOnly, q, page, size)));
    }

    @PostMapping("/cases")
    @PreAuthorize("hasAuthority('RISK_CASE_CREATE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createCase(
            @Valid @RequestBody RiskWorkflowRequests.CreateCaseRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Investigation case created",
                investigationService.createCase(authentication.getName(), request)));
    }

    @GetMapping("/cases/{caseId}")
    @PreAuthorize("hasAuthority('RISK_CASE_VIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getCaseWorkspace(
            @PathVariable String caseId,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Investigation case workspace loaded",
                investigationService.getCaseWorkspace(authentication.getName(), caseId)));
    }

    @PostMapping("/cases/{caseId}/transition")
    @PreAuthorize("hasAnyAuthority('RISK_CASE_UPDATE','RISK_CASE_ASSIGN','RISK_CASE_ESCALATE','RISK_CASE_CLOSE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> transitionCase(
            @PathVariable String caseId,
            @Valid @RequestBody RiskWorkflowRequests.CaseTransitionRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Investigation status transitioned",
                investigationService.transitionCase(authentication.getName(), caseId, request)));
    }

    @PostMapping("/cases/{caseId}/notes")
    @PreAuthorize("hasAuthority('RISK_CASE_NOTE_ADD')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addCaseNote(
            @PathVariable String caseId,
            @Valid @RequestBody RiskWorkflowRequests.CaseNoteRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Case note appended",
                investigationService.addNote(authentication.getName(), caseId, request)));
    }

    @PostMapping(value = "/cases/{caseId}/evidence", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('RISK_CASE_EVIDENCE_UPLOAD')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> uploadEvidence(
            @PathVariable String caseId,
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false, defaultValue = "Investigation evidence document") String description,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Evidence artifact stored securely",
                investigationService.uploadEvidence(authentication.getName(), caseId, file, description)));
    }

    @GetMapping("/evidence/{evidenceId}/download")
    @PreAuthorize("hasAuthority('RISK_CASE_VIEW')")
    public ResponseEntity<Resource> downloadEvidence(
            @PathVariable String evidenceId,
            Authentication authentication) {
        Map<String, Object> loaded = investigationService.loadEvidenceResource(authentication.getName(), evidenceId);
        Resource res = (Resource) loaded.get("resource");
        String fileName = String.valueOf(loaded.get("fileName"));
        String contentType = String.valueOf(loaded.get("contentType"));
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(contentType);
        } catch (Exception e) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .body(res);
    }

    @GetMapping("/loans")
    @PreAuthorize("hasAnyAuthority('RISK_LOAN_VIEW','RISK_LOAN_ASSESS')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> analyzeLoanRisks(
            @RequestParam(required = false) String branchCode,
            @RequestParam(required = false) String filterRisk,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Loan risk analysis completed",
                assessmentService.analyzeLoanRisks(authentication.getName(), branchCode, filterRisk)));
    }

    @PostMapping("/loans/{loanId}/escalate")
    @PreAuthorize("hasAuthority('RISK_LOAN_ESCALATE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> escalateLoanRisk(
            @PathVariable String loanId,
            @Valid @RequestBody BranchRequests.ReasonNoteRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Suspicious loan escalated to credit underwriting & branch management",
                assessmentService.escalateSuspiciousLoan(authentication.getName(), loanId, request)));
    }

    @GetMapping("/rules")
    @PreAuthorize("hasAuthority('RISK_RULE_VIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> listRulesAndProposals(
            @RequestParam(required = false) String branchCode,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Risk detection rules & change requests loaded",
                ruleService.listRulesAndRequests(authentication.getName(), branchCode)));
    }

    @PostMapping("/rules/{ruleId}/change-request")
    @PreAuthorize("hasAuthority('RISK_RULE_CHANGE_REQUEST')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> proposeRuleChange(
            @PathVariable Long ruleId,
            @Valid @RequestBody RiskWorkflowRequests.RuleChangeProposalRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Rule change proposal submitted for Risk Lead / Admin approval",
                ruleService.submitRuleChangeRequest(authentication.getName(), ruleId, request)));
    }

    @PostMapping("/rule-change-requests/{requestRef}/decision")
    @PreAuthorize("hasAuthority('RISK_RULE_CHANGE_APPROVE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> decideRuleChangeRequest(
            @PathVariable String requestRef,
            @Valid @RequestBody RiskWorkflowRequests.RuleChangeDecisionRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Rule change governance decision recorded",
                ruleService.decideRuleChangeRequest(authentication.getName(), requestRef, request)));
    }

    @GetMapping("/reports")
    @PreAuthorize("hasAuthority('RISK_REPORT_VIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getRiskReport(
            @RequestParam(required = false) String branchCode,
            @RequestParam(defaultValue = "RISK_SUMMARY") String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Risk analytics report generated",
                reportService.generateReport(authentication.getName(), branchCode, type, fromDate, toDate)));
    }

    @GetMapping("/reports/export")
    @PreAuthorize("hasAuthority('RISK_REPORT_EXPORT')")
    public ResponseEntity<byte[]> exportMaskedRiskCsv(
            @RequestParam(required = false) String branchCode,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            Authentication authentication) {
        String csv = reportService.exportMaskedCsv(authentication.getName(), branchCode, fromDate, toDate);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"risk-monitoring-report.csv\"")
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }
}
