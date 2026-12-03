package com.bank.transaction.dto.branch;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public class BranchApprovalDto {
    private String approvalRef;
    private String sourceQueue; // BRANCH | TELLER | SERVICE_REQUEST | REVERSAL | LOAN
    private String requestType;
    private String initiatedBy;
    private String customerNumber;
    private String accountNumber;
    private String branchCode;
    private BigDecimal amount;
    private String riskLevel;
    private String status;
    private String submittedNotes;
    private String supportingDocRef;
    private String reviewedBy;
    private String decisionReason;
    private String escalatedTo;
    private boolean selfSubmitted;
    private boolean exceedsDelegatedLimit;
    private OffsetDateTime createdAt;
    private OffsetDateTime reviewedAt;

    public String getApprovalRef() { return approvalRef; }
    public void setApprovalRef(String approvalRef) { this.approvalRef = approvalRef; }
    public String getSourceQueue() { return sourceQueue; }
    public void setSourceQueue(String sourceQueue) { this.sourceQueue = sourceQueue; }
    public String getRequestType() { return requestType; }
    public void setRequestType(String requestType) { this.requestType = requestType; }
    public String getInitiatedBy() { return initiatedBy; }
    public void setInitiatedBy(String initiatedBy) { this.initiatedBy = initiatedBy; }
    public String getCustomerNumber() { return customerNumber; }
    public void setCustomerNumber(String customerNumber) { this.customerNumber = customerNumber; }
    public String getAccountNumber() { return accountNumber; }
    public void setAccountNumber(String accountNumber) { this.accountNumber = accountNumber; }
    public String getBranchCode() { return branchCode; }
    public void setBranchCode(String branchCode) { this.branchCode = branchCode; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getRiskLevel() { return riskLevel; }
    public void setRiskLevel(String riskLevel) { this.riskLevel = riskLevel; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getSubmittedNotes() { return submittedNotes; }
    public void setSubmittedNotes(String submittedNotes) { this.submittedNotes = submittedNotes; }
    public String getSupportingDocRef() { return supportingDocRef; }
    public void setSupportingDocRef(String supportingDocRef) { this.supportingDocRef = supportingDocRef; }
    public String getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(String reviewedBy) { this.reviewedBy = reviewedBy; }
    public String getDecisionReason() { return decisionReason; }
    public void setDecisionReason(String decisionReason) { this.decisionReason = decisionReason; }
    public String getEscalatedTo() { return escalatedTo; }
    public void setEscalatedTo(String escalatedTo) { this.escalatedTo = escalatedTo; }
    public boolean isSelfSubmitted() { return selfSubmitted; }
    public void setSelfSubmitted(boolean selfSubmitted) { this.selfSubmitted = selfSubmitted; }
    public boolean isExceedsDelegatedLimit() { return exceedsDelegatedLimit; }
    public void setExceedsDelegatedLimit(boolean exceedsDelegatedLimit) { this.exceedsDelegatedLimit = exceedsDelegatedLimit; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime createdAt) { this.createdAt = createdAt; }
    public OffsetDateTime getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(OffsetDateTime reviewedAt) { this.reviewedAt = reviewedAt; }
}
