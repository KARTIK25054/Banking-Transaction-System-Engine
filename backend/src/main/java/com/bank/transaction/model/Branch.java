package com.bank.transaction.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "branches")
public class Branch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "branch_code", nullable = false, unique = true, length = 20)
    private String branchCode;

    @Column(name = "branch_name", nullable = false, length = 120)
    private String branchName;

    @Column(nullable = false, length = 80)
    private String city;

    @Column(name = "ifsc_code", nullable = false, unique = true, length = 20)
    private String ifscCode;

    @Column(nullable = false, length = 20)
    private String status = "ACTIVE";

    @Column(name = "operating_hours", nullable = false, length = 80)
    private String operatingHours = "Mon-Fri 09:30 - 16:30, Sat 09:30 - 13:00";

    @Column(name = "operational_status", nullable = false, length = 30)
    private String operationalStatus = "OPEN";

    @Column(name = "vault_cash_balance", nullable = false, precision = 15, scale = 2)
    private BigDecimal vaultCashBalance = new BigDecimal("2500000.00");

    @Column(name = "daily_cash_limit", nullable = false, precision = 15, scale = 2)
    private BigDecimal dailyCashLimit = new BigDecimal("5000000.00");

    @Column(name = "high_value_txn_threshold", nullable = false, precision = 15, scale = 2)
    private BigDecimal highValueTxnThreshold = new BigDecimal("200000.00");

    @Column(name = "delegated_loan_approval_limit", nullable = false, precision = 15, scale = 2)
    private BigDecimal delegatedLoanApprovalLimit = new BigDecimal("1000000.00");

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt = OffsetDateTime.now();

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = OffsetDateTime.now();
    }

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
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime createdAt) { this.createdAt = createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
}
