package com.bank.transaction.service;

import com.bank.transaction.model.*;
import com.bank.transaction.repository.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class RiskReportService {

    private final RiskAccessService accessService;
    private final TransactionRepository transactionRepository;
    private final FraudAlertRepository fraudAlertRepository;
    private final AccountRepository accountRepository;
    private final CustomerRiskProfileRepository customerRiskProfileRepository;
    private final RiskInvestigationRepository investigationRepository;
    private final RiskEscalationRepository escalationRepository;

    public RiskReportService(RiskAccessService accessService,
                             TransactionRepository transactionRepository,
                             FraudAlertRepository fraudAlertRepository,
                             AccountRepository accountRepository,
                             CustomerRiskProfileRepository customerRiskProfileRepository,
                             RiskInvestigationRepository investigationRepository,
                             RiskEscalationRepository escalationRepository) {
        this.accessService = accessService;
        this.transactionRepository = transactionRepository;
        this.fraudAlertRepository = fraudAlertRepository;
        this.accountRepository = accountRepository;
        this.customerRiskProfileRepository = customerRiskProfileRepository;
        this.investigationRepository = investigationRepository;
        this.escalationRepository = escalationRepository;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> generateReport(String username, String branchCodeParam,
                                              String reportType, LocalDate fromDate, LocalDate toDate) {
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        OffsetDateTime since = fromDate != null ? fromDate.atStartOfDay().atOffset(ZoneOffset.UTC) : null;
        OffsetDateTime until = toDate != null ? toDate.plusDays(1).atStartOfDay().minusNanos(1).atOffset(ZoneOffset.UTC) : null;

        List<Account> branchAccounts = accountRepository.findByBranchId(branch.getId());
        Map<Long, Account> accById = branchAccounts.stream().collect(Collectors.toMap(Account::getId, a -> a));

        List<Transaction> txns = transactionRepository.searchBranchTransactions(
                branch.getId(), null, null, since, until, null, PageRequest.of(0, 500)).getContent();

        List<FraudAlert> alerts = fraudAlertRepository.findAll().stream()
                .filter(a -> a.getAccountId() != null && accById.containsKey(a.getAccountId()))
                .filter(a -> since == null || !a.getCreatedAt().isBefore(since))
                .filter(a -> until == null || !a.getCreatedAt().isAfter(until))
                .collect(Collectors.toList());

        List<CustomerRiskProfile> custProfiles = customerRiskProfileRepository.findByBranchId(branch.getId());
        List<RiskInvestigation> cases = investigationRepository.searchCases(branch.getId(), null, "ALL", "ALL", null, PageRequest.of(0, 500)).getContent();
        List<RiskEscalation> escalations = escalationRepository.findByBranchIdOrderByCreatedAtDesc(branch.getId());

        long falsePositives = alerts.stream().filter(a -> a.getStatus() == FraudAlertStatus.DISMISSED).count();
        long highCust = custProfiles.stream().filter(c -> c.getRiskLevel() == RiskLevel.HIGH || c.getRiskLevel() == RiskLevel.CRITICAL).count();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("reportType", reportType != null ? reportType : "DAILY_RISK");
        out.put("branchCode", branch.getBranchCode());
        out.put("branchName", branch.getBranchName());
        out.put("generatedAt", OffsetDateTime.now(ZoneOffset.UTC));
        out.put("monitoredTransactionsCount", txns.size());
        out.put("alertsCount", alerts.size());
        out.put("falsePositivesCount", falsePositives);
        out.put("highRiskCustomersCount", highCust);
        out.put("investigationsCount", cases.size());
        out.put("escalationsCount", escalations.size());
        out.put("maskedRows", alerts.stream().limit(100).map(a -> {
            Account acc = accById.get(a.getAccountId());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("alertId", a.getId());
            row.put("transactionId", a.getTransactionId());
            row.put("maskedAccount", acc != null ? accessService.maskAccountNumber(acc.getAccountNumber()) : "****");
            row.put("category", a.getAlertCategory());
            row.put("riskLevel", a.getRiskAssessment() != null && a.getRiskAssessment().getRiskLevel() != null ? a.getRiskAssessment().getRiskLevel().name() : "MEDIUM");
            row.put("status", a.getStatus().name());
            row.put("createdAt", a.getCreatedAt());
            return row;
        }).collect(Collectors.toList()));
        return out;
    }

    @Transactional(readOnly = true)
    public String exportMaskedCsv(String username, String branchCodeParam, LocalDate fromDate, LocalDate toDate) {
        Map<String, Object> report = generateReport(username, branchCodeParam, "EXPORT", fromDate, toDate);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = (List<Map<String, Object>>) report.getOrDefault("maskedRows", List.of());

        StringBuilder sb = new StringBuilder();
        sb.append("BranchCode,AlertId,TransactionId,MaskedAccount,Category,RiskLevel,Status,DetectedAt\n");
        String branchCode = String.valueOf(report.get("branchCode"));
        for (Map<String, Object> r : rows) {
            sb.append(csv(branchCode)).append(',')
              .append(r.get("alertId")).append(',')
              .append(csv(String.valueOf(r.get("transactionId")))).append(',')
              .append(csv(String.valueOf(r.get("maskedAccount")))).append(',')
              .append(csv(String.valueOf(r.get("category")))).append(',')
              .append(csv(String.valueOf(r.get("riskLevel")))).append(',')
              .append(csv(String.valueOf(r.get("status")))).append(',')
              .append(r.get("createdAt")).append('\n');
        }
        return sb.toString();
    }

    private String csv(String v) {
        if (v == null) return "";
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }
}
