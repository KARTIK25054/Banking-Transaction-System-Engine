package com.bank.transaction.dto.sysadmin;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public class SystemAdminWorkflowDtos {

    public static class CreateUserRequest {
        @NotBlank(message = "Username is required")
        @Size(min = 3, max = 50)
        private String username;
        @NotBlank(message = "Email is required")
        @Email
        private String email;
        @NotBlank(message = "Temporary password is required")
        @Size(min = 8, max = 100)
        private String temporaryPassword;
        @NotBlank(message = "Primary role is required")
        private String roleName;
        private String branchCode;
        private String employeeId;
        private String department;
        private String adminTier = "DELEGATED_SYSTEM_ADMIN";
        private String reauthPassword;
        private String challengeId;

        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
        public String getTemporaryPassword() { return temporaryPassword; }
        public void setTemporaryPassword(String temporaryPassword) { this.temporaryPassword = temporaryPassword; }
        public String getRoleName() { return roleName; }
        public void setRoleName(String roleName) { this.roleName = roleName; }
        public String getBranchCode() { return branchCode; }
        public void setBranchCode(String branchCode) { this.branchCode = branchCode; }
        public String getEmployeeId() { return employeeId; }
        public void setEmployeeId(String employeeId) { this.employeeId = employeeId; }
        public String getDepartment() { return department; }
        public void setDepartment(String department) { this.department = department; }
        public String getAdminTier() { return adminTier; }
        public void setAdminTier(String adminTier) { this.adminTier = adminTier; }
        public String getReauthPassword() { return reauthPassword; }
        public void setReauthPassword(String reauthPassword) { this.reauthPassword = reauthPassword; }
        public String getChallengeId() { return challengeId; }
        public void setChallengeId(String challengeId) { this.challengeId = challengeId; }
    }

    public static class UpdateUserRequest {
        @Email
        private String email;
        private String verificationStatus;
        @Size(max = 500)
        private String reason;

        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
        public String getVerificationStatus() { return verificationStatus; }
        public void setVerificationStatus(String verificationStatus) { this.verificationStatus = verificationStatus; }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
    }

    public static class UserStatusChangeRequest {
        @NotBlank(message = "Action is required (ACTIVATE, DEACTIVATE, SUSPEND, UNLOCK)")
        private String action;
        @NotBlank(message = "Documented reason is required")
        @Size(min = 5, max = 500)
        private String reason;
        private String reauthPassword;
        private String challengeId;

        public String getAction() { return action; }
        public void setAction(String action) { this.action = action; }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
        public String getReauthPassword() { return reauthPassword; }
        public void setReauthPassword(String reauthPassword) { this.reauthPassword = reauthPassword; }
        public String getChallengeId() { return challengeId; }
        public void setChallengeId(String challengeId) { this.challengeId = challengeId; }
    }

    public static class CreateCustomRoleRequest {
        @NotBlank(message = "Role code is required")
        @Size(min = 3, max = 50)
        private String name;
        @NotBlank
        @Size(min = 5, max = 255)
        private String description;
        private int hierarchyLevel = 30;
        private List<String> permissionNames;
        private String reauthPassword;
        private String challengeId;

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public int getHierarchyLevel() { return hierarchyLevel; }
        public void setHierarchyLevel(int hierarchyLevel) { this.hierarchyLevel = hierarchyLevel; }
        public List<String> getPermissionNames() { return permissionNames; }
        public void setPermissionNames(List<String> permissionNames) { this.permissionNames = permissionNames; }
        public String getReauthPassword() { return reauthPassword; }
        public void setReauthPassword(String reauthPassword) { this.reauthPassword = reauthPassword; }
        public String getChallengeId() { return challengeId; }
        public void setChallengeId(String challengeId) { this.challengeId = challengeId; }
    }

    public static class UpdateRolePermissionsRequest {
        private String description;
        private List<String> permissionNames;
        @NotBlank(message = "Audit reason is required")
        private String reason;
        private String reauthPassword;
        private String challengeId;

        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public List<String> getPermissionNames() { return permissionNames; }
        public void setPermissionNames(List<String> permissionNames) { this.permissionNames = permissionNames; }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
        public String getReauthPassword() { return reauthPassword; }
        public void setReauthPassword(String reauthPassword) { this.reauthPassword = reauthPassword; }
        public String getChallengeId() { return challengeId; }
        public void setChallengeId(String challengeId) { this.challengeId = challengeId; }
    }

    public static class UserRoleAssignmentRequest {
        @NotBlank(message = "Action is required (ASSIGN or REVOKE)")
        private String action;
        @NotBlank(message = "Role name is required")
        private String roleName;
        @NotBlank(message = "Documented reason is required")
        private String reason;
        private String reauthPassword;
        private String challengeId;

        public String getAction() { return action; }
        public void setAction(String action) { this.action = action; }
        public String getRoleName() { return roleName; }
        public void setRoleName(String roleName) { this.roleName = roleName; }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
        public String getReauthPassword() { return reauthPassword; }
        public void setReauthPassword(String reauthPassword) { this.reauthPassword = reauthPassword; }
        public String getChallengeId() { return challengeId; }
        public void setChallengeId(String challengeId) { this.challengeId = challengeId; }
    }

    public static class GovernanceDecisionRequest {
        @NotBlank(message = "Decision is required (APPROVED or REJECTED)")
        private String decision;
        @NotBlank(message = "Review notes are required")
        private String reviewNotes;
        private String reauthPassword;
        private String challengeId;

        public String getDecision() { return decision; }
        public void setDecision(String decision) { this.decision = decision; }
        public String getReviewNotes() { return reviewNotes; }
        public void setReviewNotes(String reviewNotes) { this.reviewNotes = reviewNotes; }
        public String getReauthPassword() { return reauthPassword; }
        public void setReauthPassword(String reauthPassword) { this.reauthPassword = reauthPassword; }
        public String getChallengeId() { return challengeId; }
        public void setChallengeId(String challengeId) { this.challengeId = challengeId; }
    }

    public static class BranchAdminRequest {
        private String branchCode;
        @NotBlank
        private String branchName;
        @NotBlank
        private String city;
        @NotBlank
        private String ifscCode;
        private String operatingHours = "Mon-Fri 09:30 - 16:30, Sat 09:30 - 13:00";
        private String operationalStatus = "OPEN";
        @NotBlank
        private String reason;

        public String getBranchCode() { return branchCode; }
        public void setBranchCode(String branchCode) { this.branchCode = branchCode; }
        public String getBranchName() { return branchName; }
        public void setBranchName(String branchName) { this.branchName = branchName; }
        public String getCity() { return city; }
        public void setCity(String city) { this.city = city; }
        public String getIfscCode() { return ifscCode; }
        public void setIfscCode(String ifscCode) { this.ifscCode = ifscCode; }
        public String getOperatingHours() { return operatingHours; }
        public void setOperatingHours(String operatingHours) { this.operatingHours = operatingHours; }
        public String getOperationalStatus() { return operationalStatus; }
        public void setOperationalStatus(String operationalStatus) { this.operationalStatus = operationalStatus; }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
    }

    public static class ConfigUpdateRequest {
        @NotBlank(message = "Proposed value is required")
        private String proposedValue;
        @NotBlank(message = "Audit reason is required")
        @Size(min = 5, max = 500)
        private String reason;
        private String reauthPassword;
        private String challengeId;

        public String getProposedValue() { return proposedValue; }
        public void setProposedValue(String proposedValue) { this.proposedValue = proposedValue; }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
        public String getReauthPassword() { return reauthPassword; }
        public void setReauthPassword(String reauthPassword) { this.reauthPassword = reauthPassword; }
        public String getChallengeId() { return challengeId; }
        public void setChallengeId(String challengeId) { this.challengeId = challengeId; }
    }

    public static class IncidentCreateRequest {
        @NotBlank
        private String title;
        @NotBlank
        private String category;
        private String severity = "HIGH";
        private String affectedUsername;
        private String sourceIp;
        @NotBlank
        private String description;

        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getCategory() { return category; }
        public void setCategory(String category) { this.category = category; }
        public String getSeverity() { return severity; }
        public void setSeverity(String severity) { this.severity = severity; }
        public String getAffectedUsername() { return affectedUsername; }
        public void setAffectedUsername(String affectedUsername) { this.affectedUsername = affectedUsername; }
        public String getSourceIp() { return sourceIp; }
        public void setSourceIp(String sourceIp) { this.sourceIp = sourceIp; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
    }

    public static class IncidentUpdateRequest {
        @NotBlank
        private String status;
        private String assignedTo;
        private String resolutionNotes;

        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        public String getAssignedTo() { return assignedTo; }
        public void setAssignedTo(String assignedTo) { this.assignedTo = assignedTo; }
        public String getResolutionNotes() { return resolutionNotes; }
        public void setResolutionNotes(String resolutionNotes) { this.resolutionNotes = resolutionNotes; }
    }

    public static class AnnouncementRequest {
        @NotBlank
        private String title;
        @NotBlank
        private String message;
        private String severity = "INFO";
        private String targetAudience = "ALL_USERS";

        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }
        public String getSeverity() { return severity; }
        public void setSeverity(String severity) { this.severity = severity; }
        public String getTargetAudience() { return targetAudience; }
        public void setTargetAudience(String targetAudience) { this.targetAudience = targetAudience; }
    }

    public static class TemplateUpdateRequest {
        @NotBlank
        private String subject;
        @NotBlank
        private String bodyTemplate;
        private boolean enabled = true;

        public String getSubject() { return subject; }
        public void setSubject(String subject) { this.subject = subject; }
        public String getBodyTemplate() { return bodyTemplate; }
        public void setBodyTemplate(String bodyTemplate) { this.bodyTemplate = bodyTemplate; }
        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
    }

    public static class IntegrationUpdateRequest {
        @NotBlank
        private String endpointUrl;
        private boolean enabled = true;
        @NotBlank
        private String reason;

        public String getEndpointUrl() { return endpointUrl; }
        public void setEndpointUrl(String endpointUrl) { this.endpointUrl = endpointUrl; }
        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
    }

    public static class RecoveryCreateRequest {
        @NotBlank
        private String backupId;
        private String targetEnvironment = "STAGING";
        @NotBlank
        @Size(min = 5, max = 500)
        private String reason;

        public String getBackupId() { return backupId; }
        public void setBackupId(String backupId) { this.backupId = backupId; }
        public String getTargetEnvironment() { return targetEnvironment; }
        public void setTargetEnvironment(String targetEnvironment) { this.targetEnvironment = targetEnvironment; }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
    }
}
