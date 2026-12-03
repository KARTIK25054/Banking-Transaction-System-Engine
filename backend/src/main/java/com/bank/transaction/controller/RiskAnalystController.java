package com.bank.transaction.controller;

import com.bank.transaction.dto.ApiResponse;
import com.bank.transaction.dto.branch.BranchSummaryDto;
import com.bank.transaction.dto.risk.RiskAnalystProfileDto;
import com.bank.transaction.dto.risk.RiskDashboardResponse;
import com.bank.transaction.dto.risk.RiskPhase2Dtos;
import com.bank.transaction.dto.risk.RiskWorkflowRequests;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.AccountRepository;
import com.bank.transaction.repository.BranchApprovalRequestRepository;
import com.bank.transaction.repository.RiskAuditLogRepository;
import com.bank.transaction.service.BranchAnalyticsService;
import com.bank.transaction.service.RiskAccessService;
import com.bank.transaction.service.RiskAssessmentService;
import com.bank.transaction.service.RiskDashboardService;
import com.bank.transaction.service.RiskMonitoringService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/risk-analyst")
public class RiskAnalystController {

    private final RiskAccessService accessService;
    private final BranchAnalyticsService branchAnalyticsService;
    private final RiskAuditLogRepository auditLogRepository;
    private final AccountRepository accountRepository;
    private final BranchApprovalRequestRepository approvalRequestRepository;
    private final RiskDashboardService riskDashboardService;
    private final RiskMonitoringService riskMonitoringService;
    private final RiskAssessmentService riskAssessmentService;

    public RiskAnalystController(RiskAccessService accessService,
                                 BranchAnalyticsService branchAnalyticsService,
                                 RiskAuditLogRepository auditLogRepository,
                                 AccountRepository accountRepository,
                                 BranchApprovalRequestRepository approvalRequestRepository,
                                 RiskDashboardService riskDashboardService,
                                 RiskMonitoringService riskMonitoringService,
                                 RiskAssessmentService riskAssessmentService) {
        this.accessService = accessService;
        this.branchAnalyticsService = branchAnalyticsService;
        this.auditLogRepository = auditLogRepository;
        this.accountRepository = accountRepository;
        this.approvalRequestRepository = approvalRequestRepository;
        this.riskDashboardService = riskDashboardService;
        this.riskMonitoringService = riskMonitoringService;
        this.riskAssessmentService = riskAssessmentService;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAuthority('RISK_DASHBOARD_VIEW')")
    public ResponseEntity<ApiResponse<RiskDashboardResponse>> getDashboard(
            @RequestParam(required = false) String branchCode,
            @RequestParam(defaultValue = "DAILY") String period,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Risk analyst dashboard loaded",
                riskDashboardService.getDashboard(authentication.getName(), branchCode, period)));
    }

    @GetMapping("/transactions")
    @PreAuthorize("hasAuthority('RISK_TRANSACTION_MONITOR')")
    public ResponseEntity<ApiResponse<Page<Map<String, Object>>>> getMonitoredTransactions(
            @RequestParam(required = false) String branchCode,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String riskLevel,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Monitored transactions loaded",
                riskMonitoringService.searchMonitoredTransactions(authentication.getName(), branchCode,
                        type, status, riskLevel, minAmount, q, page, size)));
    }

    @GetMapping("/transactions/{transactionId}")
    @PreAuthorize("hasAuthority('RISK_TRANSACTION_MONITOR')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getTransactionBehaviorDetail(
            @PathVariable String transactionId,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Transaction risk detail loaded",
                riskMonitoringService.getTransactionDetailWithBehavior(authentication.getName(), transactionId)));
    }

    @PostMapping("/transactions/{transactionId}/review")
    @PreAuthorize("hasAuthority('RISK_TRANSACTION_FLAG')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reviewOrFlagTransaction(
            @PathVariable String transactionId,
            @Valid @RequestBody RiskWorkflowRequests.TransactionReviewRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Transaction review recorded",
                riskMonitoringService.flagOrReviewTransaction(authentication.getName(), transactionId, request)));
    }

    @GetMapping("/alerts")
    @PreAuthorize("hasAuthority('RISK_ALERT_VIEW')")
    public ResponseEntity<ApiResponse<Page<Map<String, Object>>>> getRiskAlerts(
            @RequestParam(required = false) String branchCode,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Fraud and risk alerts loaded",
                riskMonitoringService.searchBranchAlerts(authentication.getName(), branchCode, status, level, q, page, size)));
    }

    @PostMapping("/alerts/{alertId}/action")
    @PreAuthorize("hasAnyAuthority('RISK_FRAUD_ALERT_UPDATE','RISK_FRAUD_ALERT_ASSIGN','RISK_FRAUD_ALERT_ESCALATE','RISK_FALSE_POSITIVE_MARK')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> handleAlertAction(
            @PathVariable Long alertId,
            @Valid @RequestBody RiskWorkflowRequests.AlertActionRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Alert workflow updated",
                riskMonitoringService.updateOrEscalateAlert(authentication.getName(), alertId, request)));
    }

    @GetMapping("/accounts")
    @PreAuthorize("hasAuthority('RISK_ACCOUNT_MONITOR')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listMonitoredAccounts(
            @RequestParam(required = false) String branchCode,
            @RequestParam(required = false) String filter,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Monitored accounts loaded",
                riskMonitoringService.listMonitoredAccounts(authentication.getName(), branchCode, filter)));
    }

    @GetMapping("/customers")
    @PreAuthorize("hasAuthority('RISK_CUSTOMER_ASSESS')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listCustomerRiskProfiles(
            @RequestParam(required = false) String branchCode,
            @RequestParam(required = false) String riskLevel,
            @RequestParam(required = false) String q,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Customer risk profiles loaded",
                riskAssessmentService.listCustomerRiskProfiles(authentication.getName(), branchCode, riskLevel, q)));
    }

    @PostMapping("/customers/{customerNumber}/assess")
    @PreAuthorize("hasAuthority('RISK_CUSTOMER_ASSESS')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> recomputeCustomerRiskScore(
            @PathVariable String customerNumber,
            @RequestBody(required = false) Map<String, String> body,
            Authentication authentication) {
        String remark = body != null ? body.get("remark") : null;
        return ResponseEntity.ok(ApiResponse.ok("Explainable customer risk score evaluated",
                riskAssessmentService.evaluateAndSaveCustomerRisk(authentication.getName(), customerNumber, remark)));
    }

    @GetMapping("/profile")
    @PreAuthorize("hasAuthority('RISK_DASHBOARD_VIEW')")
    public ResponseEntity<ApiResponse<RiskAnalystProfileDto>> getProfile(Authentication authentication) {
        String username = authentication.getName();
        User user = accessService.getUser(username);
        RiskAnalystProfile profile = accessService.requireAnalystProfile(username);
        Branch branch = profile.getBranch();

        RiskAnalystProfileDto dto = new RiskAnalystProfileDto();
        dto.setUsername(user.getUsername());
        dto.setEmail(user.getEmail());
        dto.setEmployeeId(profile.getEmployeeId());
        dto.setAnalystId(profile.getAnalystId());
        dto.setBranchCode(branch.getBranchCode());
        dto.setBranchName(branch.getBranchName());
        dto.setDepartment(profile.getDepartment());
        dto.setCrossBranchScope(accessService.isCrossBranchAuthorized(username));
        dto.setEmploymentStatus(profile.getEmploymentStatus());
        dto.setShiftStatus(profile.getShiftStatus());
        dto.setRoles(user.getRoles().stream().map(r -> r.getName().name()).sorted().collect(Collectors.toList()));
        dto.setPermissions(user.getRoles().stream()
                .flatMap(r -> r.getPermissions().stream())
                .map(Permission::getName)
                .distinct()
                .sorted()
                .collect(Collectors.toList()));

        return ResponseEntity.ok(ApiResponse.ok("Risk Analyst profile loaded", dto));
    }

    @GetMapping("/scope")
    @PreAuthorize("hasAuthority('RISK_DASHBOARD_VIEW')")
    public ResponseEntity<ApiResponse<List<BranchSummaryDto>>> getAuthorizedScope(
            @RequestParam(required = false) String branchCode,
            Authentication authentication) {
        if (branchCode != null && !branchCode.isBlank()) {
            Branch single = accessService.resolveAuthorizedBranch(authentication.getName(), branchCode);
            return ResponseEntity.ok(ApiResponse.ok("Authorized branch scope verified",
                    List.of(branchAnalyticsService.toBranchSummary(single))));
        }
        List<BranchSummaryDto> list = accessService.listAuthorizedBranches(authentication.getName()).stream()
                .map(branchAnalyticsService::toBranchSummary)
                .collect(Collectors.toList());
        return ResponseEntity.ok(ApiResponse.ok("Authorized branches listed", list));
    }

    @PostMapping("/accounts/{accountNumber}/restriction-request")
    @PreAuthorize("hasAuthority('RISK_ACCOUNT_RESTRICTION_REQUEST')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> recommendAccountRestriction(
            @PathVariable String accountNumber,
            @Valid @RequestBody RiskPhase2Dtos.RestrictionRecommendationRequest request,
            Authentication authentication) {
        String username = authentication.getName();
        User actor = accessService.getUser(username);
        Account acc = accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new InvalidTransactionException("Account not found: " + accountNumber));
        accessService.assertBranchAccess(username, acc.getBranch());

        String actionType = "LIMIT_REDUCTION".equalsIgnoreCase(request.getActionType())
                ? "ACCOUNT_LIMIT_REDUCTION" : "ACCOUNT_FREEZE";

        BranchApprovalRequest req = new BranchApprovalRequest();
        req.setApprovalRef("RSK-APR-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
        req.setBranch(acc.getBranch());
        req.setRequestType(actionType);
        req.setTargetEntityType("ACCOUNT");
        req.setTargetEntityRef(accountNumber);
        req.setCustomerNumber(acc.getCustomer() != null ? acc.getCustomer().getCustomerNumber() : null);
        req.setAccountNumber(accountNumber);
        req.setAmount(acc.getBalance());
        req.setRiskLevel(request.getRiskLevel() != null ? request.getRiskLevel().toUpperCase() : "HIGH");
        req.setStatus("PENDING");
        req.setInitiatedBy(username);
        req.setSubmittedNotes("[Risk Recommendation] " + request.getReason().trim());
        approvalRequestRepository.save(req);

        accessService.recordAudit(acc.getBranch(), actor, "ACCOUNT_RESTRICTION_RECOMMENDED",
                "ACCOUNT", accessService.maskAccountNumber(accountNumber), "PENDING_APPROVAL",
                request.getReason(), "ApprovalRef=" + req.getApprovalRef() + ", Type=" + actionType);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("approvalRef", req.getApprovalRef());
        out.put("maskedAccountNumber", accessService.maskAccountNumber(accountNumber));
        out.put("requestType", req.getRequestType());
        out.put("status", req.getStatus());
        return ResponseEntity.ok(ApiResponse.ok("Account restriction recommendation queued for Maker-Checker approval", out));
    }

    @GetMapping("/audit-logs")
    @PreAuthorize("hasAuthority('RISK_AUDIT_VIEW')")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<Page<RiskPhase2Dtos.RiskAuditLogDto>>> getRiskAuditLogs(
            @RequestParam(required = false) String branchCode,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {
        Branch branch = accessService.resolveAuthorizedBranch(authentication.getName(), branchCode);
        Page<RiskPhase2Dtos.RiskAuditLogDto> logs = auditLogRepository
                .findByBranchIdOrderByCreatedAtDesc(branch.getId(), PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size))))
                .map(entry -> {
                    RiskPhase2Dtos.RiskAuditLogDto dto = new RiskPhase2Dtos.RiskAuditLogDto();
                    dto.setAuditId(entry.getAuditId());
                    dto.setBranchCode(branch.getBranchCode());
                    dto.setActorUsername(entry.getActorUsername());
                    dto.setActorRole(entry.getActorRole());
                    dto.setActionType(entry.getActionType());
                    dto.setEntityType(entry.getEntityType());
                    dto.setEntityRef(entry.getEntityRef());
                    dto.setOutcome(entry.getOutcome());
                    dto.setReason(entry.getReason());
                    dto.setDetails(entry.getDetails());
                    dto.setCreatedAt(entry.getCreatedAt());
                    return dto;
                });
        return ResponseEntity.ok(ApiResponse.ok("Risk audit logs fetched", logs));
    }
}
