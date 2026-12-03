package com.bank.transaction.service;

import com.bank.transaction.model.*;
import com.bank.transaction.repository.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class BranchReportService {

    private final BranchAccessService accessService;
    private final TransactionRepository transactionRepository;
    private final CustomerRepository customerRepository;
    private final LoanRepository loanRepository;
    private final CashReconciliationRepository reconciliationRepository;
    private final BranchAnalyticsService analyticsService;
    private final TellerDrawerRepository drawerRepository;

    public BranchReportService(BranchAccessService accessService,
                               TransactionRepository transactionRepository,
                               CustomerRepository customerRepository,
                               LoanRepository loanRepository,
                               CashReconciliationRepository reconciliationRepository,
                               BranchAnalyticsService analyticsService,
                               TellerDrawerRepository drawerRepository) {
        this.accessService = accessService;
        this.transactionRepository = transactionRepository;
        this.customerRepository = customerRepository;
        this.loanRepository = loanRepository;
        this.reconciliationRepository = reconciliationRepository;
        this.analyticsService = analyticsService;
        this.drawerRepository = drawerRepository;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> generateReport(String username, String branchCodeParam,
                                              String reportType, LocalDate fromDate, LocalDate toDate) {
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        Long branchId = branch.getId();
        OffsetDateTime since = fromDate != null ? fromDate.atStartOfDay().atOffset(ZoneOffset.UTC) : null;
        OffsetDateTime until = toDate != null ? toDate.plusDays(1).atStartOfDay().minusNanos(1).atOffset(ZoneOffset.UTC) : null;

        List<Transaction> txns = transactionRepository.searchBranchTransactions(
                branchId, null, null, since, until, null, PageRequest.of(0, 500)).getContent();
        List<Loan> loans = loanRepository.searchBranchLoans(
                branchId, null, null, null, null, null, null, since, until, PageRequest.of(0, 500)).getContent();
        List<Customer> customers = customerRepository.searchCustomers(branchId, null, null, PageRequest.of(0, 500)).getContent();
        List<CashReconciliation> recons = reconciliationRepository.findByBranchIdOrderByCreatedAtDesc(branchId);

        BigDecimal depositSum = txns.stream()
                .filter(t -> t.getType() == TransactionType.DEPOSIT && t.getStatus() == TransactionStatus.SUCCESS)
                .map(Transaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal withdrawalSum = txns.stream()
                .filter(t -> t.getType() == TransactionType.WITHDRAWAL && t.getStatus() == TransactionStatus.SUCCESS)
                .map(Transaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal transferSum = txns.stream()
                .filter(t -> t.getType() == TransactionType.TRANSFER && t.getStatus() == TransactionStatus.SUCCESS)
                .map(Transaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal loanDisbursedSum = loans.stream()
                .filter(l -> l.getStatus() == LoanStatus.DISBURSED)
                .map(Loan::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("reportType", reportType != null ? reportType : "DAILY_BRANCH");
        report.put("branchCode", branch.getBranchCode());
        report.put("branchName", branch.getBranchName());
        report.put("generatedAt", OffsetDateTime.now());
        report.put("transactionCount", txns.size());
        report.put("depositVolume", depositSum);
        report.put("withdrawalVolume", withdrawalSum);
        report.put("transferVolume", transferSum);
        report.put("loanCount", loans.size());
        report.put("loanDisbursedVolume", loanDisbursedSum);
        report.put("customerCount", customers.size());
        report.put("reconciliationCount", recons.size());
        report.put("employees", analyticsService.collectBranchEmployees(branch, txns, loans, drawerRepository.findByBranchIdOrderByBusinessDateDesc(branchId)));
        report.put("transactions", txns.stream().limit(100).map(t -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("transactionId", t.getTransactionId());
            m.put("type", t.getType() != null ? t.getType().name() : null);
            m.put("status", t.getStatus() != null ? t.getStatus().name() : null);
            m.put("amount", t.getAmount());
            m.put("initiatedBy", t.getInitiatedBy());
            m.put("createdAt", t.getCreatedAt());
            return m;
        }).collect(Collectors.toList()));
        report.put("loans", loans.stream().limit(100).map(l -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("loanId", l.getLoanId());
            m.put("category", l.getLoanCategory());
            m.put("amount", l.getAmount());
            m.put("status", l.getStatus() != null ? l.getStatus().name() : null);
            m.put("assignedOfficer", l.getAssignedOfficer());
            m.put("createdAt", l.getCreatedAt());
            return m;
        }).collect(Collectors.toList()));

        return report;
    }

    @Transactional(readOnly = true)
    public String exportCsv(String username, String branchCodeParam, LocalDate fromDate, LocalDate toDate) {
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        OffsetDateTime since = fromDate != null ? fromDate.atStartOfDay().atOffset(ZoneOffset.UTC) : null;
        OffsetDateTime until = toDate != null ? toDate.plusDays(1).atStartOfDay().minusNanos(1).atOffset(ZoneOffset.UTC) : null;
        List<Transaction> txns = transactionRepository.searchBranchTransactions(
                branch.getId(), null, null, since, until, null, PageRequest.of(0, 500)).getContent();

        StringBuilder sb = new StringBuilder();
        sb.append("BranchCode,TransactionId,Type,Status,Amount,SourceAccount,DestinationAccount,InitiatedBy,CreatedAt\n");
        for (Transaction t : txns) {
            sb.append(csv(branch.getBranchCode())).append(',')
              .append(csv(t.getTransactionId())).append(',')
              .append(csv(t.getType() != null ? t.getType().name() : "")).append(',')
              .append(csv(t.getStatus() != null ? t.getStatus().name() : "")).append(',')
              .append(t.getAmount() != null ? t.getAmount() : BigDecimal.ZERO).append(',')
              .append(csv(t.getSourceAccount() != null ? t.getSourceAccount().getAccountNumber() : "")).append(',')
              .append(csv(t.getDestinationAccount() != null ? t.getDestinationAccount().getAccountNumber() : "")).append(',')
              .append(csv(t.getInitiatedBy())).append(',')
              .append(t.getCreatedAt()).append('\n');
        }
        return sb.toString();
    }

    private String csv(String v) {
        if (v == null) return "";
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }
}
