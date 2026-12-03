package com.bank.transaction.model;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "fraud_alert_escalations")
public class FraudAlertEscalation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "escalation_ref", nullable = false, unique = true, length = 50)
    private String escalationRef;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fraud_alert_id", nullable = false)
    private FraudAlert fraudAlert;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "branch_id", nullable = false)
    private Branch branch;

    @Column(name = "action_type", nullable = false, length = 30)
    private String actionType = "ESCALATE";

    @Column(name = "escalated_by", nullable = false, length = 50)
    private String escalatedBy;

    @Column(name = "escalated_to", nullable = false, length = 60)
    private String escalatedTo = "FRAUD_INVESTIGATION_HQ";

    @Column(nullable = false, length = 20)
    private String priority = "HIGH";

    @Column(nullable = false, length = 1000)
    private String notes;

    @Column(nullable = false, length = 25)
    private String status = "OPEN";

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    public Long getId() { return id; }
    public String getEscalationRef() { return escalationRef; }
    public void setEscalationRef(String escalationRef) { this.escalationRef = escalationRef; }
    public FraudAlert getFraudAlert() { return fraudAlert; }
    public void setFraudAlert(FraudAlert fraudAlert) { this.fraudAlert = fraudAlert; }
    public Branch getBranch() { return branch; }
    public void setBranch(Branch branch) { this.branch = branch; }
    public String getActionType() { return actionType; }
    public void setActionType(String actionType) { this.actionType = actionType; }
    public String getEscalatedBy() { return escalatedBy; }
    public void setEscalatedBy(String escalatedBy) { this.escalatedBy = escalatedBy; }
    public String getEscalatedTo() { return escalatedTo; }
    public void setEscalatedTo(String escalatedTo) { this.escalatedTo = escalatedTo; }
    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
