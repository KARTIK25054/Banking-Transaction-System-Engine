package com.bank.transaction.service;

import com.bank.transaction.dto.branch.BranchRequests;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class RiskAssessmentService {

    private static final BigDecimal UNUSUAL_AMOUNT_THRESHOLD = new BigDecimal("200000.00");

    private final RiskAccessService accessService;
    private final CustomerRepository customerRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final FailedTransactionRepository failedTransactionRepository;
    private final FraudAlertRepository fraudAlertRepository;
    private final CustomerRiskProfileRepository customerRiskProfileRepository;
    private final LoanRepository loanRepository;
    private final LoanRepaymentScheduleRepository scheduleRepository;
    private final RiskEscalationRepository escalationRepository;

    public RiskAssessmentService(RiskAccessService accessService,
                                 CustomerRepository customerRepository,
                                 AccountRepository accountRepository,
                                 TransactionRepository transactionRepository,
                                 FailedTransactionRepository failedTransactionRepository,
                                 FraudAlertRepository fraudAlertRepository,
                                 CustomerRiskProfileRepository customerRiskProfileRepository,
                                 LoanRepository loanRepository,
                                 LoanRepaymentScheduleRepository scheduleRepository,
                                 RiskEscalationRepository escalationRepository) {
        this.accessService = accessService;
        this.customerRepository = customerRepository;
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.failedTransactionRepository = failedTransactionRepository;
        this.fraudAlertRepository = fraudAlertRepository;
        this.customerRiskProfileRepository = customerRiskProfileRepository;
        this.loanRepository = loanRepository;
        this.scheduleRepository = scheduleRepository;
        this.escalationRepository = escalationRepository;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listCustomerRiskProfiles(String username, String branchCodeParam, String riskLevelFilter, String q) {
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        List<Customer> customers = customerRepository.searchCustomers(branch.getId(), null, q, PageRequest.of(0, 200)).getContent();
        Map<Long, CustomerRiskProfile> profilesByCust = customerRiskProfileRepository.findByBranchId(branch.getId()).stream()
                .collect(Collectors.toMap(p -> p.getCustomer().getId(), p -> p, (a, b) -> b));

        return customers.stream().map(c -> {
            CustomerRiskProfile prof = profilesByCust.get(c.getId());
            List<Account> accts = accountRepository.findByCustomerId(c.getId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("customerNumber", c.getCustomerNumber());
            m.put("customerName", c.getFirstName() + " " + c.getLastName());
            m.put("maskedEmail", accessService.maskEmail(c.getEmail()));
            m.put("kycStatus", c.getKycStatus());
            m.put("accountCount", accts.size());
            m.put("riskScore", prof != null ? prof.getRiskScore() : 15);
            m.put("riskLevel", prof != null ? prof.getRiskLevel().name() : "LOW");
            m.put("explainableFactors", prof != null ? prof.getExplainableFactors() : "Baseline low-risk customer profile (no anomaly triggers).");
            m.put("kycRiskScore", prof != null ? prof.getKycRiskScore() : 0);
            m.put("velocityRiskScore", prof != null ? prof.getVelocityRiskScore() : 0);
            m.put("amountAnomalyScore", prof != null ? prof.getAmountAnomalyScore() : 0);
            m.put("failedTxnScore", prof != null ? prof.getFailedTxnScore() : 0);
            m.put("alertHistoryScore", prof != null ? prof.getAlertHistoryScore() : 0);
            m.put("assessedBy", prof != null ? prof.getAssessedBy() : "SYSTEM_BASELINE");
            m.put("assessedAt", prof != null ? prof.getAssessedAt() : c.getCreatedAt());
            return m;
        }).filter(m -> riskLevelFilter == null || riskLevelFilter.isBlank() || "ALL".equalsIgnoreCase(riskLevelFilter)
                || riskLevelFilter.equalsIgnoreCase(String.valueOf(m.get("riskLevel"))))
                .collect(Collectors.toList());
    }

    /**
     * Explainable Policy-Based Customer Risk Scoring (non-arbitrary, zero protected attributes).
     */
    @Transactional
    public Map<String, Object> evaluateAndSaveCustomerRisk(String username, String customerNumber, String analystRemark) {
        User actor = accessService.getUser(username);
        Customer customer = customerRepository.findByCustomerNumber(customerNumber)
                .orElseThrow(() -> new InvalidTransactionException("Customer not found: " + customerNumber));
        Branch branch = customer.getBranch();
        accessService.assertBranchAccess(username, branch);

        List<Account> accounts = accountRepository.findByCustomerId(customer.getId());
        List<String> factors = new ArrayList<>();

        int kycScore = 0;
        if ("REJECTED".equalsIgnoreCase(customer.getKycStatus())) {
            kycScore = 35;
            factors.add("KYC rejected (+35)");
        } else if (!"VERIFIED".equalsIgnoreCase(customer.getKycStatus())) {
            kycScore = 25;
            factors.add("KYC pending verification (+25)");
        } else {
            factors.add("KYC verified (+0)");
        }

        OffsetDateTime thirtyDaysAgo = OffsetDateTime.now(ZoneOffset.UTC).minusDays(30);
        int recentTxCount = 0;
        boolean hasHighAmount = false;
        int failedCount = 0;
        int unresolvedAlerts = 0;

        for (Account acc : accounts) {
            List<Transaction> txns = transactionRepository.findRecentTransactionsForAccount(acc.getId(), thirtyDaysAgo);
            recentTxCount += txns.size();
            if (txns.stream().anyMatch(t -> t.getAmount() != null && t.getAmount().compareTo(UNUSUAL_AMOUNT_THRESHOLD) >= 0)) {
                hasHighAmount = true;
            }
            failedCount += failedTransactionRepository.findByAccountIdOrderByCreatedAtDesc(acc.getId()).size();
            unresolvedAlerts += (int) fraudAlertRepository.findByAccountIdOrderByCreatedAtDesc(acc.getId()).stream()
                    .filter(a -> a.getStatus() != FraudAlertStatus.RESOLVED && a.getStatus() != FraudAlertStatus.DISMISSED)
                    .count();
        }

        int velocityScore = recentTxCount >= 10 ? 20 : (recentTxCount >= 4 ? 10 : 0);
        int amountScore = hasHighAmount ? 20 : 0;
        int failedScore = Math.min(20, failedCount * 5);
        int alertScore = Math.min(30, unresolvedAlerts * 15);
        int totalScore = Math.min(100, kycScore + velocityScore + amountScore + failedScore + alertScore);
        RiskLevel level = totalScore >= 80 ? RiskLevel.CRITICAL : totalScore >= 50 ? RiskLevel.HIGH : totalScore >= 25 ? RiskLevel.MEDIUM : RiskLevel.LOW;

        if (velocityScore > 0) factors.add("30d transaction velocity=" + recentTxCount + " (+" + velocityScore + ")");
        if (amountScore > 0) factors.add("High-value transaction >= INR 2,00,000 (+" + amountScore + ")");
        if (failedScore > 0) factors.add("Failed txn count=" + failedCount + " (+" + failedScore + ")");
        if (alertScore > 0) factors.add("Unresolved fraud alerts=" + unresolvedAlerts + " (+" + alertScore + ")");
        if (analystRemark != null && !analystRemark.isBlank()) factors.add("Analyst note: " + analystRemark.trim());

        CustomerRiskProfile profile = customerRiskProfileRepository.findByCustomerId(customer.getId())
                .orElseGet(CustomerRiskProfile::new);
        profile.setCustomer(customer);
        profile.setBranch(branch);
        profile.setRiskScore(totalScore);
        profile.setRiskLevel(level);
        profile.setKycRiskScore(kycScore);
        profile.setVelocityRiskScore(velocityScore);
        profile.setAmountAnomalyScore(amountScore);
        profile.setFailedTxnScore(failedScore);
        profile.setAlertHistoryScore(alertScore);
        profile.setExplainableFactors(String.join("; ", factors));
        profile.setAssessedBy(username);
        profile.setAssessedAt(OffsetDateTime.now(ZoneOffset.UTC));
        customerRiskProfileRepository.save(profile);

        accessService.recordAudit(branch, actor, "CUSTOMER_RISK_ASSESSED", "CUSTOMER",
                customerNumber, "SUCCESS", profile.getExplainableFactors(), "Score=" + totalScore + " Level=" + level);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("customerNumber", customerNumber);
        out.put("riskScore", totalScore);
        out.put("riskLevel", level.name());
        out.put("kycRiskScore", kycScore);
        out.put("velocityRiskScore", velocityScore);
        out.put("amountAnomalyScore", amountScore);
        out.put("failedTxnScore", failedScore);
        out.put("alertHistoryScore", alertScore);
        out.put("explainableFactors", profile.getExplainableFactors());
        out.put("assessedBy", username);
        out.put("assessedAt", profile.getAssessedAt());
        return out;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> analyzeLoanRisks(String username, String branchCodeParam, String filterRisk) {
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        List<Loan> loans = loanRepository.searchBranchLoans(
                branch.getId(), null, null, null, null, null, null, null, null, PageRequest.of(0, 200)).getContent();

        return loans.stream().map(l -> {
            List<String> indicators = new ArrayList<>();
            int riskPts = 0;
            String kyc = l.getCustomer() != null ? l.getCustomer().getKycStatus() : "UNKNOWN";
            if (!"VERIFIED".equalsIgnoreCase(kyc)) {
                riskPts += 35;
                indicators.add("Incomplete KYC (" + kyc + ")");
            }
            if (l.getDtiRatio() != null && l.getDtiRatio().compareTo(new BigDecimal("45.00")) > 0) {
                riskPts += 25;
                indicators.add("Elevated DTI (" + l.getDtiRatio() + "%)");
            }
            if (l.getCreditScore() != null && l.getCreditScore() < 650) {
                riskPts += 25;
                indicators.add("Low credit score (" + l.getCreditScore() + ")");
            }
            long overdueCount = scheduleRepository.findByLoanIdOrderByInstallmentNumberAsc(l.getId()).stream()
                    .filter(s -> "OVERDUE".equalsIgnoreCase(s.getStatus())).count();
            if (overdueCount > 0) {
                riskPts += 30;
                indicators.add(overdueCount + " overdue EMI installments");
            }

            String riskLevel = riskPts >= 60 ? "CRITICAL" : riskPts >= 40 ? "HIGH" : riskPts >= 20 ? "MEDIUM" : "LOW";
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("loanId", l.getLoanId());
            m.put("customerNumber", l.getCustomer() != null ? l.getCustomer().getCustomerNumber() : null);
            m.put("loanCategory", l.getLoanCategory());
            m.put("amount", l.getAmount());
            m.put("status", l.getStatus() != null ? l.getStatus().name() : null);
            m.put("verificationStatus", kyc);
            m.put("overdueInstallments", overdueCount);
            m.put("riskClassification", riskLevel);
            m.put("riskScore", Math.min(100, riskPts));
            m.put("riskIndicators", indicators.isEmpty() ? "Within underwriting thresholds" : String.join(" | ", indicators));
            return m;
        }).filter(m -> filterRisk == null || filterRisk.isBlank() || "ALL".equalsIgnoreCase(filterRisk)
                || filterRisk.equalsIgnoreCase(String.valueOf(m.get("riskClassification"))))
                .collect(Collectors.toList());
    }

    @Transactional
    public Map<String, Object> escalateSuspiciousLoan(String username, String loanId, BranchRequests.ReasonNoteRequest req) {
        User actor = accessService.getUser(username);
        Loan loan = loanRepository.findByLoanId(loanId)
                .orElseThrow(() -> new InvalidTransactionException("Loan not found: " + loanId));
        Branch branch = loan.getBranch() != null ? loan.getBranch() : loan.getCustomer().getBranch();
        accessService.assertBranchAccess(username, branch);

        RiskEscalation esc = new RiskEscalation();
        esc.setEscalationRef("RSK-LN-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
        esc.setBranch(branch);
        esc.setEntityType("LOAN");
        esc.setEntityRef(loanId);
        esc.setEscalatedBy(username);
        esc.setEscalatedTo("BRANCH_MANAGER_CREDIT_RISK");
        esc.setPriority("HIGH");
        esc.setReason(req.getReason());
        escalationRepository.save(esc);

        accessService.recordAudit(branch, actor, "LOAN_RISK_ESCALATED", "LOAN",
                loanId, "ESCALATED", req.getReason(), "EscalationRef=" + esc.getEscalationRef());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("escalationRef", esc.getEscalationRef());
        out.put("loanId", loanId);
        out.put("status", "ESCALATED");
        return out;
    }
}
