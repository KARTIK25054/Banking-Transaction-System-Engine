package com.bank.transaction.dto.branch;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public class BranchRequests {

    public static class BranchConfigUpdateRequest {
        @NotBlank(message = "Operating hours are required")
        @Size(max = 80)
        private String operatingHours;

        @NotBlank(message = "Operational status is required")
        private String operationalStatus;

        @DecimalMin(value = "0.00")
        private BigDecimal dailyCashLimit;

        @DecimalMin(value = "1000.00")
        private BigDecimal highValueTxnThreshold;

        @NotBlank(message = "Reason is required for branch configuration updates")
        @Size(min = 5, max = 500)
        private String reason;

        public String getOperatingHours() { return operatingHours; }
        public void setOperatingHours(String operatingHours) { this.operatingHours = operatingHours; }
        public String getOperationalStatus() { return operationalStatus; }
        public void setOperationalStatus(String operationalStatus) { this.operationalStatus = operationalStatus; }
        public BigDecimal getDailyCashLimit() { return dailyCashLimit; }
        public void setDailyCashLimit(BigDecimal dailyCashLimit) { this.dailyCashLimit = dailyCashLimit; }
        public BigDecimal getHighValueTxnThreshold() { return highValueTxnThreshold; }
        public void setHighValueTxnThreshold(BigDecimal highValueTxnThreshold) { this.highValueTxnThreshold = highValueTxnThreshold; }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
    }

    public static class ApprovalDecisionRequest {
        @NotBlank(message = "Decision status is required (APPROVED, REJECTED, UNDER_REVIEW, ESCALATED, CANCELLED)")
        private String decision;

        @NotBlank(message = "A documented reason is required for approval governance")
        @Size(min = 5, max = 500)
        private String reason;

        private String escalateTo;

        public String getDecision() { return decision; }
        public void setDecision(String decision) { this.decision = decision; }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
        public String getEscalateTo() { return escalateTo; }
        public void setEscalateTo(String escalateTo) { this.escalateTo = escalateTo; }
    }

    public static class CreateApprovalRequest {
        @NotBlank
        private String requestType;
        @NotBlank
        private String targetEntityType;
        @NotBlank
        private String targetEntityRef;
        private String customerNumber;
        private String accountNumber;
        private BigDecimal amount;
        private String riskLevel;
        @NotBlank
        @Size(min = 5, max = 500)
        private String notes;
        private String supportingDocRef;

        public String getRequestType() { return requestType; }
        public void setRequestType(String requestType) { this.requestType = requestType; }
        public String getTargetEntityType() { return targetEntityType; }
        public void setTargetEntityType(String targetEntityType) { this.targetEntityType = targetEntityType; }
        public String getTargetEntityRef() { return targetEntityRef; }
        public void setTargetEntityRef(String targetEntityRef) { this.targetEntityRef = targetEntityRef; }
        public String getCustomerNumber() { return customerNumber; }
        public void setCustomerNumber(String customerNumber) { this.customerNumber = customerNumber; }
        public String getAccountNumber() { return accountNumber; }
        public void setAccountNumber(String accountNumber) { this.accountNumber = accountNumber; }
        public BigDecimal getAmount() { return amount; }
        public void setAmount(BigDecimal amount) { this.amount = amount; }
        public String getRiskLevel() { return riskLevel; }
        public void setRiskLevel(String riskLevel) { this.riskLevel = riskLevel; }
        public String getNotes() { return notes; }
        public void setNotes(String notes) { this.notes = notes; }
        public String getSupportingDocRef() { return supportingDocRef; }
        public void setSupportingDocRef(String supportingDocRef) { this.supportingDocRef = supportingDocRef; }
    }

    public static class EmployeeAssignRequest {
        @NotBlank
        private String employeeUsername;
        @NotBlank
        private String targetType; // CUSTOMER | LOAN | COMPLAINT
        @NotBlank
        private String targetRef;
        private String priority;
        @NotBlank
        private String notes;

        public String getEmployeeUsername() { return employeeUsername; }
        public void setEmployeeUsername(String employeeUsername) { this.employeeUsername = employeeUsername; }
        public String getTargetType() { return targetType; }
        public void setTargetType(String targetType) { this.targetType = targetType; }
        public String getTargetRef() { return targetRef; }
        public void setTargetRef(String targetRef) { this.targetRef = targetRef; }
        public String getPriority() { return priority; }
        public void setPriority(String priority) { this.priority = priority; }
        public String getNotes() { return notes; }
        public void setNotes(String notes) { this.notes = notes; }
    }

    public static class SuspensionRequest {
        @NotBlank
        @Size(min = 5, max = 500)
        private String reason;
        private String actionType = "EMPLOYEE_SUSPENSION";

        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
        public String getActionType() { return actionType; }
        public void setActionType(String actionType) { this.actionType = actionType; }
    }

    public static class FraudEscalateRequest {
        @NotBlank
        @Size(min = 5, max = 500)
        private String notes;
        private String actionType = "ESCALATE"; // ACKNOWLEDGE | ESCALATE
        private String priority = "HIGH";
        private String escalatedTo = "FRAUD_INVESTIGATION_HQ";

        public String getNotes() { return notes; }
        public void setNotes(String notes) { this.notes = notes; }
        public String getActionType() { return actionType; }
        public void setActionType(String actionType) { this.actionType = actionType; }
        public String getPriority() { return priority; }
        public void setPriority(String priority) { this.priority = priority; }
        public String getEscalatedTo() { return escalatedTo; }
        public void setEscalatedTo(String escalatedTo) { this.escalatedTo = escalatedTo; }
    }

    public static class ReasonNoteRequest {
        @NotBlank
        @Size(min = 5, max = 500)
        private String reason;
        private String status;
        private String assignedTo;

        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        public String getAssignedTo() { return assignedTo; }
        public void setAssignedTo(String assignedTo) { this.assignedTo = assignedTo; }
    }
}
