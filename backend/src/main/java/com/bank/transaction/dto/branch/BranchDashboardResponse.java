package com.bank.transaction.dto.branch;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public class BranchDashboardResponse {
    private BranchSummaryDto branchInfo;
    private BranchManagerProfileDto managerProfile;

    // 10 Mandatory KPI Summary Cards
    private long totalBranchCustomers;
    private long totalActiveAccounts;
    private BigDecimal totalBranchDeposits;
    private BigDecimal totalBranchWithdrawals;
    private long totalTransactionsToday;
    private long totalActiveLoans;
    private long pendingLoanApplications;
    private long pendingApprovals;
    private long totalBranchEmployees;
    private BigDecimal branchCashPosition;

    // Additional compliance & operational KPIs
    private long kycPendingCount;
    private long openComplaintsCount;
    private long openFraudAlertsCount;
    private long overdueLoansCount;

    // 8 Chart Datasets (backed by real DB aggregates)
    private List<Map<String, Object>> dailyTransactionVolumeChart;
    private List<Map<String, Object>> monthlyDepositsVsWithdrawalsChart;
    private List<Map<String, Object>> loanPortfolioDistributionChart;
    private List<Map<String, Object>> customerGrowthChart;
    private List<Map<String, Object>> transactionTypeDistributionChart;
    private List<Map<String, Object>> employeePerformanceChart;
    private List<Map<String, Object>> loanRepaymentOverdueChart;
    private List<Map<String, Object>> branchCashPositionTrendChart;

    // 8 Operational Panels
    private List<Map<String, Object>> recentTransactions;
    private List<BranchApprovalDto> pendingApprovalQueue;
    private List<Map<String, Object>> latestFraudAlerts;
    private List<BranchEmployeeDto> branchEmployees;
    private List<Map<String, Object>> tellerCashPositions;
    private List<Map<String, Object>> loanApplicationsAwaitingReview;
    private List<Map<String, Object>> complaintsRequiringAttention;
    private List<Map<String, Object>> cashReconciliationStatuses;

    public BranchSummaryDto getBranchInfo() { return branchInfo; }
    public void setBranchInfo(BranchSummaryDto branchInfo) { this.branchInfo = branchInfo; }
    public BranchManagerProfileDto getManagerProfile() { return managerProfile; }
    public void setManagerProfile(BranchManagerProfileDto managerProfile) { this.managerProfile = managerProfile; }
    public long getTotalBranchCustomers() { return totalBranchCustomers; }
    public void setTotalBranchCustomers(long totalBranchCustomers) { this.totalBranchCustomers = totalBranchCustomers; }
    public long getTotalActiveAccounts() { return totalActiveAccounts; }
    public void setTotalActiveAccounts(long totalActiveAccounts) { this.totalActiveAccounts = totalActiveAccounts; }
    public BigDecimal getTotalBranchDeposits() { return totalBranchDeposits; }
    public void setTotalBranchDeposits(BigDecimal totalBranchDeposits) { this.totalBranchDeposits = totalBranchDeposits; }
    public BigDecimal getTotalBranchWithdrawals() { return totalBranchWithdrawals; }
    public void setTotalBranchWithdrawals(BigDecimal totalBranchWithdrawals) { this.totalBranchWithdrawals = totalBranchWithdrawals; }
    public long getTotalTransactionsToday() { return totalTransactionsToday; }
    public void setTotalTransactionsToday(long totalTransactionsToday) { this.totalTransactionsToday = totalTransactionsToday; }
    public long getTotalActiveLoans() { return totalActiveLoans; }
    public void setTotalActiveLoans(long totalActiveLoans) { this.totalActiveLoans = totalActiveLoans; }
    public long getPendingLoanApplications() { return pendingLoanApplications; }
    public void setPendingLoanApplications(long pendingLoanApplications) { this.pendingLoanApplications = pendingLoanApplications; }
    public long getPendingApprovals() { return pendingApprovals; }
    public void setPendingApprovals(long pendingApprovals) { this.pendingApprovals = pendingApprovals; }
    public long getTotalBranchEmployees() { return totalBranchEmployees; }
    public void setTotalBranchEmployees(long totalBranchEmployees) { this.totalBranchEmployees = totalBranchEmployees; }
    public BigDecimal getBranchCashPosition() { return branchCashPosition; }
    public void setBranchCashPosition(BigDecimal branchCashPosition) { this.branchCashPosition = branchCashPosition; }
    public long getKycPendingCount() { return kycPendingCount; }
    public void setKycPendingCount(long kycPendingCount) { this.kycPendingCount = kycPendingCount; }
    public long getOpenComplaintsCount() { return openComplaintsCount; }
    public void setOpenComplaintsCount(long openComplaintsCount) { this.openComplaintsCount = openComplaintsCount; }
    public long getOpenFraudAlertsCount() { return openFraudAlertsCount; }
    public void setOpenFraudAlertsCount(long openFraudAlertsCount) { this.openFraudAlertsCount = openFraudAlertsCount; }
    public long getOverdueLoansCount() { return overdueLoansCount; }
    public void setOverdueLoansCount(long overdueLoansCount) { this.overdueLoansCount = overdueLoansCount; }
    public List<Map<String, Object>> getDailyTransactionVolumeChart() { return dailyTransactionVolumeChart; }
    public void setDailyTransactionVolumeChart(List<Map<String, Object>> dailyTransactionVolumeChart) { this.dailyTransactionVolumeChart = dailyTransactionVolumeChart; }
    public List<Map<String, Object>> getMonthlyDepositsVsWithdrawalsChart() { return monthlyDepositsVsWithdrawalsChart; }
    public void setMonthlyDepositsVsWithdrawalsChart(List<Map<String, Object>> monthlyDepositsVsWithdrawalsChart) { this.monthlyDepositsVsWithdrawalsChart = monthlyDepositsVsWithdrawalsChart; }
    public List<Map<String, Object>> getLoanPortfolioDistributionChart() { return loanPortfolioDistributionChart; }
    public void setLoanPortfolioDistributionChart(List<Map<String, Object>> loanPortfolioDistributionChart) { this.loanPortfolioDistributionChart = loanPortfolioDistributionChart; }
    public List<Map<String, Object>> getCustomerGrowthChart() { return customerGrowthChart; }
    public void setCustomerGrowthChart(List<Map<String, Object>> customerGrowthChart) { this.customerGrowthChart = customerGrowthChart; }
    public List<Map<String, Object>> getTransactionTypeDistributionChart() { return transactionTypeDistributionChart; }
    public void setTransactionTypeDistributionChart(List<Map<String, Object>> transactionTypeDistributionChart) { this.transactionTypeDistributionChart = transactionTypeDistributionChart; }
    public List<Map<String, Object>> getEmployeePerformanceChart() { return employeePerformanceChart; }
    public void setEmployeePerformanceChart(List<Map<String, Object>> employeePerformanceChart) { this.employeePerformanceChart = employeePerformanceChart; }
    public List<Map<String, Object>> getLoanRepaymentOverdueChart() { return loanRepaymentOverdueChart; }
    public void setLoanRepaymentOverdueChart(List<Map<String, Object>> loanRepaymentOverdueChart) { this.loanRepaymentOverdueChart = loanRepaymentOverdueChart; }
    public List<Map<String, Object>> getBranchCashPositionTrendChart() { return branchCashPositionTrendChart; }
    public void setBranchCashPositionTrendChart(List<Map<String, Object>> branchCashPositionTrendChart) { this.branchCashPositionTrendChart = branchCashPositionTrendChart; }
    public List<Map<String, Object>> getRecentTransactions() { return recentTransactions; }
    public void setRecentTransactions(List<Map<String, Object>> recentTransactions) { this.recentTransactions = recentTransactions; }
    public List<BranchApprovalDto> getPendingApprovalQueue() { return pendingApprovalQueue; }
    public void setPendingApprovalQueue(List<BranchApprovalDto> pendingApprovalQueue) { this.pendingApprovalQueue = pendingApprovalQueue; }
    public List<Map<String, Object>> getLatestFraudAlerts() { return latestFraudAlerts; }
    public void setLatestFraudAlerts(List<Map<String, Object>> latestFraudAlerts) { this.latestFraudAlerts = latestFraudAlerts; }
    public List<BranchEmployeeDto> getBranchEmployees() { return branchEmployees; }
    public void setBranchEmployees(List<BranchEmployeeDto> branchEmployees) { this.branchEmployees = branchEmployees; }
    public List<Map<String, Object>> getTellerCashPositions() { return tellerCashPositions; }
    public void setTellerCashPositions(List<Map<String, Object>> tellerCashPositions) { this.tellerCashPositions = tellerCashPositions; }
    public List<Map<String, Object>> getLoanApplicationsAwaitingReview() { return loanApplicationsAwaitingReview; }
    public void setLoanApplicationsAwaitingReview(List<Map<String, Object>> loanApplicationsAwaitingReview) { this.loanApplicationsAwaitingReview = loanApplicationsAwaitingReview; }
    public List<Map<String, Object>> getComplaintsRequiringAttention() { return complaintsRequiringAttention; }
    public void setComplaintsRequiringAttention(List<Map<String, Object>> complaintsRequiringAttention) { this.complaintsRequiringAttention = complaintsRequiringAttention; }
    public List<Map<String, Object>> getCashReconciliationStatuses() { return cashReconciliationStatuses; }
    public void setCashReconciliationStatuses(List<Map<String, Object>> cashReconciliationStatuses) { this.cashReconciliationStatuses = cashReconciliationStatuses; }
}
