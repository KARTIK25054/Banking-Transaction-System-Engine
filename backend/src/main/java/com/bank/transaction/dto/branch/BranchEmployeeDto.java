package com.bank.transaction.dto.branch;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public class BranchEmployeeDto {
    private String username;
    private String email;
    private String employeeId;
    private String staffCode;
    private String role;
    private String department;
    private String branchCode;
    private String employmentStatus;
    private String shiftStatus;
    private String drawerCode;
    private BigDecimal currentDrawerBalance;
    private long activeWorkloadCount;
    private long transactionsProcessed;
    private BigDecimal volumeHandled;
    private long loansManaged;
    private OffsetDateTime lastActivityAt;

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getEmployeeId() { return employeeId; }
    public void setEmployeeId(String employeeId) { this.employeeId = employeeId; }
    public String getStaffCode() { return staffCode; }
    public void setStaffCode(String staffCode) { this.staffCode = staffCode; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    public String getBranchCode() { return branchCode; }
    public void setBranchCode(String branchCode) { this.branchCode = branchCode; }
    public String getEmploymentStatus() { return employmentStatus; }
    public void setEmploymentStatus(String employmentStatus) { this.employmentStatus = employmentStatus; }
    public String getShiftStatus() { return shiftStatus; }
    public void setShiftStatus(String shiftStatus) { this.shiftStatus = shiftStatus; }
    public String getDrawerCode() { return drawerCode; }
    public void setDrawerCode(String drawerCode) { this.drawerCode = drawerCode; }
    public BigDecimal getCurrentDrawerBalance() { return currentDrawerBalance; }
    public void setCurrentDrawerBalance(BigDecimal currentDrawerBalance) { this.currentDrawerBalance = currentDrawerBalance; }
    public long getActiveWorkloadCount() { return activeWorkloadCount; }
    public void setActiveWorkloadCount(long activeWorkloadCount) { this.activeWorkloadCount = activeWorkloadCount; }
    public long getTransactionsProcessed() { return transactionsProcessed; }
    public void setTransactionsProcessed(long transactionsProcessed) { this.transactionsProcessed = transactionsProcessed; }
    public BigDecimal getVolumeHandled() { return volumeHandled; }
    public void setVolumeHandled(BigDecimal volumeHandled) { this.volumeHandled = volumeHandled; }
    public long getLoansManaged() { return loansManaged; }
    public void setLoansManaged(long loansManaged) { this.loansManaged = loansManaged; }
    public OffsetDateTime getLastActivityAt() { return lastActivityAt; }
    public void setLastActivityAt(OffsetDateTime lastActivityAt) { this.lastActivityAt = lastActivityAt; }
}
