package com.bank.transaction.dto.sysadmin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;

public class SystemAdminPhase2Dtos {

    public static class SystemAdminProfileDto {
        private String username;
        private String email;
        private String employeeId;
        private String adminId;
        private String department;
        private String adminTier;
        private boolean primaryAdmin;
        private boolean mfaEnforced;
        private String shiftStatus;
        private boolean financialAuthorityGranted = false;
        private List<String> roles;
        private List<String> permissions;
        private List<String> restrictedPrivilegedOperations;

        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
        public String getEmployeeId() { return employeeId; }
        public void setEmployeeId(String employeeId) { this.employeeId = employeeId; }
        public String getAdminId() { return adminId; }
        public void setAdminId(String adminId) { this.adminId = adminId; }
        public String getDepartment() { return department; }
        public void setDepartment(String department) { this.department = department; }
        public String getAdminTier() { return adminTier; }
        public void setAdminTier(String adminTier) { this.adminTier = adminTier; }
        public boolean isPrimaryAdmin() { return primaryAdmin; }
        public void setPrimaryAdmin(boolean primaryAdmin) { this.primaryAdmin = primaryAdmin; }
        public boolean isMfaEnforced() { return mfaEnforced; }
        public void setMfaEnforced(boolean mfaEnforced) { this.mfaEnforced = mfaEnforced; }
        public String getShiftStatus() { return shiftStatus; }
        public void setShiftStatus(String shiftStatus) { this.shiftStatus = shiftStatus; }
        public boolean isFinancialAuthorityGranted() { return financialAuthorityGranted; }
        public void setFinancialAuthorityGranted(boolean financialAuthorityGranted) { this.financialAuthorityGranted = financialAuthorityGranted; }
        public List<String> getRoles() { return roles; }
        public void setRoles(List<String> roles) { this.roles = roles; }
        public List<String> getPermissions() { return permissions; }
        public void setPermissions(List<String> permissions) { this.permissions = permissions; }
        public List<String> getRestrictedPrivilegedOperations() { return restrictedPrivilegedOperations; }
        public void setRestrictedPrivilegedOperations(List<String> restrictedPrivilegedOperations) { this.restrictedPrivilegedOperations = restrictedPrivilegedOperations; }
    }

    public static class ReauthRequest {
        private String password;
        private String challengeId;

        public String getPassword() { return password; }
        public void setPassword(String password) { this.password = password; }
        public String getChallengeId() { return challengeId; }
        public void setChallengeId(String challengeId) { this.challengeId = challengeId; }
    }

    public static class SessionRevokeRequest {
        @NotBlank(message = "Revocation reason is required for audit trail")
        @Size(min = 5, max = 500)
        private String reason;
        private String reauthPassword;

        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
        public String getReauthPassword() { return reauthPassword; }
        public void setReauthPassword(String reauthPassword) { this.reauthPassword = reauthPassword; }
    }

    public static class UserSessionDto {
        private String sessionId;
        private Long userId;
        private String username;
        private String ipAddress;
        private String userAgent;
        private String deviceId;
        private String status;
        private OffsetDateTime issuedAt;
        private OffsetDateTime expiresAt;
        private OffsetDateTime lastActivityAt;
        private String revokedBy;
        private OffsetDateTime revokedAt;
        private String revokeReason;

        public String getSessionId() { return sessionId; }
        public void setSessionId(String sessionId) { this.sessionId = sessionId; }
        public Long getUserId() { return userId; }
        public void setUserId(Long userId) { this.userId = userId; }
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public String getIpAddress() { return ipAddress; }
        public void setIpAddress(String ipAddress) { this.ipAddress = ipAddress; }
        public String getUserAgent() { return userAgent; }
        public void setUserAgent(String userAgent) { this.userAgent = userAgent; }
        public String getDeviceId() { return deviceId; }
        public void setDeviceId(String deviceId) { this.deviceId = deviceId; }
        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        public OffsetDateTime getIssuedAt() { return issuedAt; }
        public void setIssuedAt(OffsetDateTime issuedAt) { this.issuedAt = issuedAt; }
        public OffsetDateTime getExpiresAt() { return expiresAt; }
        public void setExpiresAt(OffsetDateTime expiresAt) { this.expiresAt = expiresAt; }
        public OffsetDateTime getLastActivityAt() { return lastActivityAt; }
        public void setLastActivityAt(OffsetDateTime lastActivityAt) { this.lastActivityAt = lastActivityAt; }
        public String getRevokedBy() { return revokedBy; }
        public void setRevokedBy(String revokedBy) { this.revokedBy = revokedBy; }
        public OffsetDateTime getRevokedAt() { return revokedAt; }
        public void setRevokedAt(OffsetDateTime revokedAt) { this.revokedAt = revokedAt; }
        public String getRevokeReason() { return revokeReason; }
        public void setRevokeReason(String revokeReason) { this.revokeReason = revokeReason; }
    }

    public static class SystemAuditLogDto {
        private String auditId;
        private String correlationId;
        private String actorUsername;
        private String actorRole;
        private String actionType;
        private String module;
        private String resourceType;
        private String resourceId;
        private String previousValue;
        private String newValue;
        private String outcome;
        private String severity;
        private String ipAddress;
        private String reason;
        private OffsetDateTime createdAt;

        public String getAuditId() { return auditId; }
        public void setAuditId(String auditId) { this.auditId = auditId; }
        public String getCorrelationId() { return correlationId; }
        public void setCorrelationId(String correlationId) { this.correlationId = correlationId; }
        public String getActorUsername() { return actorUsername; }
        public void setActorUsername(String actorUsername) { this.actorUsername = actorUsername; }
        public String getActorRole() { return actorRole; }
        public void setActorRole(String actorRole) { this.actorRole = actorRole; }
        public String getActionType() { return actionType; }
        public void setActionType(String actionType) { this.actionType = actionType; }
        public String getModule() { return module; }
        public void setModule(String module) { this.module = module; }
        public String getResourceType() { return resourceType; }
        public void setResourceType(String resourceType) { this.resourceType = resourceType; }
        public String getResourceId() { return resourceId; }
        public void setResourceId(String resourceId) { this.resourceId = resourceId; }
        public String getPreviousValue() { return previousValue; }
        public void setPreviousValue(String previousValue) { this.previousValue = previousValue; }
        public String getNewValue() { return newValue; }
        public void setNewValue(String newValue) { this.newValue = newValue; }
        public String getOutcome() { return outcome; }
        public void setOutcome(String outcome) { this.outcome = outcome; }
        public String getSeverity() { return severity; }
        public void setSeverity(String severity) { this.severity = severity; }
        public String getIpAddress() { return ipAddress; }
        public void setIpAddress(String ipAddress) { this.ipAddress = ipAddress; }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
        public OffsetDateTime getCreatedAt() { return createdAt; }
        public void setCreatedAt(OffsetDateTime createdAt) { this.createdAt = createdAt; }
    }
}
