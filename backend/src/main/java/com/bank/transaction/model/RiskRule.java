package com.bank.transaction.model;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "risk_rules")
public class RiskRule {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "rule_code", nullable = false, unique = true, length = 50)
    private String ruleCode;

    @Column(name = "rule_name", nullable = false, length = 120)
    private String ruleName;

    @Column(nullable = false, length = 500)
    private String description;

    @Column(name = "detection_category", nullable = false, length = 60)
    private String detectionCategory;

    @Column(nullable = false, length = 20)
    private String severity = "HIGH";

    @Column(name = "threshold_summary", nullable = false, length = 255)
    private String thresholdSummary;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(name = "rule_owner", nullable = false, length = 60)
    private String ruleOwner;

    @Column(name = "updated_by", nullable = false, length = 50)
    private String updatedBy;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = OffsetDateTime.now();

    public Long getId() { return id; }
    public String getRuleCode() { return ruleCode; }
    public String getRuleName() { return ruleName; }
    public String getDescription() { return description; }
    public String getDetectionCategory() { return detectionCategory; }
    public String getSeverity() { return severity; }
    public String getThresholdSummary() { return thresholdSummary; }
    public void setThresholdSummary(String thresholdSummary) { this.thresholdSummary = thresholdSummary; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getRuleOwner() { return ruleOwner; }
    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
}
