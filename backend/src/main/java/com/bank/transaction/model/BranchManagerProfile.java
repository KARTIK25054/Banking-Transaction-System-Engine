package com.bank.transaction.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "branch_manager_profiles")
public class BranchManagerProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "employee_id", nullable = false, unique = true, length = 32)
    private String employeeId;

    @Column(name = "manager_id", nullable = false, unique = true, length = 32)
    private String managerId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "branch_id", nullable = false)
    private Branch branch;

    @Column(nullable = false, length = 80)
    private String department = "Branch Operations & Supervision";

    @Column(name = "employment_status", nullable = false, length = 25)
    private String employmentStatus = "ACTIVE";

    @Column(name = "shift_status", nullable = false, length = 25)
    private String shiftStatus = "ON_SHIFT";

    @Column(name = "delegated_txn_limit", nullable = false, precision = 15, scale = 2)
    private BigDecimal delegatedTxnLimit = new BigDecimal("500000.00");

    @Column(name = "delegated_loan_limit", nullable = false, precision = 15, scale = 2)
    private BigDecimal delegatedLoanLimit = new BigDecimal("1000000.00");

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = OffsetDateTime.now();

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = OffsetDateTime.now();
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public String getEmployeeId() { return employeeId; }
    public void setEmployeeId(String employeeId) { this.employeeId = employeeId; }
    public String getManagerId() { return managerId; }
    public void setManagerId(String managerId) { this.managerId = managerId; }
    public Branch getBranch() { return branch; }
    public void setBranch(Branch branch) { this.branch = branch; }
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    public String getEmploymentStatus() { return employmentStatus; }
    public void setEmploymentStatus(String employmentStatus) { this.employmentStatus = employmentStatus; }
    public String getShiftStatus() { return shiftStatus; }
    public void setShiftStatus(String shiftStatus) { this.shiftStatus = shiftStatus; }
    public BigDecimal getDelegatedTxnLimit() { return delegatedTxnLimit; }
    public void setDelegatedTxnLimit(BigDecimal delegatedTxnLimit) { this.delegatedTxnLimit = delegatedTxnLimit; }
    public BigDecimal getDelegatedLoanLimit() { return delegatedLoanLimit; }
    public void setDelegatedLoanLimit(BigDecimal delegatedLoanLimit) { this.delegatedLoanLimit = delegatedLoanLimit; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}
