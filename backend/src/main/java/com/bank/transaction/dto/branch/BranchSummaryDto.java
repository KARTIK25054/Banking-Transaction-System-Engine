package com.bank.transaction.dto.branch;

import java.math.BigDecimal;

public class BranchSummaryDto {
    private Long id;
    private String branchCode;
    private String branchName;
    private String city;
    private String ifscCode;
    private String status;
    private String operatingHours;
    private String operationalStatus;
    private BigDecimal vaultCashBalance;
    private BigDecimal dailyCashLimit;
    private BigDecimal highValueTxnThreshold;
    private BigDecimal delegatedLoanApprovalLimit;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getBranchCode() { return branchCode; }
    public void setBranchCode(String branchCode) { this.branchCode = branchCode; }
    public String getBranchName() { return branchName; }
    public void setBranchName(String branchName) { this.branchName = branchName; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getIfscCode() { return ifscCode; }
    public void setIfscCode(String ifscCode) { this.ifscCode = ifscCode; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getOperatingHours() { return operatingHours; }
    public void setOperatingHours(String operatingHours) { this.operatingHours = operatingHours; }
    public String getOperationalStatus() { return operationalStatus; }
    public void setOperationalStatus(String operationalStatus) { this.operationalStatus = operationalStatus; }
    public BigDecimal getVaultCashBalance() { return vaultCashBalance; }
    public void setVaultCashBalance(BigDecimal vaultCashBalance) { this.vaultCashBalance = vaultCashBalance; }
    public BigDecimal getDailyCashLimit() { return dailyCashLimit; }
    public void setDailyCashLimit(BigDecimal dailyCashLimit) { this.dailyCashLimit = dailyCashLimit; }
    public BigDecimal getHighValueTxnThreshold() { return highValueTxnThreshold; }
    public void setHighValueTxnThreshold(BigDecimal highValueTxnThreshold) { this.highValueTxnThreshold = highValueTxnThreshold; }
    public BigDecimal getDelegatedLoanApprovalLimit() { return delegatedLoanApprovalLimit; }
    public void setDelegatedLoanApprovalLimit(BigDecimal delegatedLoanApprovalLimit) { this.delegatedLoanApprovalLimit = delegatedLoanApprovalLimit; }
}
