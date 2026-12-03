package com.bank.transaction.controller;

import com.bank.transaction.dto.ApiResponse;
import com.bank.transaction.dto.branch.*;
import com.bank.transaction.model.Branch;
import com.bank.transaction.model.BranchAuditLog;
import com.bank.transaction.model.BranchManagerProfile;
import com.bank.transaction.model.User;
import com.bank.transaction.repository.BranchAuditLogRepository;
import com.bank.transaction.service.BranchAccessService;
import com.bank.transaction.service.BranchAnalyticsService;
import com.bank.transaction.service.BranchManagerService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/branch-manager")
public class BranchManagerController {

    private final BranchAccessService accessService;
    private final BranchAnalyticsService analyticsService;
    private final BranchManagerService managerService;
    private final BranchAuditLogRepository auditLogRepository;

    public BranchManagerController(BranchAccessService accessService,
                                   BranchAnalyticsService analyticsService,
                                   BranchManagerService managerService,
                                   BranchAuditLogRepository auditLogRepository) {
        this.accessService = accessService;
        this.analyticsService = analyticsService;
        this.managerService = managerService;
        this.auditLogRepository = auditLogRepository;
    }

    @GetMapping("/profile")
    @PreAuthorize("hasAuthority('BRANCH_DASHBOARD_VIEW')")
    public ResponseEntity<ApiResponse<BranchManagerProfileDto>> getProfile(Authentication authentication) {
        String username = authentication.getName();
        User user = accessService.getUser(username);
        BranchManagerProfile profile = accessService.requireManagerProfile(username);
        return ResponseEntity.ok(ApiResponse.ok("Branch Manager profile loaded",
                analyticsService.toManagerProfileDto(user, profile, profile.getBranch())));
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAuthority('BRANCH_DASHBOARD_VIEW')")
    public ResponseEntity<ApiResponse<BranchDashboardResponse>> getDashboard(
            @RequestParam(required = false) String branchCode,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Branch Manager dashboard loaded",
                analyticsService.getDashboard(authentication.getName(), branchCode)));
    }

    @GetMapping("/branch")
    @PreAuthorize("hasAuthority('BRANCH_DETAILS_VIEW')")
    public ResponseEntity<ApiResponse<BranchSummaryDto>> getBranchDetails(
            @RequestParam(required = false) String branchCode,
            Authentication authentication) {
        Branch branch = accessService.resolveAuthorizedBranch(authentication.getName(), branchCode);
        return ResponseEntity.ok(ApiResponse.ok("Authorized branch details fetched",
                analyticsService.toBranchSummary(branch)));
    }

    @PutMapping("/branch")
    @PreAuthorize("hasAuthority('BRANCH_DETAILS_UPDATE')")
    public ResponseEntity<ApiResponse<BranchSummaryDto>> updateBranchDetails(
            @RequestParam(required = false) String branchCode,
            @Valid @RequestBody BranchRequests.BranchConfigUpdateRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Branch operational configuration updated",
                managerService.updateBranchConfig(authentication.getName(), branchCode, request)));
    }

    @GetMapping("/branches")
    @PreAuthorize("hasAuthority('BRANCH_DETAILS_VIEW')")
    public ResponseEntity<ApiResponse<List<BranchSummaryDto>>> listAuthorizedBranches(Authentication authentication) {
        List<BranchSummaryDto> list = accessService.listAuthorizedBranches(authentication.getName()).stream()
                .map(analyticsService::toBranchSummary)
                .collect(Collectors.toList());
        return ResponseEntity.ok(ApiResponse.ok("Authorized branches listed", list));
    }

    @GetMapping("/employees")
    @PreAuthorize("hasAuthority('BRANCH_EMPLOYEE_VIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getEmployees(
            @RequestParam(required = false) String branchCode,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Branch employees loaded",
                managerService.getEmployeesOverview(authentication.getName(), branchCode, role, status)));
    }

    @PostMapping("/employees/assign")
    @PreAuthorize("hasAuthority('BRANCH_EMPLOYEE_ASSIGN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> assignTask(
            @Valid @RequestBody BranchRequests.EmployeeAssignRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Task assigned to branch employee",
                managerService.assignEmployeeTask(authentication.getName(), request)));
    }

    @PostMapping("/employees/{targetUsername}/suspension-request")
    @PreAuthorize("hasAuthority('BRANCH_EMPLOYEE_SUSPEND_REQUEST')")
    public ResponseEntity<ApiResponse<BranchApprovalDto>> requestSuspension(
            @PathVariable String targetUsername,
            @Valid @RequestBody BranchRequests.SuspensionRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Employee suspension/access revocation request submitted for HQ review",
                managerService.requestEmployeeSuspension(authentication.getName(), targetUsername, request)));
    }

    @GetMapping("/customers")
    @PreAuthorize("hasAuthority('BRANCH_CUSTOMER_VIEW')")
    public ResponseEntity<ApiResponse<Page<Map<String, Object>>>> searchCustomers(
            @RequestParam(required = false) String branchCode,
            @RequestParam(required = false) String kycStatus,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Branch customers fetched",
                managerService.searchBranchCustomers(authentication.getName(), branchCode, kycStatus, q, page, size)));
    }

    @PutMapping("/customers/{customerNumber}/kyc")
    @PreAuthorize("hasAuthority('BRANCH_KYC_REVIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reviewKyc(
            @PathVariable String customerNumber,
            @Valid @RequestBody BranchRequests.ReasonNoteRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Customer KYC status updated",
                managerService.reviewCustomerKyc(authentication.getName(), customerNumber, request)));
    }

    @GetMapping("/accounts")
    @PreAuthorize("hasAuthority('BRANCH_ACCOUNT_VIEW')")
    public ResponseEntity<ApiResponse<Page<Map<String, Object>>>> searchAccounts(
            @RequestParam(required = false) String branchCode,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Branch accounts fetched",
                managerService.searchBranchAccounts(authentication.getName(), branchCode, status, q, page, size)));
    }

    @GetMapping("/accounts/{accountNumber}")
    @PreAuthorize("hasAuthority('BRANCH_ACCOUNT_VIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getAccountDetail(
            @PathVariable String accountNumber,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Account oversight detail loaded",
                managerService.getAccountOversightDetail(authentication.getName(), accountNumber)));
    }

    @PostMapping("/accounts/{accountNumber}/control-request")
    @PreAuthorize("hasAuthority('BRANCH_OPERATIONS_MANAGE')")
    public ResponseEntity<ApiResponse<BranchApprovalDto>> submitAccountControlRequest(
            @PathVariable String accountNumber,
            @Valid @RequestBody BranchRequests.ReasonNoteRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Account control approval request created",
                managerService.requestAccountControlAction(authentication.getName(), accountNumber, request)));
    }

    @GetMapping("/audit-logs")
    @PreAuthorize("hasAuthority('BRANCH_AUDIT_VIEW')")
    public ResponseEntity<ApiResponse<Page<BranchAuditLogDto>>> getBranchAuditLogs(
            @RequestParam(required = false) String branchCode,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            Authentication authentication) {
        Branch branch = accessService.resolveAuthorizedBranch(authentication.getName(), branchCode);
        Page<BranchAuditLogDto> logs = auditLogRepository
                .findByBranchIdOrderByCreatedAtDesc(branch.getId(), PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size))))
                .map(this::toAuditDto);
        return ResponseEntity.ok(ApiResponse.ok("Branch audit logs fetched", logs));
    }

    @GetMapping("/compliance")
    @PreAuthorize("hasAuthority('BRANCH_COMPLIANCE_VIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getComplianceOverview(
            @RequestParam(required = false) String branchCode,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Branch compliance overview loaded",
                managerService.getComplianceOverview(authentication.getName(), branchCode)));
    }

    private BranchAuditLogDto toAuditDto(BranchAuditLog entry) {
        BranchAuditLogDto dto = new BranchAuditLogDto();
        dto.setAuditId(entry.getAuditId());
        dto.setBranchCode(entry.getBranch() != null ? entry.getBranch().getBranchCode() : null);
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
    }
}
