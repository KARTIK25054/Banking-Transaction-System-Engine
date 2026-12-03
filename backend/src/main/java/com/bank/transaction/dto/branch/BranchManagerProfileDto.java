package com.bank.transaction.dto.branch;

import java.math.BigDecimal;
import java.util.List;

public class BranchManagerProfileDto {
    private String username;
    private String email;
    private String employeeId;
    private String managerId;
    private String branchCode;
    private String branchName;
    private String city;
    private String ifscCode;
    private String department;
    private String employmentStatus;
    private String shiftStatus;
    private BigDecimal delegatedTxnLimit;
    private BigDecimal delegatedLoanLimit;
    private List<String> roles;
    private List<String> permissions;

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getEmployeeId() { return employeeId; }
    public void setEmployeeId(String employeeId) { this.employeeId = employeeId; }
    public String getManagerId() { return managerId; }
    public void setManagerId(String managerId) { this.managerId = managerId; }
    public String getBranchCode() { return branchCode; }
    public void setBranchCode(String branchCode) { this.branchCode = branchCode; }
    public String getBranchName() { return branchName; }
    public void setBranchName(String branchName) { this.branchName = branchName; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getIfscCode() { return ifscCode; }
    public void setIfscCode(String ifscCode) { this.ifscCode = ifscCode; }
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
    public List<String> getRoles() { return roles; }
    public void setRoles(List<String> roles) { this.roles = roles; }
    public List<String> getPermissions() { return permissions; }
    public void setPermissions(List<String> permissions) { this.permissions = permissions; }
}
