package com.bank.transaction.model;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "customer_risk_profiles")
public class CustomerRiskProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false, unique = true)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "branch_id", nullable = false)
    private Branch branch;

    @Column(name = "risk_score", nullable = false)
    private int riskScore = 15;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level", nullable = false, length = 20)
    private RiskLevel riskLevel = RiskLevel.LOW;

    @Column(name = "kyc_risk_score", nullable = false)
    private int kycRiskScore = 0;

    @Column(name = "velocity_risk_score", nullable = false)
    private int velocityRiskScore = 0;

    @Column(name = "amount_anomaly_score", nullable = false)
    private int amountAnomalyScore = 0;

    @Column(name = "failed_txn_score", nullable = false)
    private int failedTxnScore = 0;

    @Column(name = "alert_history_score", nullable = false)
    private int alertHistoryScore = 0;

    @Column(name = "login_anomaly_score", nullable = false)
    private int loginAnomalyScore = 0;

    @Column(name = "explainable_factors", nullable = false, columnDefinition = "TEXT")
    private String explainableFactors;

    @Column(name = "assessed_by", nullable = false, length = 50)
    private String assessedBy;

    @Column(name = "assessed_at", nullable = false)
    private OffsetDateTime assessedAt = OffsetDateTime.now();

    public Long getId() { return id; }
    public Customer getCustomer() { return customer; }
    public void setCustomer(Customer customer) { this.customer = customer; }
    public Branch getBranch() { return branch; }
    public void setBranch(Branch branch) { this.branch = branch; }
    public int getRiskScore() { return riskScore; }
    public void setRiskScore(int riskScore) { this.riskScore = riskScore; }
    public RiskLevel getRiskLevel() { return riskLevel; }
    public void setRiskLevel(RiskLevel riskLevel) { this.riskLevel = riskLevel; }
    public int getKycRiskScore() { return kycRiskScore; }
    public void setKycRiskScore(int kycRiskScore) { this.kycRiskScore = kycRiskScore; }
    public int getVelocityRiskScore() { return velocityRiskScore; }
    public void setVelocityRiskScore(int velocityRiskScore) { this.velocityRiskScore = velocityRiskScore; }
    public int getAmountAnomalyScore() { return amountAnomalyScore; }
    public void setAmountAnomalyScore(int amountAnomalyScore) { this.amountAnomalyScore = amountAnomalyScore; }
    public int getFailedTxnScore() { return failedTxnScore; }
    public void setFailedTxnScore(int failedTxnScore) { this.failedTxnScore = failedTxnScore; }
    public int getAlertHistoryScore() { return alertHistoryScore; }
    public void setAlertHistoryScore(int alertHistoryScore) { this.alertHistoryScore = alertHistoryScore; }
    public int getLoginAnomalyScore() { return loginAnomalyScore; }
    public void setLoginAnomalyScore(int loginAnomalyScore) { this.loginAnomalyScore = loginAnomalyScore; }
    public String getExplainableFactors() { return explainableFactors; }
    public void setExplainableFactors(String explainableFactors) { this.explainableFactors = explainableFactors; }
    public String getAssessedBy() { return assessedBy; }
    public void setAssessedBy(String assessedBy) { this.assessedBy = assessedBy; }
    public OffsetDateTime getAssessedAt() { return assessedAt; }
    public void setAssessedAt(OffsetDateTime assessedAt) { this.assessedAt = assessedAt; }
}
