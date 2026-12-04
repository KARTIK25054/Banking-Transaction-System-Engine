package com.bank.transaction.dto;

import java.util.List;

public class UserProfileResponse {

    private Long id;
    private String username;
    private String email;
    private boolean enabled;
    private List<String> roles;
    private List<String> permissions;
    private Long customerId;
    private String customerNumber;
    private String employeeId;
    private String tellerId;
    private String officerId;
    private String managerId;
    private String analystId;
    private String systemAdminId;
    private String adminTier;
    private String department;
    private String branchCode;
    private String branchName;
    private String drawerCode;
    private String shiftStatus;
    private java.math.BigDecimal delegatedTxnLimit;
    private java.math.BigDecimal delegatedLoanLimit;

    public UserProfileResponse() {}

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public List<String> getRoles() {
        return roles;
    }

    public void setRoles(List<String> roles) {
        this.roles = roles;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public void setCustomerId(Long customerId) {
        this.customerId = customerId;
    }

    public String getCustomerNumber() {
        return customerNumber;
    }

    public void setCustomerNumber(String customerNumber) {
        this.customerNumber = customerNumber;
    }

    public List<String> getPermissions() { return permissions; }
    public void setPermissions(List<String> permissions) { this.permissions = permissions; }
    public String getEmployeeId() { return employeeId; }
    public void setEmployeeId(String employeeId) { this.employeeId = employeeId; }
    public String getTellerId() { return tellerId; }
    public void setTellerId(String tellerId) { this.tellerId = tellerId; }
    public String getOfficerId() { return officerId; }
    public void setOfficerId(String officerId) { this.officerId = officerId; }
    public String getManagerId() { return managerId; }
    public void setManagerId(String managerId) { this.managerId = managerId; }
    public String getAnalystId() { return analystId; }
    public void setAnalystId(String analystId) { this.analystId = analystId; }
    public String getSystemAdminId() { return systemAdminId; }
    public void setSystemAdminId(String systemAdminId) { this.systemAdminId = systemAdminId; }
    public String getAdminTier() { return adminTier; }
    public void setAdminTier(String adminTier) { this.adminTier = adminTier; }
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    public String getBranchCode() { return branchCode; }
    public void setBranchCode(String branchCode) { this.branchCode = branchCode; }
    public String getBranchName() { return branchName; }
    public void setBranchName(String branchName) { this.branchName = branchName; }
    public String getDrawerCode() { return drawerCode; }
    public void setDrawerCode(String drawerCode) { this.drawerCode = drawerCode; }
    public String getShiftStatus() { return shiftStatus; }
    public void setShiftStatus(String shiftStatus) { this.shiftStatus = shiftStatus; }
    public java.math.BigDecimal getDelegatedTxnLimit() { return delegatedTxnLimit; }
    public void setDelegatedTxnLimit(java.math.BigDecimal delegatedTxnLimit) { this.delegatedTxnLimit = delegatedTxnLimit; }
    public java.math.BigDecimal getDelegatedLoanLimit() { return delegatedLoanLimit; }
    public void setDelegatedLoanLimit(java.math.BigDecimal delegatedLoanLimit) { this.delegatedLoanLimit = delegatedLoanLimit; }
}
