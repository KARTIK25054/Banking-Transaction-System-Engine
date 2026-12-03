package com.bank.transaction.dto.risk;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

public class RiskPhase2Dtos {

    public static class RestrictionRecommendationRequest {
        @NotBlank(message = "Restriction action is required (FREEZE or LIMIT_REDUCTION)")
        private String actionType = "FREEZE";

        @NotBlank(message = "Documented risk reason is required")
        @Size(min = 5, max = 500)
        private String reason;

        private String riskLevel = "HIGH";

        public String getActionType() { return actionType; }
        public void setActionType(String actionType) { this.actionType = actionType; }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
        public String getRiskLevel() { return riskLevel; }
        public void setRiskLevel(String riskLevel) { this.riskLevel = riskLevel; }
    }

    public static class RiskAuditLogDto {
        private String auditId;
        private String branchCode;
        private String actorUsername;
        private String actorRole;
        private String actionType;
        private String entityType;
        private String entityRef;
        private String outcome;
        private String reason;
        private String details;
        private OffsetDateTime createdAt;

        public String getAuditId() { return auditId; }
        public void setAuditId(String auditId) { this.auditId = auditId; }
        public String getBranchCode() { return branchCode; }
        public void setBranchCode(String branchCode) { this.branchCode = branchCode; }
        public String getActorUsername() { return actorUsername; }
        public void setActorUsername(String actorUsername) { this.actorUsername = actorUsername; }
        public String getActorRole() { return actorRole; }
        public void setActorRole(String actorRole) { this.actorRole = actorRole; }
        public String getActionType() { return actionType; }
        public void setActionType(String actionType) { this.actionType = actionType; }
        public String getEntityType() { return entityType; }
        public void setEntityType(String entityType) { this.entityType = entityType; }
        public String getEntityRef() { return entityRef; }
        public void setEntityRef(String entityRef) { this.entityRef = entityRef; }
        public String getOutcome() { return outcome; }
        public void setOutcome(String outcome) { this.outcome = outcome; }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
        public String getDetails() { return details; }
        public void setDetails(String details) { this.details = details; }
        public OffsetDateTime getCreatedAt() { return createdAt; }
        public void setCreatedAt(OffsetDateTime createdAt) { this.createdAt = createdAt; }
    }
}
