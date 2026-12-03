package com.bank.transaction.controller;

import com.bank.transaction.dto.ApiResponse;
import com.bank.transaction.dto.branch.BranchApprovalDto;
import com.bank.transaction.dto.branch.BranchRequests;
import com.bank.transaction.service.ApprovalService;
import com.bank.transaction.service.BranchManagerService;
import com.bank.transaction.service.BranchReportService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/branch-manager")
public class BranchOversightController {

    private final BranchManagerService managerService;
    private final ApprovalService approvalService;
    private final BranchReportService reportService;

    public BranchOversightController(BranchManagerService managerService,
                                     ApprovalService approvalService,
                                     BranchReportService reportService) {
        this.managerService = managerService;
        this.approvalService = approvalService;
        this.reportService = reportService;
    }

    @GetMapping("/transactions")
    @PreAuthorize("hasAuthority('BRANCH_TRANSACTION_VIEW')")
    public ResponseEntity<ApiResponse<Page<Map<String, Object>>>> searchTransactions(
            @RequestParam(required = false) String branchCode,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean highValueOnly,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Branch transactions loaded",
                managerService.searchBranchTransactions(authentication.getName(), branchCode, type, status, highValueOnly, q, page, size)));
    }

    @GetMapping("/transactions/{transactionId}")
    @PreAuthorize("hasAuthority('BRANCH_TRANSACTION_VIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getTransactionDetail(
            @PathVariable String transactionId,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Transaction receipt and audit trail loaded",
                managerService.getTransactionReceiptAndAudit(authentication.getName(), transactionId)));
    }

    @PostMapping("/transactions/{transactionId}/escalate")
    @PreAuthorize("hasAuthority('BRANCH_FRAUD_ALERT_ESCALATE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> escalateTransaction(
            @PathVariable String transactionId,
            @Valid @RequestBody BranchRequests.FraudEscalateRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Suspicious transaction escalated to Fraud Investigation HQ",
                managerService.escalateTransactionToFraud(authentication.getName(), transactionId, request)));
    }

    @GetMapping("/cash")
    @PreAuthorize("hasAuthority('BRANCH_CASH_POSITION_VIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getCashOperations(
            @RequestParam(required = false) String branchCode,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Branch cash drawers and reconciliations loaded",
                managerService.getCashOperationsOverview(authentication.getName(), branchCode)));
    }

    @PostMapping("/cash/reconciliations/{reconciliationId}/review")
    @PreAuthorize("hasAuthority('BRANCH_CASH_RECONCILIATION_REVIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reviewCashReconciliation(
            @PathVariable String reconciliationId,
            @Valid @RequestBody BranchRequests.ApprovalDecisionRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Cash reconciliation review recorded",
                managerService.reviewCashReconciliation(authentication.getName(), reconciliationId, request)));
    }

    @GetMapping("/loans")
    @PreAuthorize("hasAuthority('BRANCH_LOAN_VIEW')")
    public ResponseEntity<ApiResponse<Page<Map<String, Object>>>> searchLoans(
            @RequestParam(required = false) String branchCode,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Branch loan portfolio loaded",
                managerService.searchBranchLoans(authentication.getName(), branchCode, status, category, q, page, size)));
    }

    @PostMapping("/loans/{loanId}/decision")
    @PreAuthorize("hasAuthority('BRANCH_LOAN_REVIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> decideLoan(
            @PathVariable String loanId,
            @Valid @RequestBody BranchRequests.ApprovalDecisionRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Branch loan decision recorded",
                managerService.decideBranchLoan(authentication.getName(), loanId, request)));
    }

    @GetMapping("/approvals")
    @PreAuthorize("hasAuthority('APPROVAL_MANAGE')")
    public ResponseEntity<ApiResponse<List<BranchApprovalDto>>> listApprovals(
            @RequestParam(required = false) String branchCode,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String type,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Unified branch approval queue loaded",
                approvalService.listUnifiedApprovals(authentication.getName(), branchCode, status, type)));
    }

    @PostMapping("/approvals")
    @PreAuthorize("hasAuthority('BRANCH_OPERATIONS_MANAGE')")
    public ResponseEntity<ApiResponse<BranchApprovalDto>> createApprovalRequest(
            @Valid @RequestBody BranchRequests.CreateApprovalRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Approval request submitted",
                approvalService.createBranchApprovalRequest(authentication.getName(), request)));
    }

    @PostMapping("/approvals/{sourceQueue}/{approvalRef}/decision")
    @PreAuthorize("hasAuthority('APPROVAL_MANAGE')")
    public ResponseEntity<ApiResponse<BranchApprovalDto>> decideApproval(
            @PathVariable String sourceQueue,
            @PathVariable String approvalRef,
            @Valid @RequestBody BranchRequests.ApprovalDecisionRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Approval workflow updated",
                approvalService.decideApproval(authentication.getName(), sourceQueue, approvalRef, request)));
    }

    @GetMapping("/risk")
    @PreAuthorize("hasAuthority('BRANCH_RISK_VIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getRiskOverview(
            @RequestParam(required = false) String branchCode,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Branch risk & fraud overview loaded",
                managerService.getRiskAndFraudOverview(authentication.getName(), branchCode)));
    }

    @PostMapping("/fraud-alerts/{alertId}/escalate")
    @PreAuthorize("hasAuthority('BRANCH_FRAUD_ALERT_ESCALATE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> escalateFraudAlert(
            @PathVariable Long alertId,
            @Valid @RequestBody BranchRequests.FraudEscalateRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Fraud alert acknowledged/escalated without altering evidence",
                managerService.acknowledgeOrEscalateFraudAlert(authentication.getName(), alertId, request)));
    }

    @GetMapping("/service")
    @PreAuthorize("hasAuthority('BRANCH_COMPLAINT_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getCustomerServiceOverview(
            @RequestParam(required = false) String branchCode,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Customer service & complaint queue loaded",
                managerService.getCustomerServiceOverview(authentication.getName(), branchCode)));
    }

    @PutMapping("/complaints/{complaintId}")
    @PreAuthorize("hasAuthority('BRANCH_COMPLAINT_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateComplaint(
            @PathVariable String complaintId,
            @Valid @RequestBody BranchRequests.ReasonNoteRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Complaint status updated",
                managerService.resolveOrEscalateComplaint(authentication.getName(), complaintId, request)));
    }

    @GetMapping("/reports")
    @PreAuthorize("hasAuthority('BRANCH_REPORT_VIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getReport(
            @RequestParam(required = false) String branchCode,
            @RequestParam(defaultValue = "DAILY_BRANCH") String reportType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Branch report generated",
                reportService.generateReport(authentication.getName(), branchCode, reportType, fromDate, toDate)));
    }

    @GetMapping("/reports/export/csv")
    @PreAuthorize("hasAuthority('BRANCH_REPORT_EXPORT')")
    public ResponseEntity<String> exportReportCsv(
            @RequestParam(required = false) String branchCode,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            Authentication authentication) {
        String csv = reportService.exportCsv(authentication.getName(), branchCode, fromDate, toDate);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=branch-report.csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(csv);
    }
}
