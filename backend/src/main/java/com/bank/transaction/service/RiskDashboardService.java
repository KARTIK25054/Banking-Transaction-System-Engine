package com.bank.transaction.service;

import com.bank.transaction.dto.risk.RiskAnalystProfileDto;
import com.bank.transaction.dto.risk.RiskDashboardResponse;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class RiskDashboardService {

    private static final DateTimeFormatter HOUR_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:00");
    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("yyyy-MM");

    private final RiskAccessService accessService;
    private final TransactionRepository transactionRepository;
    private final FraudAlertRepository fraudAlertRepository;
    private final RiskAssessmentRepository riskAssessmentRepository;
    private final AccountRepository accountRepository;
    private final CustomerRiskProfileRepository customerRiskProfileRepository;
    private final RiskInvestigationRepository investigationRepository;
    private final SecurityEventRepository securityEventRepository;

    public RiskDashboardService(RiskAccessService accessService,
                                TransactionRepository transactionRepository,
                                FraudAlertRepository fraudAlertRepository,
                                RiskAssessmentRepository riskAssessmentRepository,
                                AccountRepository accountRepository,
                                CustomerRiskProfileRepository customerRiskProfileRepository,
                                RiskInvestigationRepository investigationRepository,
                                SecurityEventRepository securityEventRepository) {
        this.accessService = accessService;
        this.transactionRepository = transactionRepository;
        this.fraudAlertRepository = fraudAlertRepository;
        this.riskAssessmentRepository = riskAssessmentRepository;
        this.accountRepository = accountRepository;
        this.customerRiskProfileRepository = customerRiskProfileRepository;
        this.investigationRepository = investigationRepository;
        this.securityEventRepository = securityEventRepository;
    }

    @Transactional(readOnly = true)
    public RiskDashboardResponse getDashboard(String username, String branchCodeParam, String timeGranularity) {
        User user = accessService.getUser(username);
        RiskAnalystProfile profile = accessService.requireAnalystProfile(username);
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        Long branchId = branch.getId();

        List<Account> branchAccounts = accountRepository.findByBranchId(branchId);
        Map<Long, Account> accById = branchAccounts.stream().collect(Collectors.toMap(Account::getId, a -> a));
        List<Transaction> branchTxns = transactionRepository.searchBranchTransactions(
                branchId, null, null, null, null, null, PageRequest.of(0, 500)).getContent();

        List<FraudAlert> branchAlerts = fraudAlertRepository.findAll().stream()
                .filter(a -> a.getAccountId() != null && accById.containsKey(a.getAccountId()))
                .sorted(Comparator.comparing(FraudAlert::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());

        List<RiskInvestigation> branchCases = investigationRepository.searchCases(
                branchId, null, "ALL", "ALL", null, PageRequest.of(0, 500)).getContent();

        List<CustomerRiskProfile> custRiskProfiles = customerRiskProfileRepository.findByBranchId(branchId);

        Map<String, RiskAssessment> assessmentsByTxn = new HashMap<>();
        for (RiskAssessment ra : riskAssessmentRepository.findAll()) {
            if (ra.getAccountId() != null && accById.containsKey(ra.getAccountId())) {
                assessmentsByTxn.put(ra.getTransactionId(), ra);
            }
        }

        long suspiciousTxns = assessmentsByTxn.values().stream()
                .filter(ra -> ra.getRiskLevel() == RiskLevel.HIGH || ra.getRiskLevel() == RiskLevel.CRITICAL || ra.getRiskLevel() == RiskLevel.MEDIUM)
                .count();

        long criticalAlerts = branchAlerts.stream()
                .filter(a -> a.getRiskAssessment() != null && a.getRiskAssessment().getRiskLevel() == RiskLevel.CRITICAL)
                .count();

        long highRiskCustomers = custRiskProfiles.stream()
                .filter(c -> c.getRiskLevel() == RiskLevel.HIGH || c.getRiskLevel() == RiskLevel.CRITICAL)
                .count();

        long openInvestigations = branchCases.stream()
                .filter(c -> Set.of("NEW", "ASSIGNED", "UNDER_INVESTIGATION", "AWAITING_INFORMATION").contains(c.getStatus()))
                .count();

        long pendingRiskReviews = branchAlerts.stream()
                .filter(a -> a.getStatus() == FraudAlertStatus.NEW || a.getStatus() == FraudAlertStatus.UNDER_REVIEW)
                .count();

        long escalatedCases = branchCases.stream()
                .filter(c -> "ESCALATED".equalsIgnoreCase(c.getStatus()))
                .count()
                + branchAlerts.stream().filter(a -> a.getStatus() == FraudAlertStatus.ESCALATED).count();

        long resolvedCases = branchCases.stream()
                .filter(c -> "RESOLVED".equalsIgnoreCase(c.getStatus()) || "CLOSED".equalsIgnoreCase(c.getStatus()))
                .count();

        OffsetDateTime sevenDaysAgo = OffsetDateTime.now(ZoneOffset.UTC).minusDays(7);
        long currentWeekAlerts = branchAlerts.stream().filter(a -> a.getCreatedAt() != null && a.getCreatedAt().isAfter(sevenDaysAgo)).count();
        long prevWeekAlerts = branchAlerts.size() - currentWeekAlerts;

        RiskDashboardResponse res = new RiskDashboardResponse();
        res.setAnalystProfile(buildProfileDto(user, profile, branch, accessService.isCrossBranchAuthorized(username)));
        res.setBranchCode(branch.getBranchCode());
        res.setBranchName(branch.getBranchName());
        res.setLastRefreshedAt(OffsetDateTime.now(ZoneOffset.UTC));
        res.setRefreshIntervalSeconds(30);

        res.setTotalTransactionsMonitored(branchTxns.size());
        res.setSuspiciousTransactions(suspiciousTxns);
        res.setCriticalRiskAlerts(criticalAlerts);
        res.setHighRiskCustomers(highRiskCustomers);
        res.setOpenInvestigations(openInvestigations);
        res.setPendingRiskReviews(pendingRiskReviews);
        res.setEscalatedCases(escalatedCases);
        res.setResolvedCases(resolvedCases);
        res.setSuspiciousDelta(currentWeekAlerts - prevWeekAlerts);
        res.setResolvedDelta(resolvedCases);

        // 6 Interactive Charts
        res.setRiskLevelDistribution(buildRiskLevelDistribution(assessmentsByTxn.values()));
        res.setSuspiciousTransactionsOverTime(buildSuspiciousOverTime(branchAlerts, timeGranularity));
        res.setTransactionRiskCategories(buildTransactionCategories(branchAlerts, assessmentsByTxn.values()));
        res.setCustomerRiskDistribution(buildCustomerRiskDistribution(custRiskProfiles));
        res.setInvestigationStatusBreakdown(buildInvestigationStatusChart(branchCases));
        res.setMonthlyRiskTrend(buildMonthlyRiskTrend(branchAlerts, branchCases));

        // Operational Panels & Live Feed
        res.setRecentRiskAlerts(branchAlerts.stream().limit(10).map(a -> toAlertMap(a, accById.get(a.getAccountId()))).collect(Collectors.toList()));
        res.setInvestigationQueue(branchCases.stream().limit(10).map(this::toCaseMap).collect(Collectors.toList()));
        res.setLiveMonitoredTransactions(branchTxns.stream().limit(10).map(t -> toLiveTxnMap(t, assessmentsByTxn.get(t.getTransactionId()))).collect(Collectors.toList()));
        res.setSuspiciousLoginAttempts(securityEventRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, 20)).getContent().stream()
                .filter(se -> !"SUCCESS".equalsIgnoreCase(se.getOutcome()) || "HIGH".equalsIgnoreCase(se.getRiskLevel()) || "CRITICAL".equalsIgnoreCase(se.getRiskLevel()))
                .limit(8)
                .map(se -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("eventType", se.getEventType());
                    m.put("username", se.getUsername());
                    m.put("outcome", se.getOutcome());
                    m.put("riskLevel", se.getRiskLevel());
                    m.put("ipAddress", se.getIpAddress());
                    m.put("createdAt", se.getCreatedAt());
                    return m;
                }).collect(Collectors.toList()));

        return res;
    }

    public RiskAnalystProfileDto buildProfileDto(User user, RiskAnalystProfile profile, Branch branch, boolean crossBranch) {
        RiskAnalystProfileDto dto = new RiskAnalystProfileDto();
        dto.setUsername(user.getUsername());
        dto.setEmail(user.getEmail());
        dto.setEmployeeId(profile.getEmployeeId());
        dto.setAnalystId(profile.getAnalystId());
        dto.setBranchCode(branch.getBranchCode());
        dto.setBranchName(branch.getBranchName());
        dto.setDepartment(profile.getDepartment());
        dto.setCrossBranchScope(crossBranch);
        dto.setEmploymentStatus(profile.getEmploymentStatus());
        dto.setShiftStatus(profile.getShiftStatus());
        dto.setRoles(user.getRoles().stream().map(r -> r.getName().name()).sorted().collect(Collectors.toList()));
        dto.setPermissions(user.getRoles().stream()
                .flatMap(r -> r.getPermissions().stream())
                .map(Permission::getName)
                .distinct()
                .sorted()
                .collect(Collectors.toList()));
        return dto;
    }

    private List<Map<String, Object>> buildRiskLevelDistribution(Collection<RiskAssessment> assessments) {
        Map<RiskLevel, Long> counts = new EnumMap<>(RiskLevel.class);
        for (RiskLevel rl : RiskLevel.values()) counts.put(rl, 0L);
        for (RiskAssessment ra : assessments) {
            counts.merge(ra.getRiskLevel() != null ? ra.getRiskLevel() : RiskLevel.LOW, 1L, Long::sum);
        }
        return counts.entrySet().stream().map(e -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("level", e.getKey().name());
            m.put("count", e.getValue());
            return m;
        }).collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildSuspiciousOverTime(List<FraudAlert> alerts, String granularity) {
        DateTimeFormatter fmt = "HOUR".equalsIgnoreCase(granularity) ? HOUR_FMT
                : "MONTH".equalsIgnoreCase(granularity) ? MONTH_FMT : DAY_FMT;
        Map<String, Long> grouped = new TreeMap<>();
        for (FraudAlert a : alerts) {
            if (a.getCreatedAt() == null) continue;
            String bucket = a.getCreatedAt().atZoneSameInstant(ZoneOffset.UTC).format(fmt);
            grouped.merge(bucket, 1L, Long::sum);
        }
        return grouped.entrySet().stream().map(e -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("period", e.getKey());
            m.put("alerts", e.getValue());
            return m;
        }).collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildTransactionCategories(List<FraudAlert> alerts, Collection<RiskAssessment> assessments) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (RiskAssessment ra : assessments) {
            if (ra.getRiskLevel() == RiskLevel.LOW || ra.getTriggeredRule() == null) continue;
            for (String rule : ra.getTriggeredRule().split(",")) {
                String key = rule.trim();
                if (!key.isBlank() && !"NONE".equalsIgnoreCase(key)) {
                    counts.merge(key, 1L, Long::sum);
                }
            }
        }
        for (FraudAlert a : alerts) {
            if (a.getAlertCategory() != null) {
                counts.putIfAbsent(a.getAlertCategory(), 1L);
            }
        }
        return counts.entrySet().stream().map(e -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("category", e.getKey());
            m.put("count", e.getValue());
            return m;
        }).collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildCustomerRiskDistribution(List<CustomerRiskProfile> profiles) {
        Map<RiskLevel, Long> counts = new EnumMap<>(RiskLevel.class);
        for (RiskLevel rl : RiskLevel.values()) counts.put(rl, 0L);
        for (CustomerRiskProfile p : profiles) {
            counts.merge(p.getRiskLevel(), 1L, Long::sum);
        }
        return counts.entrySet().stream().map(e -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("level", e.getKey().name());
            m.put("count", e.getValue());
            return m;
        }).collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildInvestigationStatusChart(List<RiskInvestigation> cases) {
        List<String> ordered = List.of("NEW", "ASSIGNED", "UNDER_INVESTIGATION", "AWAITING_INFORMATION", "ESCALATED", "RESOLVED", "CLOSED");
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String st : ordered) counts.put(st, 0L);
        for (RiskInvestigation c : cases) {
            counts.merge(c.getStatus(), 1L, Long::sum);
        }
        return counts.entrySet().stream().map(e -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("status", e.getKey());
            m.put("count", e.getValue());
            return m;
        }).collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildMonthlyRiskTrend(List<FraudAlert> alerts, List<RiskInvestigation> cases) {
        Map<String, long[]> byMonth = new TreeMap<>();
        // Indices: 0=detectedAlerts, 1=confirmedSuspicious, 2=falsePositives, 3=resolvedCases
        for (FraudAlert a : alerts) {
            if (a.getCreatedAt() == null) continue;
            String m = a.getCreatedAt().atZoneSameInstant(ZoneOffset.UTC).format(MONTH_FMT);
            byMonth.computeIfAbsent(m, k -> new long[4]);
            byMonth.get(m)[0]++;
            if (a.getStatus() == FraudAlertStatus.RESOLVED || a.getStatus() == FraudAlertStatus.ESCALATED) {
                byMonth.get(m)[1]++;
            } else if (a.getStatus() == FraudAlertStatus.DISMISSED) {
                byMonth.get(m)[2]++;
            }
        }
        for (RiskInvestigation c : cases) {
            if (c.getCreatedAt() == null) continue;
            String m = c.getCreatedAt().atZoneSameInstant(ZoneOffset.UTC).format(MONTH_FMT);
            byMonth.computeIfAbsent(m, k -> new long[4]);
            if ("RESOLVED".equalsIgnoreCase(c.getStatus()) || "CLOSED".equalsIgnoreCase(c.getStatus())) {
                byMonth.get(m)[3]++;
            }
        }
        return byMonth.entrySet().stream().map(e -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("month", e.getKey());
            m.put("alertsGenerated", e.getValue()[0]);
            m.put("confirmedSuspicious", e.getValue()[1]);
            m.put("falsePositives", e.getValue()[2]);
            m.put("resolvedCases", e.getValue()[3]);
            return m;
        }).collect(Collectors.toList());
    }

    public Map<String, Object> toAlertMap(FraudAlert a, Account acc) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", a.getId());
        m.put("transactionId", a.getTransactionId());
        m.put("customerNumber", acc != null && acc.getCustomer() != null ? acc.getCustomer().getCustomerNumber() : null);
        m.put("maskedAccount", acc != null ? accessService.maskAccountNumber(acc.getAccountNumber()) : "****");
        m.put("accountNumber", acc != null ? acc.getAccountNumber() : null);
        m.put("alertCategory", a.getAlertCategory());
        m.put("riskScore", a.getRiskAssessment() != null ? a.getRiskAssessment().getRiskScore() : 0);
        m.put("riskLevel", a.getRiskAssessment() != null && a.getRiskAssessment().getRiskLevel() != null ? a.getRiskAssessment().getRiskLevel().name() : "MEDIUM");
        m.put("triggeredRule", a.getRiskAssessment() != null ? a.getRiskAssessment().getTriggeredRule() : null);
        m.put("details", a.getRiskAssessment() != null ? a.getRiskAssessment().getDetails() : a.getReviewerNotes());
        m.put("assignedAnalyst", a.getAssignedAnalyst());
        m.put("status", a.getStatus().name());
        m.put("reviewerNotes", a.getReviewerNotes());
        m.put("falsePositiveReason", a.getFalsePositiveReason());
        m.put("linkedAlertIds", a.getLinkedAlertIds());
        m.put("recommendedAction", a.getRecommendedAction());
        m.put("createdAt", a.getCreatedAt());
        return m;
    }

    private Map<String, Object> toCaseMap(RiskInvestigation c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("caseId", c.getCaseId());
        m.put("title", c.getTitle());
        m.put("riskCategory", c.getRiskCategory());
        m.put("severity", c.getSeverity() != null ? c.getSeverity().name() : "MEDIUM");
        m.put("assignedAnalyst", c.getAssignedAnalyst());
        m.put("status", c.getStatus());
        m.put("deadlineAt", c.getDeadlineAt());
        m.put("createdAt", c.getCreatedAt());
        m.put("updatedAt", c.getUpdatedAt());
        return m;
    }

    private Map<String, Object> toLiveTxnMap(Transaction t, RiskAssessment ra) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("transactionId", t.getTransactionId());
        m.put("type", t.getType() != null ? t.getType().name() : null);
        m.put("amount", t.getAmount());
        m.put("status", t.getStatus() != null ? t.getStatus().name() : null);
        m.put("maskedAccount", t.getSourceAccount() != null
                ? accessService.maskAccountNumber(t.getSourceAccount().getAccountNumber())
                : (t.getDestinationAccount() != null ? accessService.maskAccountNumber(t.getDestinationAccount().getAccountNumber()) : "****"));
        m.put("riskLevel", ra != null && ra.getRiskLevel() != null ? ra.getRiskLevel().name() : "LOW");
        m.put("triggeredRule", ra != null ? ra.getTriggeredRule() : "NONE");
        m.put("createdAt", t.getCreatedAt());
        return m;
    }
}
