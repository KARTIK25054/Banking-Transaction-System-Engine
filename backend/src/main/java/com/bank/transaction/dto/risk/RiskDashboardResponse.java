package com.bank.transaction.dto.risk;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public class RiskDashboardResponse {
    private RiskAnalystProfileDto analystProfile;
    private String branchCode;
    private String branchName;
    private OffsetDateTime lastRefreshedAt;
    private int refreshIntervalSeconds = 30;

    // 8 Mandatory Summary Cards
    private long totalTransactionsMonitored;
    private long suspiciousTransactions;
    private long criticalRiskAlerts;
    private long highRiskCustomers;
    private long openInvestigations;
    private long pendingRiskReviews;
    private long escalatedCases;
    private long resolvedCases;

    // Previous period deltas (null/0 if insufficient history)
    private long suspiciousDelta;
    private long resolvedDelta;

    // 6 Interactive Chart Datasets
    private List<Map<String, Object>> riskLevelDistribution;
    private List<Map<String, Object>> suspiciousTransactionsOverTime;
    private List<Map<String, Object>> transactionRiskCategories;
    private List<Map<String, Object>> customerRiskDistribution;
    private List<Map<String, Object>> investigationStatusBreakdown;
    private List<Map<String, Object>> monthlyRiskTrend;

    // Operational Tables & Live Polling Feed
    private List<Map<String, Object>> recentRiskAlerts;
    private List<Map<String, Object>> investigationQueue;
    private List<Map<String, Object>> liveMonitoredTransactions;
    private List<Map<String, Object>> suspiciousLoginAttempts;

    public RiskAnalystProfileDto getAnalystProfile() { return analystProfile; }
    public void setAnalystProfile(RiskAnalystProfileDto analystProfile) { this.analystProfile = analystProfile; }
    public String getBranchCode() { return branchCode; }
    public void setBranchCode(String branchCode) { this.branchCode = branchCode; }
    public String getBranchName() { return branchName; }
    public void setBranchName(String branchName) { this.branchName = branchName; }
    public OffsetDateTime getLastRefreshedAt() { return lastRefreshedAt; }
    public void setLastRefreshedAt(OffsetDateTime lastRefreshedAt) { this.lastRefreshedAt = lastRefreshedAt; }
    public int getRefreshIntervalSeconds() { return refreshIntervalSeconds; }
    public void setRefreshIntervalSeconds(int refreshIntervalSeconds) { this.refreshIntervalSeconds = refreshIntervalSeconds; }
    public long getTotalTransactionsMonitored() { return totalTransactionsMonitored; }
    public void setTotalTransactionsMonitored(long totalTransactionsMonitored) { this.totalTransactionsMonitored = totalTransactionsMonitored; }
    public long getSuspiciousTransactions() { return suspiciousTransactions; }
    public void setSuspiciousTransactions(long suspiciousTransactions) { this.suspiciousTransactions = suspiciousTransactions; }
    public long getCriticalRiskAlerts() { return criticalRiskAlerts; }
    public void setCriticalRiskAlerts(long criticalRiskAlerts) { this.criticalRiskAlerts = criticalRiskAlerts; }
    public long getHighRiskCustomers() { return highRiskCustomers; }
    public void setHighRiskCustomers(long highRiskCustomers) { this.highRiskCustomers = highRiskCustomers; }
    public long getOpenInvestigations() { return openInvestigations; }
    public void setOpenInvestigations(long openInvestigations) { this.openInvestigations = openInvestigations; }
    public long getPendingRiskReviews() { return pendingRiskReviews; }
    public void setPendingRiskReviews(long pendingRiskReviews) { this.pendingRiskReviews = pendingRiskReviews; }
    public long getEscalatedCases() { return escalatedCases; }
    public void setEscalatedCases(long escalatedCases) { this.escalatedCases = escalatedCases; }
    public long getResolvedCases() { return resolvedCases; }
    public void setResolvedCases(long resolvedCases) { this.resolvedCases = resolvedCases; }
    public long getSuspiciousDelta() { return suspiciousDelta; }
    public void setSuspiciousDelta(long suspiciousDelta) { this.suspiciousDelta = suspiciousDelta; }
    public long getResolvedDelta() { return resolvedDelta; }
    public void setResolvedDelta(long resolvedDelta) { this.resolvedDelta = resolvedDelta; }
    public List<Map<String, Object>> getRiskLevelDistribution() { return riskLevelDistribution; }
    public void setRiskLevelDistribution(List<Map<String, Object>> riskLevelDistribution) { this.riskLevelDistribution = riskLevelDistribution; }
    public List<Map<String, Object>> getSuspiciousTransactionsOverTime() { return suspiciousTransactionsOverTime; }
    public void setSuspiciousTransactionsOverTime(List<Map<String, Object>> suspiciousTransactionsOverTime) { this.suspiciousTransactionsOverTime = suspiciousTransactionsOverTime; }
    public List<Map<String, Object>> getTransactionRiskCategories() { return transactionRiskCategories; }
    public void setTransactionRiskCategories(List<Map<String, Object>> transactionRiskCategories) { this.transactionRiskCategories = transactionRiskCategories; }
    public List<Map<String, Object>> getCustomerRiskDistribution() { return customerRiskDistribution; }
    public void setCustomerRiskDistribution(List<Map<String, Object>> customerRiskDistribution) { this.customerRiskDistribution = customerRiskDistribution; }
    public List<Map<String, Object>> getInvestigationStatusBreakdown() { return investigationStatusBreakdown; }
    public void setInvestigationStatusBreakdown(List<Map<String, Object>> investigationStatusBreakdown) { this.investigationStatusBreakdown = investigationStatusBreakdown; }
    public List<Map<String, Object>> getMonthlyRiskTrend() { return monthlyRiskTrend; }
    public void setMonthlyRiskTrend(List<Map<String, Object>> monthlyRiskTrend) { this.monthlyRiskTrend = monthlyRiskTrend; }
    public List<Map<String, Object>> getRecentRiskAlerts() { return recentRiskAlerts; }
    public void setRecentRiskAlerts(List<Map<String, Object>> recentRiskAlerts) { this.recentRiskAlerts = recentRiskAlerts; }
    public List<Map<String, Object>> getInvestigationQueue() { return investigationQueue; }
    public void setInvestigationQueue(List<Map<String, Object>> investigationQueue) { this.investigationQueue = investigationQueue; }
    public List<Map<String, Object>> getLiveMonitoredTransactions() { return liveMonitoredTransactions; }
    public void setLiveMonitoredTransactions(List<Map<String, Object>> liveMonitoredTransactions) { this.liveMonitoredTransactions = liveMonitoredTransactions; }
    public List<Map<String, Object>> getSuspiciousLoginAttempts() { return suspiciousLoginAttempts; }
    public void setSuspiciousLoginAttempts(List<Map<String, Object>> suspiciousLoginAttempts) { this.suspiciousLoginAttempts = suspiciousLoginAttempts; }
}
