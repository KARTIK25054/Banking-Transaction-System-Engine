package com.bank.transaction.dto.risk;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class RiskWorkflowRequests {

    public static class TransactionReviewRequest {
        @NotBlank(message = "Action is required (FLAG or REVIEWED)")
        private String action = "FLAG";
        private String category = "UNUSUAL_AMOUNT";
        private String severity = "HIGH";
        @NotBlank(message = "Documented review rationale is required")
        @Size(min = 5, max = 500)
        private String reason;

        public String getAction() { return action; }
        public void setAction(String action) { this.action = action; }
        public String getCategory() { return category; }
        public void setCategory(String category) { this.category = category; }
        public String getSeverity() { return severity; }
        public void setSeverity(String severity) { this.severity = severity; }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
    }

    public static class AlertActionRequest {
        @NotBlank(message = "Alert status or action is required")
        private String status; // UNDER_REVIEW | ESCALATED | RESOLVED | DISMISSED
        private String assignedAnalyst;
        private String linkedAlertIds;
        private String recommendedAction;
        @NotBlank(message = "Reason or justification is required")
        @Size(min = 5, max = 500)
        private String reason;

        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        public String getAssignedAnalyst() { return assignedAnalyst; }
        public void setAssignedAnalyst(String assignedAnalyst) { this.assignedAnalyst = assignedAnalyst; }
        public String getLinkedAlertIds() { return linkedAlertIds; }
        public void setLinkedAlertIds(String linkedAlertIds) { this.linkedAlertIds = linkedAlertIds; }
        public String getRecommendedAction() { return recommendedAction; }
        public void setRecommendedAction(String recommendedAction) { this.recommendedAction = recommendedAction; }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
    }

    public static class CreateCaseRequest {
        @NotBlank(message = "Case title is required")
        @Size(min = 5, max = 200)
        private String title;
        private String customerNumber;
        private String accountNumber;
        private String transactionId;
        private Long linkedAlertId;
        @NotBlank
        private String riskCategory = "UNUSUAL_ACTIVITY";
        private String severity = "HIGH";
        private String assignedAnalyst;
        private String initialFindings;

        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getCustomerNumber() { return customerNumber; }
        public void setCustomerNumber(String customerNumber) { this.customerNumber = customerNumber; }
        public String getAccountNumber() { return accountNumber; }
        public void setAccountNumber(String accountNumber) { this.accountNumber = accountNumber; }
        public String getTransactionId() { return transactionId; }
        public void setTransactionId(String transactionId) { this.transactionId = transactionId; }
        public Long getLinkedAlertId() { return linkedAlertId; }
        public void setLinkedAlertId(Long linkedAlertId) { this.linkedAlertId = linkedAlertId; }
        public String getRiskCategory() { return riskCategory; }
        public void setRiskCategory(String riskCategory) { this.riskCategory = riskCategory; }
        public String getSeverity() { return severity; }
        public void setSeverity(String severity) { this.severity = severity; }
        public String getAssignedAnalyst() { return assignedAnalyst; }
        public void setAssignedAnalyst(String assignedAnalyst) { this.assignedAnalyst = assignedAnalyst; }
        public String getInitialFindings() { return initialFindings; }
        public void setInitialFindings(String initialFindings) { this.initialFindings = initialFindings; }
    }

    public static class CaseTransitionRequest {
        @NotBlank(message = "Target investigation status is required")
        private String status;
        private String assignedAnalyst;
        private String findings;
        private String recommendedAction;
        private String escalateTo;
        @NotBlank(message = "Audit reason is required")
        @Size(min = 5, max = 500)
        private String reason;

        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        public String getAssignedAnalyst() { return assignedAnalyst; }
        public void setAssignedAnalyst(String assignedAnalyst) { this.assignedAnalyst = assignedAnalyst; }
        public String getFindings() { return findings; }
        public void setFindings(String findings) { this.findings = findings; }
        public String getRecommendedAction() { return recommendedAction; }
        public void setRecommendedAction(String recommendedAction) { this.recommendedAction = recommendedAction; }
        public String getEscalateTo() { return escalateTo; }
        public void setEscalateTo(String escalateTo) { this.escalateTo = escalateTo; }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
    }

    public static class CaseNoteRequest {
        @NotBlank(message = "Note content is required")
        @Size(min = 3, max = 2000)
        private String content;
        private String noteType = "NOTE";

        public String getContent() { return content; }
        public void setContent(String content) { this.content = content; }
        public String getNoteType() { return noteType; }
        public void setNoteType(String noteType) { this.noteType = noteType; }
    }

    public static class RuleChangeProposalRequest {
        @NotBlank(message = "Proposed threshold is required")
        private String proposedThreshold;
        private boolean proposedEnabled = true;
        @NotBlank(message = "Business/risk justification is required")
        @Size(min = 5, max = 1000)
        private String justification;

        public String getProposedThreshold() { return proposedThreshold; }
        public void setProposedThreshold(String proposedThreshold) { this.proposedThreshold = proposedThreshold; }
        public boolean isProposedEnabled() { return proposedEnabled; }
        public void setProposedEnabled(boolean proposedEnabled) { this.proposedEnabled = proposedEnabled; }
        public String getJustification() { return justification; }
        public void setJustification(String justification) { this.justification = justification; }
    }

    public static class RuleChangeDecisionRequest {
        @NotBlank(message = "Decision is required (APPROVED or REJECTED)")
        private String decision;
        @NotBlank(message = "Review notes are required")
        private String reviewNotes;

        public String getDecision() { return decision; }
        public void setDecision(String decision) { this.decision = decision; }
        public String getReviewNotes() { return reviewNotes; }
        public void setReviewNotes(String reviewNotes) { this.reviewNotes = reviewNotes; }
    }
}
