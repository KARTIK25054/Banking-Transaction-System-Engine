package com.bank.transaction.controller;

import com.bank.transaction.dto.ApiResponse;
import com.bank.transaction.dto.sysadmin.SystemAdminWorkflowDtos.*;
import com.bank.transaction.model.*;
import com.bank.transaction.service.*;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/system-admin")
public class SystemOpsController {

    private final SystemDashboardAndMonitoringService dashboardService;
    private final BranchAdministrationService branchService;
    private final SystemConfigurationService configService;
    private final SystemSecurityAndOpsService securityOpsService;

    public SystemOpsController(SystemDashboardAndMonitoringService dashboardService,
                               BranchAdministrationService branchService,
                               SystemConfigurationService configService,
                               SystemSecurityAndOpsService securityOpsService) {
        this.dashboardService = dashboardService;
        this.branchService = branchService;
        this.configService = configService;
        this.securityOpsService = securityOpsService;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAuthority('SYSTEM_DASHBOARD_VIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getDashboard() {
        return ResponseEntity.ok(ApiResponse.ok("System Administrator dashboard loaded", dashboardService.getDashboard()));
    }

    @GetMapping("/monitoring")
    @PreAuthorize("hasAnyAuthority('SYSTEM_MONITORING_VIEW','SYSTEM_HEALTH_VIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMonitoringSnapshot() {
        return ResponseEntity.ok(ApiResponse.ok("Live system health & monitoring snapshot loaded",
                dashboardService.getMonitoringSnapshot()));
    }

    @GetMapping("/reports")
    @PreAuthorize("hasAuthority('SYSTEM_ANALYTICS_VIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSystemReport(
            @RequestParam(defaultValue = "SYSTEM_USAGE") String type) {
        return ResponseEntity.ok(ApiResponse.ok("System report generated", dashboardService.generateReport(type)));
    }

    @GetMapping("/branches")
    @PreAuthorize("hasAuthority('SYSTEM_BRANCH_VIEW')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listBranches() {
        return ResponseEntity.ok(ApiResponse.ok("Branches loaded", branchService.listBranchesTechnicalView()));
    }

    @PostMapping("/branches")
    @PreAuthorize("hasAuthority('SYSTEM_BRANCH_CREATE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createBranch(
            @Valid @RequestBody BranchAdminRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Branch provisioned", branchService.createBranch(authentication.getName(), request)));
    }

    @PutMapping("/branches/{branchCode}")
    @PreAuthorize("hasAuthority('SYSTEM_BRANCH_UPDATE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateBranch(
            @PathVariable String branchCode,
            @Valid @RequestBody BranchAdminRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Branch technical config updated",
                branchService.updateBranchTechnicalConfig(authentication.getName(), branchCode, request)));
    }

    @PostMapping("/branches/{branchCode}/status")
    @PreAuthorize("hasAnyAuthority('SYSTEM_BRANCH_ACTIVATE','SYSTEM_BRANCH_DEACTIVATE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> toggleBranchStatus(
            @PathVariable String branchCode,
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        boolean active = Boolean.parseBoolean(String.valueOf(body.getOrDefault("active", "true")));
        String reason = String.valueOf(body.getOrDefault("reason", "Operational status update"));
        return ResponseEntity.ok(ApiResponse.ok("Branch access status updated",
                branchService.toggleBranchAccess(authentication.getName(), branchCode, active, reason)));
    }

    @GetMapping("/configs")
    @PreAuthorize("hasAuthority('SYSTEM_CONFIG_VIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> listConfigs(
            @RequestParam(required = false) String category) {
        return ResponseEntity.ok(ApiResponse.ok("System configurations loaded", configService.listAllConfigurations(category)));
    }

    @PutMapping("/configs/{configKey}")
    @PreAuthorize("hasAnyAuthority('SYSTEM_CONFIG_UPDATE','SYSTEM_SECURITY_CONFIG_UPDATE','SYSTEM_FEATURE_FLAG_MANAGE','SYSTEM_MAINTENANCE_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateConfig(
            @PathVariable String configKey,
            @Valid @RequestBody ConfigUpdateRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Configuration processed",
                configService.updateOrProposeConfig(authentication.getName(), configKey, request)));
    }

    @PostMapping("/configs/{configKey}/rollback")
    @PreAuthorize("hasAuthority('SYSTEM_CONFIG_UPDATE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> rollbackConfig(
            @PathVariable String configKey,
            @RequestBody Map<String, String> body,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Configuration rolled back",
                configService.rollbackConfig(authentication.getName(), configKey,
                        body.getOrDefault("reason", "Administrator rollback"),
                        body.get("reauthPassword"), body.get("challengeId"))));
    }

    @PostMapping("/config-requests/{requestRef}/decision")
    @PreAuthorize("hasAuthority('SYSTEM_SECURITY_CONFIG_UPDATE')")
    public ResponseEntity<ApiResponse<ConfigurationChangeRequest>> decideConfigChange(
            @PathVariable String requestRef,
            @Valid @RequestBody GovernanceDecisionRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Configuration change decision recorded",
                configService.decideConfigChange(authentication.getName(), requestRef, request)));
    }

    @GetMapping("/security/overview")
    @PreAuthorize("hasAnyAuthority('SYSTEM_SECURITY_VIEW','SYSTEM_LOGIN_ACTIVITY_VIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSecurityOverview() {
        return ResponseEntity.ok(ApiResponse.ok("Security overview loaded", securityOpsService.getSecurityWorkspace()));
    }

    @PostMapping("/security/incidents")
    @PreAuthorize("hasAuthority('SYSTEM_SECURITY_INCIDENT_MANAGE')")
    public ResponseEntity<ApiResponse<SecurityIncident>> createIncident(
            @Valid @RequestBody IncidentCreateRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Security incident logged",
                securityOpsService.createIncident(authentication.getName(), request)));
    }

    @PutMapping("/security/incidents/{incidentId}")
    @PreAuthorize("hasAuthority('SYSTEM_SECURITY_INCIDENT_MANAGE')")
    public ResponseEntity<ApiResponse<SecurityIncident>> updateIncident(
            @PathVariable String incidentId,
            @Valid @RequestBody IncidentUpdateRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Security incident updated",
                securityOpsService.updateIncident(authentication.getName(), incidentId, request)));
    }

    @GetMapping("/audit-logs/search")
    @PreAuthorize("hasAuthority('SYSTEM_AUDIT_VIEW')")
    public ResponseEntity<ApiResponse<Page<SystemAuditLog>>> searchAuditLogs(
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) String module,
            @RequestParam(required = false) String actionType,
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return ResponseEntity.ok(ApiResponse.ok("Filtered system audit logs loaded",
                securityOpsService.filterAuditLogs(actor, module, actionType, severity, q, page, size)));
    }

    @GetMapping("/audit-logs/export")
    @PreAuthorize("hasAuthority('SYSTEM_AUDIT_EXPORT')")
    public ResponseEntity<byte[]> exportAuditLogsCsv(@RequestParam(required = false) String module) {
        String csv = securityOpsService.exportAuditCsv(module);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"system-audit-report.csv\"")
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/integrations")
    @PreAuthorize("hasAuthority('SYSTEM_INTEGRATION_VIEW')")
    public ResponseEntity<ApiResponse<List<IntegrationConfiguration>>> listIntegrations() {
        return ResponseEntity.ok(ApiResponse.ok("Integrations loaded", securityOpsService.listIntegrations()));
    }

    @PutMapping("/integrations/{code}")
    @PreAuthorize("hasAnyAuthority('SYSTEM_INTEGRATION_CONFIGURE','SYSTEM_API_CONFIGURE')")
    public ResponseEntity<ApiResponse<IntegrationConfiguration>> updateIntegration(
            @PathVariable String code,
            @Valid @RequestBody IntegrationUpdateRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Integration updated",
                securityOpsService.updateIntegration(authentication.getName(), code, request)));
    }

    @PostMapping("/integrations/{code}/probe")
    @PreAuthorize("hasAuthority('SYSTEM_INTEGRATION_VIEW')")
    public ResponseEntity<ApiResponse<IntegrationConfiguration>> probeIntegration(
            @PathVariable String code,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Integration probe completed",
                securityOpsService.probeIntegrationHealth(authentication.getName(), code)));
    }

    @GetMapping("/notifications")
    @PreAuthorize("hasAuthority('SYSTEM_NOTIFICATION_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getNotificationsWorkspace() {
        return ResponseEntity.ok(ApiResponse.ok("Notification templates & announcements loaded",
                securityOpsService.listNotificationsAndTemplates()));
    }

    @PutMapping("/notifications/templates/{templateCode}")
    @PreAuthorize("hasAuthority('SYSTEM_NOTIFICATION_MANAGE')")
    public ResponseEntity<ApiResponse<NotificationTemplate>> updateTemplate(
            @PathVariable String templateCode,
            @Valid @RequestBody TemplateUpdateRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Notification template updated",
                securityOpsService.updateTemplate(authentication.getName(), templateCode, request)));
    }

    @PostMapping("/announcements")
    @PreAuthorize("hasAuthority('SYSTEM_ANNOUNCEMENT_CREATE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> publishAnnouncement(
            @Valid @RequestBody AnnouncementRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("System announcement published",
                securityOpsService.publishAnnouncement(authentication.getName(), request)));
    }

    @GetMapping("/backups")
    @PreAuthorize("hasAuthority('SYSTEM_BACKUP_VIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getBackupsWorkspace() {
        return ResponseEntity.ok(ApiResponse.ok("Backups & recovery workspace loaded",
                securityOpsService.listBackupsAndRecoveries()));
    }

    @PostMapping("/backups/initiate")
    @PreAuthorize("hasAuthority('SYSTEM_BACKUP_INITIATE')")
    public ResponseEntity<ApiResponse<BackupExecution>> initiateBackup(
            @RequestBody(required = false) Map<String, String> body,
            Authentication authentication) {
        String type = body != null ? body.getOrDefault("backupType", "POSTGRES_LOGICAL_DUMP") : "POSTGRES_LOGICAL_DUMP";
        String mode = body != null ? body.getOrDefault("triggerMode", "MANUAL") : "MANUAL";
        return ResponseEntity.ok(ApiResponse.ok("Backup job executed via host runner",
                securityOpsService.initiateRealBackup(authentication.getName(), type, mode)));
    }

    @PostMapping("/recovery-requests")
    @PreAuthorize("hasAuthority('SYSTEM_RECOVERY_REQUEST')")
    public ResponseEntity<ApiResponse<RecoveryRequest>> submitRecoveryRequest(
            @Valid @RequestBody RecoveryCreateRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Recovery request submitted",
                securityOpsService.submitRecoveryRequest(authentication.getName(), request)));
    }

    @PostMapping("/recovery-requests/{requestRef}/decision")
    @PreAuthorize("hasAuthority('SYSTEM_RECOVERY_APPROVE')")
    public ResponseEntity<ApiResponse<RecoveryRequest>> decideRecovery(
            @PathVariable String requestRef,
            @Valid @RequestBody GovernanceDecisionRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Recovery request decision recorded",
                securityOpsService.decideRecoveryRequest(authentication.getName(), requestRef, request)));
    }
}
