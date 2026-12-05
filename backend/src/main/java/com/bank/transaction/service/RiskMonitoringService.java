package com.bank.transaction.service;

import com.bank.transaction.dto.NotificationEvent;
import com.bank.transaction.dto.risk.RiskWorkflowRequests;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class RiskMonitoringService {

    private static final Logger log = LoggerFactory.getLogger(RiskMonitoringService.class);

    private final RiskAccessService accessService;
    private final RiskDashboardService dashboardService;
    private final TransactionRepository transactionRepository;
    private final RiskAssessmentRepository riskAssessmentRepository;
    private final FraudAlertRepository fraudAlertRepository;
    private final AccountRepository accountRepository;
    private final AccountStatusHistoryRepository statusHistoryRepository;
    private final RiskEscalationRepository escalationRepository;
    private final UserRepository userRepository;
    private final OutboxService outboxService;

    public RiskMonitoringService(RiskAccessService accessService,
                                 RiskDashboardService dashboardService,
                                 TransactionRepository transactionRepository,
                                 RiskAssessmentRepository riskAssessmentRepository,
                                 FraudAlertRepository fraudAlertRepository,
                                 AccountRepository accountRepository,
                                 AccountStatusHistoryRepository statusHistoryRepository,
                                 RiskEscalationRepository escalationRepository,
                                 UserRepository userRepository,
                                 OutboxService outboxService) {
        this.accessService = accessService;
        this.dashboardService = dashboardService;
        this.transactionRepository = transactionRepository;
        this.riskAssessmentRepository = riskAssessmentRepository;
        this.fraudAlertRepository = fraudAlertRepository;
        this.accountRepository = accountRepository;
        this.statusHistoryRepository = statusHistoryRepository;
        this.escalationRepository = escalationRepository;
        this.userRepository = userRepository;
        this.outboxService = outboxService;
    }

    @Transactional(readOnly = true)
    public Page<Map<String, Object>> searchMonitoredTransactions(String username, String branchCodeParam,
                                                                   String typeStr, String statusStr, String riskLevelStr,
                                                                   BigDecimal minAmount, String q, int page, int size) {
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        TransactionType type = (typeStr != null && !typeStr.isBlank() && !"ALL".equalsIgnoreCase(typeStr))
                ? TransactionType.valueOf(typeStr.trim().toUpperCase()) : null;
        TransactionStatus status = (statusStr != null && !statusStr.isBlank() && !"ALL".equalsIgnoreCase(statusStr))
                ? TransactionStatus.valueOf(statusStr.trim().toUpperCase()) : null;

        List<Transaction> all = transactionRepository.searchBranchTransactions(
                branch.getId(), type, status, null, null, q, PageRequest.of(0, 500, Sort.by(Sort.Direction.DESC, "createdAt"))).getContent();

        Map<String, RiskAssessment> assessMap = riskAssessmentRepository.findAll().stream()
                .collect(Collectors.toMap(RiskAssessment::getTransactionId, ra -> ra, (a, b) -> b));
        Map<String, FraudAlert> alertMap = fraudAlertRepository.findAll().stream()
                .collect(Collectors.toMap(FraudAlert::getTransactionId, fa -> fa, (a, b) -> b));

        List<Map<String, Object>> filtered = all.stream()
                .filter(t -> minAmount == null || (t.getAmount() != null && t.getAmount().compareTo(minAmount) >= 0))
                .map(t -> {
                    RiskAssessment ra = assessMap.get(t.getTransactionId());
                    FraudAlert fa = alertMap.get(t.getTransactionId());
                    String rLvl = ra != null && ra.getRiskLevel() != null ? ra.getRiskLevel().name() : "LOW";
                    Account primary = t.getSourceAccount() != null ? t.getSourceAccount() : t.getDestinationAccount();
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("transactionId", t.getTransactionId());
                    m.put("customerNumber", primary != null && primary.getCustomer() != null ? primary.getCustomer().getCustomerNumber() : null);
                    m.put("maskedAccount", primary != null ? accessService.maskAccountNumber(primary.getAccountNumber()) : "****");
                    m.put("type", t.getType() != null ? t.getType().name() : null);
                    m.put("amount", t.getAmount());
                    m.put("status", t.getStatus() != null ? t.getStatus().name() : null);
                    m.put("riskLevel", rLvl);
                    m.put("riskScore", ra != null ? ra.getRiskScore() : 0);
                    m.put("detectionReason", ra != null ? ra.getDetails() : "Normal profile");
                    m.put("triggeredRule", ra != null ? ra.getTriggeredRule() : "NONE");
                    m.put("reviewStatus", fa != null ? fa.getStatus().name() : "MONITORED");
                    m.put("createdAt", t.getCreatedAt());
                    return m;
                })
                .filter(m -> riskLevelStr == null || riskLevelStr.isBlank() || "ALL".equalsIgnoreCase(riskLevelStr)
                        || riskLevelStr.equalsIgnoreCase(String.valueOf(m.get("riskLevel"))))
                .collect(Collectors.toList());

        Pageable pg = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)));
        int start = Math.min((int) pg.getOffset(), filtered.size());
        int end = Math.min(start + pg.getPageSize(), filtered.size());
        return new PageImpl<>(filtered.subList(start, end), pg, filtered.size());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getTransactionDetailWithBehavior(String username, String transactionId) {
        Transaction t = transactionRepository.findByTransactionId(transactionId)
                .orElseThrow(() -> new InvalidTransactionException("Transaction not found: " + transactionId));
        Account primary = t.getSourceAccount() != null ? t.getSourceAccount() : t.getDestinationAccount();
        accessService.assertBranchAccess(username, primary != null ? primary.getBranch() : null);

        RiskAssessment ra = riskAssessmentRepository.findByTransactionId(transactionId).orElse(null);
        FraudAlert fa = fraudAlertRepository.findByTransactionId(transactionId).orElse(null);

        BigDecimal historicalAvg = BigDecimal.ZERO;
        long historicalCount = 0;
        if (primary != null) {
            List<Transaction> acctTxns = transactionRepository.findRecentTransactionsForAccount(
                    primary.getId(), OffsetDateTime.now(ZoneOffset.UTC).minusDays(90));
            historicalCount = acctTxns.size();
            if (!acctTxns.isEmpty()) {
                BigDecimal sum = acctTxns.stream().map(Transaction::getAmount).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
                historicalAvg = sum.divide(BigDecimal.valueOf(acctTxns.size()), 2, RoundingMode.HALF_UP);
            }
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("transactionId", t.getTransactionId());
        out.put("type", t.getType() != null ? t.getType().name() : null);
        out.put("amount", t.getAmount());
        out.put("status", t.getStatus() != null ? t.getStatus().name() : null);
        out.put("maskedAccount", primary != null ? accessService.maskAccountNumber(primary.getAccountNumber()) : "****");
        out.put("customerNumber", primary != null && primary.getCustomer() != null ? primary.getCustomer().getCustomerNumber() : null);
        out.put("initiatedBy", t.getInitiatedBy());
        out.put("createdAt", t.getCreatedAt());
        out.put("riskScore", ra != null ? ra.getRiskScore() : 0);
        out.put("riskLevel", ra != null && ra.getRiskLevel() != null ? ra.getRiskLevel().name() : "LOW");
        out.put("triggeredRule", ra != null ? ra.getTriggeredRule() : "NONE");
        out.put("detectionReason", ra != null ? ra.getDetails() : "Normal transaction behavior");
        out.put("alertStatus", fa != null ? fa.getStatus().name() : null);
        out.put("historical90dAvgAmount", historicalAvg);
        out.put("historical90dCount", historicalCount);
        return out;
    }

    @Transactional
    public Map<String, Object> flagOrReviewTransaction(String username, String transactionId, RiskWorkflowRequests.TransactionReviewRequest req) {
        User actor = accessService.getUser(username);
        Transaction t = transactionRepository.findByTransactionId(transactionId)
                .orElseThrow(() -> new InvalidTransactionException("Transaction not found: " + transactionId));
        Account primary = t.getSourceAccount() != null ? t.getSourceAccount() : t.getDestinationAccount();
        Branch branch = primary != null && primary.getBranch() != null ? primary.getBranch() : accessService.resolveAuthorizedBranch(username, null);
        accessService.assertBranchAccess(username, branch);

        FraudAlert alert = fraudAlertRepository.findByTransactionId(transactionId).orElseGet(() -> {
            RiskAssessment ra = riskAssessmentRepository.findByTransactionId(transactionId)
                    .orElseGet(() -> riskAssessmentRepository.save(new RiskAssessment(
                            transactionId, primary != null ? primary.getId() : null,
                            "CRITICAL".equalsIgnoreCase(req.getSeverity()) ? 85 : 65,
                            RiskLevel.valueOf(req.getSeverity().toUpperCase()),
                            req.getCategory().toUpperCase(),
                            "[Analyst Flagged] " + req.getReason())));
            FraudAlert created = new FraudAlert(ra, transactionId, primary != null ? primary.getId() : null);
            created.setAlertCategory(req.getCategory().toUpperCase());
            created.setAssignedAnalyst(username);
            created.setStatus("REVIEWED".equalsIgnoreCase(req.getAction()) ? FraudAlertStatus.UNDER_REVIEW : FraudAlertStatus.NEW);
            created.setReviewerNotes(req.getReason());
            return fraudAlertRepository.save(created);
        });

        accessService.recordAudit(branch, actor, "TRANSACTION_" + req.getAction().toUpperCase(),
                "TRANSACTION", transactionId, "SUCCESS", req.getReason(), "AlertId=" + alert.getId());
        log.warn("Risk analyst flagged/reviewed transaction: txnId={}, action={}, severity={}, category={}, account={}, actor={}",
                transactionId, req.getAction(), req.getSeverity(), req.getCategory(),
                primary != null ? TransactionLoggingService.maskAccountIdentifier(primary.getAccountNumber()) : "NA",
                username);

        return dashboardService.toAlertMap(alert, primary);
    }

    @Transactional(readOnly = true)
    public Page<Map<String, Object>> searchBranchAlerts(String username, String branchCodeParam,
                                                        String statusStr, String levelStr, String q, int page, int size) {
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        Map<Long, Account> accById = accountRepository.findByBranchId(branch.getId()).stream()
                .collect(Collectors.toMap(Account::getId, a -> a));

        List<Map<String, Object>> filtered = fraudAlertRepository.findAll().stream()
                .filter(a -> a.getAccountId() != null && accById.containsKey(a.getAccountId()))
                .sorted(Comparator.comparing(FraudAlert::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(a -> dashboardService.toAlertMap(a, accById.get(a.getAccountId())))
                .filter(m -> statusStr == null || statusStr.isBlank() || "ALL".equalsIgnoreCase(statusStr)
                        || statusStr.equalsIgnoreCase(String.valueOf(m.get("status"))))
                .filter(m -> levelStr == null || levelStr.isBlank() || "ALL".equalsIgnoreCase(levelStr)
                        || levelStr.equalsIgnoreCase(String.valueOf(m.get("riskLevel"))))
                .filter(m -> q == null || q.isBlank()
                        || String.valueOf(m.get("transactionId")).toLowerCase().contains(q.trim().toLowerCase())
                        || String.valueOf(m.get("maskedAccount")).toLowerCase().contains(q.trim().toLowerCase())
                        || String.valueOf(m.get("details")).toLowerCase().contains(q.trim().toLowerCase()))
                .collect(Collectors.toList());

        Pageable pg = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)));
        int start = Math.min((int) pg.getOffset(), filtered.size());
        int end = Math.min(start + pg.getPageSize(), filtered.size());
        return new PageImpl<>(filtered.subList(start, end), pg, filtered.size());
    }

    @Transactional
    public Map<String, Object> updateOrEscalateAlert(String username, Long alertId, RiskWorkflowRequests.AlertActionRequest req) {
        User actor = accessService.getUser(username);
        FraudAlert alert = fraudAlertRepository.findById(alertId)
                .orElseThrow(() -> new InvalidTransactionException("Fraud alert not found: " + alertId));
        Account acc = alert.getAccountId() != null ? accountRepository.findById(alert.getAccountId()).orElse(null) : null;
        Branch branch = acc != null && acc.getBranch() != null ? acc.getBranch() : accessService.resolveAuthorizedBranch(username, null);
        accessService.assertBranchAccess(username, branch);

        FraudAlertStatus targetStatus = FraudAlertStatus.valueOf(req.getStatus().trim().toUpperCase());
        if (targetStatus == FraudAlertStatus.DISMISSED) {
            alert.setFalsePositiveReason(req.getReason());
        }
        alert.setStatus(targetStatus);
        alert.setReviewerNotes(req.getReason());
        if (req.getAssignedAnalyst() != null && !req.getAssignedAnalyst().isBlank()) {
            alert.setAssignedAnalyst(req.getAssignedAnalyst().trim());
        }
        if (req.getLinkedAlertIds() != null && !req.getLinkedAlertIds().isBlank()) {
            alert.setLinkedAlertIds(req.getLinkedAlertIds().trim());
        }
        if (req.getRecommendedAction() != null && !req.getRecommendedAction().isBlank()) {
            alert.setRecommendedAction(req.getRecommendedAction().trim());
        }
        if (targetStatus == FraudAlertStatus.RESOLVED || targetStatus == FraudAlertStatus.DISMISSED) {
            alert.setResolvedBy(username);
            alert.setResolvedAt(OffsetDateTime.now(ZoneOffset.UTC));
        }
        FraudAlert saved = fraudAlertRepository.save(alert);

        if (targetStatus == FraudAlertStatus.ESCALATED) {
            RiskEscalation esc = new RiskEscalation();
            esc.setEscalationRef("RSK-ESC-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
            esc.setBranch(branch);
            esc.setEntityType("FRAUD_ALERT");
            esc.setEntityRef(String.valueOf(alertId));
            esc.setEscalatedBy(username);
            esc.setEscalatedTo("BRANCH_MANAGER_COMPLIANCE");
            esc.setReason(req.getReason());
            escalationRepository.save(esc);
        }

        accessService.recordAudit(branch, actor, "FRAUD_ALERT_" + targetStatus.name(),
                "FRAUD_ALERT", String.valueOf(alertId), "SUCCESS", req.getReason(),
                "Txn=" + alert.getTransactionId());

        return dashboardService.toAlertMap(saved, acc);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listMonitoredAccounts(String username, String branchCodeParam, String filterMode) {
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        List<Account> accounts = accountRepository.findByBranchId(branch.getId());
        Map<Long, List<FraudAlert>> alertsByAcc = fraudAlertRepository.findAll().stream()
                .filter(a -> a.getAccountId() != null)
                .collect(Collectors.groupingBy(FraudAlert::getAccountId));

        OffsetDateTime thirtyDaysAgo = OffsetDateTime.now(ZoneOffset.UTC).minusDays(30);
        return accounts.stream().map(a -> {
            List<FraudAlert> acctAlerts = alertsByAcc.getOrDefault(a.getId(), List.of());
            List<Transaction> recentTxns = transactionRepository.findRecentTransactionsForAccount(a.getId(), thirtyDaysAgo);
            int linkedCount = a.getCustomer() != null ? accountRepository.findByCustomerId(a.getCustomer().getId()).size() : 1;
            boolean dormantFlag = recentTxns.isEmpty() && a.getStatus() == AccountStatus.ACTIVE;

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("accountNumber", a.getAccountNumber());
            m.put("maskedAccount", accessService.maskAccountNumber(a.getAccountNumber()));
            m.put("customerNumber", a.getCustomer() != null ? a.getCustomer().getCustomerNumber() : null);
            m.put("customerName", a.getCustomer() != null ? a.getCustomer().getFirstName() + " " + a.getCustomer().getLastName() : null);
            m.put("status", a.getStatus().name());
            m.put("branchCode", branch.getBranchCode());
            m.put("alertCount", acctAlerts.size());
            m.put("recent30dTxnCount", recentTxns.size());
            m.put("linkedAccountsCount", linkedCount);
            m.put("dormantIndicator", dormantFlag);
            m.put("statusHistoryCount", statusHistoryRepository.findByAccountIdOrderByCreatedAtDesc(a.getId()).size());
            return m;
        }).filter(m -> {
            if ("FROZEN".equalsIgnoreCase(filterMode)) return "FROZEN".equals(m.get("status"));
            if ("REPEATED_ALERTS".equalsIgnoreCase(filterMode)) return ((Number) m.get("alertCount")).intValue() > 0;
            if ("DORMANT".equalsIgnoreCase(filterMode)) return Boolean.TRUE.equals(m.get("dormantIndicator"));
            return true;
        }).collect(Collectors.toList());
    }
}
