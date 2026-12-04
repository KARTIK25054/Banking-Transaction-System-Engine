package com.bank.transaction.controller;

import com.bank.transaction.dto.ApiResponse;
import com.bank.transaction.dto.sysadmin.SystemAdminPhase2Dtos.*;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.model.Permission;
import com.bank.transaction.model.Role;
import com.bank.transaction.model.SystemAdminProfile;
import com.bank.transaction.model.User;
import com.bank.transaction.model.UserSession;
import com.bank.transaction.repository.SystemAuditLogRepository;
import com.bank.transaction.repository.UserSessionRepository;
import com.bank.transaction.service.SystemAccessService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/system-admin")
public class SystemAdminAuthController {

    private final SystemAccessService accessService;
    private final UserSessionRepository sessionRepository;
    private final SystemAuditLogRepository auditLogRepository;

    public SystemAdminAuthController(SystemAccessService accessService,
                                     UserSessionRepository sessionRepository,
                                     SystemAuditLogRepository auditLogRepository) {
        this.accessService = accessService;
        this.sessionRepository = sessionRepository;
        this.auditLogRepository = auditLogRepository;
    }

    @GetMapping("/profile")
    @PreAuthorize("hasAuthority('SYSTEM_DASHBOARD_VIEW')")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<SystemAdminProfileDto>> getProfile(Authentication authentication) {
        String username = authentication.getName();
        User user = accessService.getUser(username);
        SystemAdminProfile profile = accessService.requireAdminProfile(username);
        boolean primary = accessService.isPrimarySystemAdmin(username);

        SystemAdminProfileDto dto = new SystemAdminProfileDto();
        dto.setUsername(user.getUsername());
        dto.setEmail(user.getEmail());
        dto.setEmployeeId(profile.getEmployeeId());
        dto.setAdminId(profile.getAdminId());
        dto.setDepartment(profile.getDepartment());
        dto.setAdminTier(profile.getAdminTier());
        dto.setPrimaryAdmin(primary);
        dto.setMfaEnforced(profile.isMfaEnforced());
        dto.setShiftStatus(profile.getShiftStatus());
        dto.setFinancialAuthorityGranted(false);
        dto.setRoles(user.getRoles().stream().map(Role::getName).sorted().collect(Collectors.toList()));
        dto.setPermissions(user.getRoles().stream()
                .flatMap(r -> r.getPermissions().stream())
                .map(Permission::getName)
                .filter(p -> primary || !SystemAccessService.PRIMARY_ADMIN_ONLY_PRIVILEGES.contains(p))
                .distinct()
                .sorted()
                .collect(Collectors.toList()));
        dto.setRestrictedPrivilegedOperations(primary ? List.of() : SystemAccessService.PRIMARY_ADMIN_ONLY_PRIVILEGES);

        return ResponseEntity.ok(ApiResponse.ok("System Administrator profile loaded", dto));
    }

    @PostMapping("/reauthenticate")
    @PreAuthorize("hasAuthority('SYSTEM_DASHBOARD_VIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reauthenticate(
            @RequestBody ReauthRequest request,
            Authentication authentication) {
        String username = authentication.getName();
        User actor = accessService.getUser(username);
        accessService.requireReauthentication(username, request.getPassword(), request.getChallengeId());
        accessService.recordAudit(actor, "PRIVILEGED_REAUTH_VERIFIED", "SECURITY",
                "SYSTEM_ADMIN", username, null, "VERIFIED", "SUCCESS", "INFO",
                "Step-up reauthentication verified");

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("verified", true);
        out.put("username", username);
        out.put("primaryAdmin", accessService.isPrimarySystemAdmin(username));
        out.put("verifiedAt", OffsetDateTime.now(ZoneOffset.UTC));
        return ResponseEntity.ok(ApiResponse.ok("Reauthentication verified", out));
    }

    @GetMapping("/sessions")
    @PreAuthorize("hasAuthority('SYSTEM_SESSION_VIEW')")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<Page<UserSessionDto>>> listSessions(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Page<UserSessionDto> res = sessionRepository
                .findAllByOrderByIssuedAtDesc(PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size))))
                .map(this::toSessionDto);
        return ResponseEntity.ok(ApiResponse.ok("System sessions loaded", res));
    }

    @PostMapping("/sessions/{sessionId}/revoke")
    @PreAuthorize("hasAuthority('SYSTEM_USER_SESSION_REVOKE')")
    @Transactional
    public ResponseEntity<ApiResponse<UserSessionDto>> revokeSession(
            @PathVariable String sessionId,
            @Valid @RequestBody SessionRevokeRequest request,
            Authentication authentication) {
        User actor = accessService.getUser(authentication.getName());
        UserSession session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new InvalidTransactionException("Session not found: " + sessionId));

        if (!"REVOKED".equalsIgnoreCase(session.getStatus())) {
            session.setStatus("REVOKED");
            session.setRevokedBy(actor.getUsername());
            session.setRevokedAt(OffsetDateTime.now(ZoneOffset.UTC));
            session.setRevokeReason(request.getReason().trim());
            sessionRepository.save(session);

            accessService.recordAudit(actor, "USER_SESSION_REVOKED", "SECURITY",
                    "USER_SESSION", sessionId, "ACTIVE", "REVOKED", "SUCCESS", "HIGH",
                    "TargetUser=" + session.getUsername() + "; Reason=" + request.getReason().trim());
        }

        return ResponseEntity.ok(ApiResponse.ok("User session revoked immediately", toSessionDto(session)));
    }

    @PostMapping("/privileged-action/verify-tier")
    @PreAuthorize("hasAuthority('SYSTEM_SECURITY_CONFIG_UPDATE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> verifyPrivilegedSecurityTier(
            @RequestBody ReauthRequest request,
            Authentication authentication) {
        String username = authentication.getName();
        accessService.requirePrivilegedTier(username, "SYSTEM_SECURITY_CONFIG_UPDATE");
        accessService.requireReauthentication(username, request.getPassword(), request.getChallengeId());
        return ResponseEntity.ok(ApiResponse.ok("Primary System Admin privileged tier and step-up reauth confirmed",
                Map.of("username", username, "tier", "PRIMARY_SYSTEM_ADMIN", "verified", true)));
    }

    @GetMapping("/audit-logs")
    @PreAuthorize("hasAuthority('SYSTEM_AUDIT_VIEW')")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<Page<SystemAuditLogDto>>> getSystemAuditLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        Page<SystemAuditLogDto> res = auditLogRepository
                .findAllByOrderByCreatedAtDesc(PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size))))
                .map(entry -> {
                    SystemAuditLogDto dto = new SystemAuditLogDto();
                    dto.setAuditId(entry.getAuditId());
                    dto.setCorrelationId(entry.getCorrelationId());
                    dto.setActorUsername(entry.getActorUsername());
                    dto.setActorRole(entry.getActorRole());
                    dto.setActionType(entry.getActionType());
                    dto.setModule(entry.getModule());
                    dto.setResourceType(entry.getResourceType());
                    dto.setResourceId(entry.getResourceId());
                    dto.setPreviousValue(entry.getPreviousValue());
                    dto.setNewValue(entry.getNewValue());
                    dto.setOutcome(entry.getOutcome());
                    dto.setSeverity(entry.getSeverity());
                    dto.setIpAddress(entry.getIpAddress());
                    dto.setReason(entry.getReason());
                    dto.setCreatedAt(entry.getCreatedAt());
                    return dto;
                });
        return ResponseEntity.ok(ApiResponse.ok("System audit logs loaded", res));
    }

    private UserSessionDto toSessionDto(UserSession s) {
        UserSessionDto dto = new UserSessionDto();
        dto.setSessionId(s.getSessionId());
        dto.setUserId(s.getUser().getId());
        dto.setUsername(s.getUsername());
        dto.setIpAddress(s.getIpAddress());
        dto.setUserAgent(s.getUserAgent());
        dto.setDeviceId(s.getDeviceId());
        dto.setStatus(s.getStatus());
        dto.setIssuedAt(s.getIssuedAt());
        dto.setExpiresAt(s.getExpiresAt());
        dto.setLastActivityAt(s.getLastActivityAt());
        dto.setRevokedBy(s.getRevokedBy());
        dto.setRevokedAt(s.getRevokedAt());
        dto.setRevokeReason(s.getRevokeReason());
        return dto;
    }
}
