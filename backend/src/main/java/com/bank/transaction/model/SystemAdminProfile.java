package com.bank.transaction.model;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "system_admin_profiles")
public class SystemAdminProfile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "employee_id", nullable = false, unique = true, length = 32)
    private String employeeId;

    @Column(name = "admin_id", nullable = false, unique = true, length = 32)
    private String adminId;

    @Column(nullable = false, length = 80)
    private String department = "Enterprise Platform Operations & Cybersecurity";

    @Column(name = "admin_tier", nullable = false, length = 40)
    private String adminTier = "DELEGATED_SYSTEM_ADMIN";

    @Column(name = "mfa_enforced", nullable = false)
    private boolean mfaEnforced = true;

    @Column(name = "is_primary_admin", nullable = false)
    private boolean primaryAdmin = false;

    @Column(name = "shift_status", nullable = false, length = 25)
    private String shiftStatus = "ON_SHIFT";

    @Column(name = "delegated_notes", length = 500)
    private String delegatedNotes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = OffsetDateTime.now();

    @PreUpdate
    public void preUpdate() { this.updatedAt = OffsetDateTime.now(); }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public String getEmployeeId() { return employeeId; }
    public void setEmployeeId(String employeeId) { this.employeeId = employeeId; }
    public String getAdminId() { return adminId; }
    public void setAdminId(String adminId) { this.adminId = adminId; }
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    public String getAdminTier() { return adminTier; }
    public void setAdminTier(String adminTier) { this.adminTier = adminTier; }
    public boolean isMfaEnforced() { return mfaEnforced; }
    public void setMfaEnforced(boolean mfaEnforced) { this.mfaEnforced = mfaEnforced; }
    public boolean isPrimaryAdmin() { return primaryAdmin; }
    public void setPrimaryAdmin(boolean primaryAdmin) { this.primaryAdmin = primaryAdmin; }
    public String getShiftStatus() { return shiftStatus; }
    public void setShiftStatus(String shiftStatus) { this.shiftStatus = shiftStatus; }
    public String getDelegatedNotes() { return delegatedNotes; }
    public void setDelegatedNotes(String delegatedNotes) { this.delegatedNotes = delegatedNotes; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}
