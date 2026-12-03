package com.bank.transaction.service;

import com.bank.transaction.dto.branch.BranchApprovalDto;
import com.bank.transaction.dto.branch.BranchDashboardResponse;
import com.bank.transaction.dto.branch.BranchEmployeeDto;
import com.bank.transaction.dto.branch.BranchManagerProfileDto;
import com.bank.transaction.dto.branch.BranchSummaryDto;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class BranchAnalyticsService {

    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("yyyy-MM");

    private final BranchAccessService accessService;
    private final CustomerRepository customerRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final LoanRepository loanRepository;
    private final LoanRepaymentScheduleRepository scheduleRepository;
    private final TellerProfileRepository tellerProfileRepository;
    private final LoanOfficerProfileRepository loanOfficerProfileRepository;
    private final BranchManagerProfileRepository managerProfileRepository;
    private final TellerDrawerRepository drawerRepository;
    private final CashReconciliationRepository reconciliationRepository;
    private final BranchApprovalRequestRepository branchApprovalRepository;
    private final TellerApprovalRequestRepository tellerApprovalRepository;
    private final TransactionReversalRequestRepository reversalRepository;
    private final LoanApprovalRequestRepository loanApprovalRepository;
    private final ServiceRequestRepository serviceRequestRepository;
    private final CustomerComplaintRepository complaintRepository;
    private final FraudAlertRepository fraudAlertRepository;
    private final EmployeeAssignmentRepository assignmentRepository;

    public BranchAnalyticsService(BranchAccessService accessService,
                                  CustomerRepository customerRepository,
                                  AccountRepository accountRepository,
                                  TransactionRepository transactionRepository,
                                  LoanRepository loanRepository,
                                  LoanRepaymentScheduleRepository scheduleRepository,
                                  TellerProfileRepository tellerProfileRepository,
                                  LoanOfficerProfileRepository loanOfficerProfileRepository,
                                  BranchManagerProfileRepository managerProfileRepository,
                                  TellerDrawerRepository drawerRepository,
                                  CashReconciliationRepository reconciliationRepository,
                                  BranchApprovalRequestRepository branchApprovalRepository,
                                  TellerApprovalRequestRepository tellerApprovalRepository,
                                  TransactionReversalRequestRepository reversalRepository,
                                  LoanApprovalRequestRepository loanApprovalRepository,
                                  ServiceRequestRepository serviceRequestRepository,
                                  CustomerComplaintRepository complaintRepository,
                                  FraudAlertRepository fraudAlertRepository,
                                  EmployeeAssignmentRepository assignmentRepository) {
        this.accessService = accessService;
        this.customerRepository = customerRepository;
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.loanRepository = loanRepository;
        this.scheduleRepository = scheduleRepository;
        this.tellerProfileRepository = tellerProfileRepository;
        this.loanOfficerProfileRepository = loanOfficerProfileRepository;
        this.managerProfileRepository = managerProfileRepository;
        this.drawerRepository = drawerRepository;
        this.reconciliationRepository = reconciliationRepository;
        this.branchApprovalRepository = branchApprovalRepository;
        this.tellerApprovalRepository = tellerApprovalRepository;
        this.reversalRepository = reversalRepository;
        this.loanApprovalRepository = loanApprovalRepository;
        this.serviceRequestRepository = serviceRequestRepository;
        this.complaintRepository = complaintRepository;
        this.fraudAlertRepository = fraudAlertRepository;
        this.assignmentRepository = assignmentRepository;
    }

    @Transactional(readOnly = true)
    public BranchDashboardResponse getDashboard(String username, String branchCodeParam) {
        User user = accessService.getUser(username);
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        Long branchId = branch.getId();
        BranchManagerProfile managerProfile = accessService.requireManagerProfile(username);

        List<Customer> branchCustomers = customerRepository.searchCustomers(branchId, null, null, PageRequest.of(0, 500)).getContent();
        List<Account> branchAccounts = accountRepository.findByBranchId(branchId);
        List<Transaction> branchTxns = transactionRepository.searchBranchTransactions(
                branchId, null, null, null, null, null, PageRequest.of(0, 500)).getContent();
        List<Loan> branchLoans = loanRepository.searchBranchLoans(
                branchId, null, null, null, null, null, null, null, null, PageRequest.of(0, 500)).getContent();
        List<TellerDrawer> branchDrawers = drawerRepository.findByBranchIdOrderByBusinessDateDesc(branchId);
        List<CashReconciliation> branchRecons = reconciliationRepository.findByBranchIdOrderByCreatedAtDesc(branchId);

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        OffsetDateTime startOfToday = today.atStartOfDay().atOffset(ZoneOffset.UTC);

        BigDecimal totalDeposits = branchTxns.stream()
                .filter(t -> t.getStatus() == TransactionStatus.SUCCESS && t.getType() == TransactionType.DEPOSIT)
                .map(Transaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalWithdrawals = branchTxns.stream()
                .filter(t -> t.getStatus() == TransactionStatus.SUCCESS && t.getType() == TransactionType.WITHDRAWAL)
                .map(Transaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long txnsToday = branchTxns.stream()
                .filter(t -> t.getCreatedAt() != null && !t.getCreatedAt().isBefore(startOfToday))
                .count();

        long activeAccounts = branchAccounts.stream().filter(a -> a.getStatus() == AccountStatus.ACTIVE).count();

        Set<LoanStatus> activeLoanStatuses = Set.of(LoanStatus.APPROVED, LoanStatus.DISBURSED, LoanStatus.DISBURSEMENT_PENDING);
        Set<LoanStatus> pendingLoanStatuses = Set.of(LoanStatus.PENDING, LoanStatus.SUBMITTED, LoanStatus.UNDER_REVIEW,
                LoanStatus.DOCUMENT_VERIFICATION, LoanStatus.CREDIT_ASSESSMENT, LoanStatus.APPROVAL_PENDING, LoanStatus.ADDITIONAL_INFORMATION_REQUIRED);

        long activeLoans = branchLoans.stream().filter(l -> activeLoanStatuses.contains(l.getStatus())).count();
        long pendingLoans = branchLoans.stream().filter(l -> pendingLoanStatuses.contains(l.getStatus())).count();

        List<BranchEmployeeDto> employees = collectBranchEmployees(branch, branchTxns, branchLoans, branchDrawers);

        // Today / latest drawer balances + branch vault cash
        Map<String, TellerDrawer> latestDrawerPerCode = new LinkedHashMap<>();
        for (TellerDrawer d : branchDrawers) {
            latestDrawerPerCode.putIfAbsent(d.getDrawerCode(), d);
        }
        BigDecimal totalDrawerCash = latestDrawerPerCode.values().stream()
                .filter(d -> "OPEN".equalsIgnoreCase(d.getStatus()))
                .map(TellerDrawer::getCurrentBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal vaultCash = branch.getVaultCashBalance() != null ? branch.getVaultCashBalance() : BigDecimal.ZERO;
        BigDecimal branchCashPosition = vaultCash.add(totalDrawerCash);

        List<BranchApprovalDto> pendingApprovalsList = buildPendingApprovalsSnapshot(branch, managerProfile);

        Set<Long> branchAccountIds = branchAccounts.stream().map(Account::getId).collect(Collectors.toSet());
        List<FraudAlert> branchAlerts = fraudAlertRepository.findAll().stream()
                .filter(a -> a.getAccountId() != null && branchAccountIds.contains(a.getAccountId()))
                .sorted(Comparator.comparing(FraudAlert::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());

        long openFraudCount = branchAlerts.stream()
                .filter(a -> a.getStatus() == FraudAlertStatus.NEW || a.getStatus() == FraudAlertStatus.UNDER_REVIEW || a.getStatus() == FraudAlertStatus.ESCALATED)
                .count();

        List<CustomerComplaint> openComplaints = complaintRepository.findByBranchIdOrderByCreatedAtDesc(branchId, PageRequest.of(0, 100))
                .getContent().stream()
                .filter(c -> !"RESOLVED".equalsIgnoreCase(c.getStatus()) && !"CLOSED".equalsIgnoreCase(c.getStatus()))
                .collect(Collectors.toList());

        long kycPending = branchCustomers.stream().filter(c -> !"VERIFIED".equalsIgnoreCase(c.getKycStatus())).count();

        Set<Long> branchLoanIds = branchLoans.stream().map(Loan::getId).collect(Collectors.toSet());
        List<LoanRepaymentSchedule> branchSchedules = branchLoanIds.isEmpty() ? List.of() :
                scheduleRepository.findAll().stream()
                        .filter(s -> s.getLoan() != null && branchLoanIds.contains(s.getLoan().getId()))
                        .collect(Collectors.toList());
        long overdueLoansCount = branchSchedules.stream()
                .filter(s -> "OVERDUE".equalsIgnoreCase(s.getStatus()))
                .map(s -> s.getLoan().getId())
                .distinct()
                .count();

        BranchDashboardResponse res = new BranchDashboardResponse();
        res.setBranchInfo(toBranchSummary(branch));
        res.setManagerProfile(toManagerProfileDto(user, managerProfile, branch));

        res.setTotalBranchCustomers(branchCustomers.size());
        res.setTotalActiveAccounts(activeAccounts);
        res.setTotalBranchDeposits(totalDeposits);
        res.setTotalBranchWithdrawals(totalWithdrawals);
        res.setTotalTransactionsToday(txnsToday);
        res.setTotalActiveLoans(activeLoans);
        res.setPendingLoanApplications(pendingLoans);
        res.setPendingApprovals(pendingApprovalsList.size());
        res.setTotalBranchEmployees(employees.size());
        res.setBranchCashPosition(branchCashPosition);

        res.setKycPendingCount(kycPending);
        res.setOpenComplaintsCount(openComplaints.size());
        res.setOpenFraudAlertsCount(openFraudCount);
        res.setOverdueLoansCount(overdueLoansCount);

        // 8 Analytics Charts
        res.setDailyTransactionVolumeChart(buildDailyTxnChart(branchTxns));
        res.setMonthlyDepositsVsWithdrawalsChart(buildMonthlyDepositsWithdrawalsChart(branchTxns));
        res.setLoanPortfolioDistributionChart(buildLoanPortfolioChart(branchLoans));
        res.setCustomerGrowthChart(buildCustomerGrowthChart(branchCustomers));
        res.setTransactionTypeDistributionChart(buildTransactionTypeChart(branchTxns));
        res.setEmployeePerformanceChart(buildEmployeePerformanceChart(employees));
        res.setLoanRepaymentOverdueChart(buildLoanRepaymentOverdueChart(branchSchedules));
        res.setBranchCashPositionTrendChart(buildCashPositionTrendChart(vaultCash, branchDrawers));

        // 8 Operational Panels
        res.setRecentTransactions(branchTxns.stream().limit(8).map(this::toTxnRow).collect(Collectors.toList()));
        res.setPendingApprovalQueue(pendingApprovalsList.stream().limit(8).collect(Collectors.toList()));
        res.setLatestFraudAlerts(branchAlerts.stream().limit(8).map(this::toFraudRow).collect(Collectors.toList()));
        res.setBranchEmployees(employees);
        res.setTellerCashPositions(latestDrawerPerCode.values().stream().map(this::toDrawerRow).collect(Collectors.toList()));
        res.setLoanApplicationsAwaitingReview(branchLoans.stream()
                .filter(l -> pendingLoanStatuses.contains(l.getStatus()))
                .limit(8)
                .map(this::toLoanRow)
                .collect(Collectors.toList()));
        res.setComplaintsRequiringAttention(openComplaints.stream().limit(8).map(this::toComplaintRow).collect(Collectors.toList()));
        res.setCashReconciliationStatuses(branchRecons.stream().limit(8).map(this::toReconRow).collect(Collectors.toList()));

        return res;
    }

    public List<BranchEmployeeDto> collectBranchEmployees(Branch branch,
                                                          List<Transaction> branchTxns,
                                                          List<Loan> branchLoans,
                                                          List<TellerDrawer> branchDrawers) {
        Long branchId = branch.getId();
        List<BranchEmployeeDto> list = new ArrayList<>();
        Map<String, TellerDrawer> drawerByUser = new HashMap<>();
        for (TellerDrawer d : branchDrawers) {
            if (d.getTellerProfile() != null && d.getTellerProfile().getUser() != null) {
                drawerByUser.putIfAbsent(d.getTellerProfile().getUser().getUsername(), d);
            }
        }
        List<EmployeeAssignment> assignments = assignmentRepository.findByBranchIdOrderByCreatedAtDesc(branchId);

        for (TellerProfile tp : tellerProfileRepository.findByBranchId(branchId)) {
            User u = tp.getUser();
            if (u == null) continue;
            // Tellers belong to Teller Ops; Manager profiles belong separately
            boolean isPureManager = u.getRoles().stream().anyMatch(r -> r.getName() == RoleName.BRANCH_MANAGER || r.getName() == RoleName.BANK_MANAGER || r.getName() == RoleName.ADMIN);
            if (isPureManager) continue;
            BranchEmployeeDto dto = new BranchEmployeeDto();
            dto.setUsername(u.getUsername());
            dto.setEmail(u.getEmail());
            dto.setEmployeeId(tp.getEmployeeId());
            dto.setStaffCode(tp.getTellerId());
            dto.setRole("TELLER");
            dto.setDepartment("Branch Cash & Teller Services");
            dto.setBranchCode(branch.getBranchCode());
            dto.setEmploymentStatus(tp.getEmploymentStatus());
            dto.setShiftStatus(tp.getShiftStatus());
            dto.setDrawerCode(tp.getDrawerCode());
            TellerDrawer drw = drawerByUser.get(u.getUsername());
            dto.setCurrentDrawerBalance(drw != null ? drw.getCurrentBalance() : BigDecimal.ZERO);

            List<Transaction> userTxns = branchTxns.stream()
                    .filter(t -> u.getUsername().equalsIgnoreCase(t.getInitiatedBy()))
                    .collect(Collectors.toList());
            dto.setTransactionsProcessed(userTxns.size());
            dto.setVolumeHandled(userTxns.stream().map(Transaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
            dto.setLoansManaged(0);
            dto.setActiveWorkloadCount(assignments.stream()
                    .filter(a -> u.getUsername().equalsIgnoreCase(a.getEmployeeUsername()) && "ACTIVE".equalsIgnoreCase(a.getStatus()))
                    .count());
            dto.setLastActivityAt(userTxns.stream().map(Transaction::getCreatedAt).filter(Objects::nonNull).max(OffsetDateTime::compareTo).orElse(tp.getUpdatedAt()));
            list.add(dto);
        }

        for (LoanOfficerProfile lp : loanOfficerProfileRepository.findByBranchId(branchId)) {
            User u = lp.getUser();
            if (u == null) continue;
            BranchEmployeeDto dto = new BranchEmployeeDto();
            dto.setUsername(u.getUsername());
            dto.setEmail(u.getEmail());
            dto.setEmployeeId(lp.getEmployeeId());
            dto.setStaffCode(lp.getOfficerId());
            dto.setRole("LOAN_OFFICER");
            dto.setDepartment(lp.getDepartment());
            dto.setBranchCode(branch.getBranchCode());
            dto.setEmploymentStatus(lp.getEmploymentStatus());
            dto.setShiftStatus(lp.getShiftStatus());

            List<Loan> assignedLoans = branchLoans.stream()
                    .filter(l -> u.getUsername().equalsIgnoreCase(l.getAssignedOfficer()))
                    .collect(Collectors.toList());
            dto.setLoansManaged(assignedLoans.size());
            dto.setTransactionsProcessed(0);
            dto.setVolumeHandled(assignedLoans.stream().map(Loan::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
            dto.setActiveWorkloadCount(assignedLoans.stream()
                    .filter(l -> l.getStatus() != LoanStatus.PAID && l.getStatus() != LoanStatus.REJECTED && l.getStatus() != LoanStatus.CANCELLED)
                    .count()
                    + assignments.stream().filter(a -> u.getUsername().equalsIgnoreCase(a.getEmployeeUsername()) && "ACTIVE".equalsIgnoreCase(a.getStatus())).count());
            dto.setLastActivityAt(assignedLoans.stream().map(Loan::getUpdatedAt).filter(Objects::nonNull).max(OffsetDateTime::compareTo).orElse(lp.getUpdatedAt()));
            list.add(dto);
        }

        for (BranchManagerProfile mp : managerProfileRepository.findByBranchIdWithDetails(branchId)) {
            User u = mp.getUser();
            if (u == null) continue;
            BranchEmployeeDto dto = new BranchEmployeeDto();
            dto.setUsername(u.getUsername());
            dto.setEmail(u.getEmail());
            dto.setEmployeeId(mp.getEmployeeId());
            dto.setStaffCode(mp.getManagerId());
            dto.setRole("BRANCH_MANAGER");
            dto.setDepartment(mp.getDepartment());
            dto.setBranchCode(branch.getBranchCode());
            dto.setEmploymentStatus(mp.getEmploymentStatus());
            dto.setShiftStatus(mp.getShiftStatus());
            dto.setActiveWorkloadCount(branchApprovalRepository.countByBranchIdAndStatusIn(branchId, List.of("PENDING", "UNDER_REVIEW")));
            dto.setVolumeHandled(BigDecimal.ZERO);
            dto.setLastActivityAt(mp.getUpdatedAt());
            list.add(dto);
        }

        return list;
    }

    private List<BranchApprovalDto> buildPendingApprovalsSnapshot(Branch branch, BranchManagerProfile profile) {
        Long branchId = branch.getId();
        List<BranchApprovalDto> rows = new ArrayList<>();

        for (BranchApprovalRequest req : branchApprovalRepository.findByBranchIdOrderByCreatedAtDesc(branchId)) {
            if ("PENDING".equals(req.getStatus()) || "UNDER_REVIEW".equals(req.getStatus())) {
                BranchApprovalDto dto = new BranchApprovalDto();
                dto.setApprovalRef(req.getApprovalRef());
                dto.setSourceQueue("BRANCH");
                dto.setRequestType(req.getRequestType());
                dto.setInitiatedBy(req.getInitiatedBy());
                dto.setCustomerNumber(req.getCustomerNumber());
                dto.setAccountNumber(req.getAccountNumber());
                dto.setBranchCode(branch.getBranchCode());
                dto.setAmount(req.getAmount());
                dto.setRiskLevel(req.getRiskLevel());
                dto.setStatus(req.getStatus());
                dto.setSubmittedNotes(req.getSubmittedNotes());
                dto.setCreatedAt(req.getCreatedAt());
                dto.setSelfSubmitted(profile.getUser().getUsername().equalsIgnoreCase(req.getInitiatedBy()));
                dto.setExceedsDelegatedLimit(!accessService.withinDelegatedTxnLimit(profile, branch, req.getAmount()));
                rows.add(dto);
            }
        }
        for (TellerApprovalRequest req : tellerApprovalRepository.findByBranchIdOrderByCreatedAtDesc(branchId, PageRequest.of(0, 50))) {
            if ("PENDING".equalsIgnoreCase(req.getStatus())) {
                BranchApprovalDto dto = new BranchApprovalDto();
                dto.setApprovalRef(req.getApprovalId());
                dto.setSourceQueue("TELLER");
                dto.setRequestType(req.getActionType());
                dto.setInitiatedBy(req.getRequestedBy());
                dto.setBranchCode(branch.getBranchCode());
                dto.setAmount(req.getAmount());
                dto.setRiskLevel("MEDIUM");
                dto.setStatus("PENDING");
                dto.setSubmittedNotes(req.getEntityType() + " • " + req.getEntityRef());
                dto.setCreatedAt(req.getCreatedAt());
                dto.setSelfSubmitted(profile.getUser().getUsername().equalsIgnoreCase(req.getRequestedBy()));
                dto.setExceedsDelegatedLimit(!accessService.withinDelegatedTxnLimit(profile, branch, req.getAmount()));
                rows.add(dto);
            }
        }
        for (TransactionReversalRequest rev : reversalRepository.findByBranchIdOrderByCreatedAtDesc(branchId, PageRequest.of(0, 50))) {
            if ("PENDING_APPROVAL".equalsIgnoreCase(rev.getStatus()) || "PENDING".equalsIgnoreCase(rev.getStatus())) {
                BranchApprovalDto dto = new BranchApprovalDto();
                dto.setApprovalRef(rev.getReversalId());
                dto.setSourceQueue("REVERSAL");
                dto.setRequestType("TXN_REVERSAL");
                dto.setInitiatedBy(rev.getRequestedBy());
                dto.setAccountNumber(rev.getAccount() != null ? rev.getAccount().getAccountNumber() : null);
                dto.setBranchCode(branch.getBranchCode());
                dto.setAmount(rev.getAmount());
                dto.setRiskLevel("HIGH");
                dto.setStatus("PENDING");
                dto.setSubmittedNotes(rev.getReason());
                dto.setCreatedAt(rev.getCreatedAt());
                dto.setSelfSubmitted(profile.getUser().getUsername().equalsIgnoreCase(rev.getRequestedBy()));
                dto.setExceedsDelegatedLimit(!accessService.withinDelegatedTxnLimit(profile, branch, rev.getAmount()));
                rows.add(dto);
            }
        }
        for (LoanApprovalRequest lar : loanApprovalRepository.searchApprovals(branchId, "PENDING", PageRequest.of(0, 50))) {
            BranchApprovalDto dto = new BranchApprovalDto();
            dto.setApprovalRef(lar.getApprovalId());
            dto.setSourceQueue("LOAN");
            dto.setRequestType("LOAN_" + lar.getRecommendedAction());
            dto.setInitiatedBy(lar.getSubmittedBy());
            dto.setCustomerNumber(lar.getLoan() != null && lar.getLoan().getCustomer() != null ? lar.getLoan().getCustomer().getCustomerNumber() : null);
            dto.setAccountNumber(lar.getLoan() != null ? lar.getLoan().getLoanId() : null);
            dto.setBranchCode(branch.getBranchCode());
            dto.setAmount(lar.getRecommendedAmount());
            dto.setRiskLevel("MEDIUM");
            dto.setStatus("PENDING");
            dto.setSubmittedNotes(lar.getOfficerRemarks());
            dto.setCreatedAt(lar.getCreatedAt());
            dto.setSelfSubmitted(profile.getUser().getUsername().equalsIgnoreCase(lar.getSubmittedBy()));
            dto.setExceedsDelegatedLimit(!accessService.withinDelegatedLoanLimit(profile, branch, lar.getRecommendedAmount()));
            rows.add(dto);
        }

        rows.sort(Comparator.comparing(BranchApprovalDto::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())));
        return rows;
    }

    private List<Map<String, Object>> buildDailyTxnChart(List<Transaction> txns) {
        Map<String, long[]> byDate = new TreeMap<>();
        Map<String, BigDecimal> volByDate = new TreeMap<>();
        for (Transaction t : txns) {
            if (t.getCreatedAt() == null) continue;
            String d = t.getCreatedAt().atZoneSameInstant(ZoneOffset.UTC).format(DAY_FMT);
            byDate.computeIfAbsent(d, k -> new long[2]);
            byDate.get(d)[0]++;
            if (t.getStatus() == TransactionStatus.SUCCESS) {
                byDate.get(d)[1]++;
                volByDate.merge(d, t.getAmount(), BigDecimal::add);
            }
        }
        return byDate.entrySet().stream().map(e -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("date", e.getKey());
            row.put("count", e.getValue()[0]);
            row.put("successCount", e.getValue()[1]);
            row.put("volume", volByDate.getOrDefault(e.getKey(), BigDecimal.ZERO));
            return row;
        }).collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildMonthlyDepositsWithdrawalsChart(List<Transaction> txns) {
        Map<String, BigDecimal[]> map = new TreeMap<>();
        for (Transaction t : txns) {
            if (t.getCreatedAt() == null || t.getStatus() != TransactionStatus.SUCCESS) continue;
            String m = t.getCreatedAt().atZoneSameInstant(ZoneOffset.UTC).format(MONTH_FMT);
            map.computeIfAbsent(m, k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            if (t.getType() == TransactionType.DEPOSIT) {
                map.get(m)[0] = map.get(m)[0].add(t.getAmount());
            } else if (t.getType() == TransactionType.WITHDRAWAL) {
                map.get(m)[1] = map.get(m)[1].add(t.getAmount());
            }
        }
        return map.entrySet().stream().map(e -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("month", e.getKey());
            row.put("deposits", e.getValue()[0]);
            row.put("withdrawals", e.getValue()[1]);
            return row;
        }).collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildLoanPortfolioChart(List<Loan> loans) {
        Map<String, Long> counts = new LinkedHashMap<>();
        Map<String, BigDecimal> sums = new LinkedHashMap<>();
        for (Loan l : loans) {
            String cat = l.getLoanCategory() != null ? l.getLoanCategory() : "GENERAL";
            counts.merge(cat, 1L, Long::sum);
            sums.merge(cat, l.getAmount() != null ? l.getAmount() : BigDecimal.ZERO, BigDecimal::add);
        }
        return counts.entrySet().stream().map(e -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("category", e.getKey());
            row.put("count", e.getValue());
            row.put("amount", sums.getOrDefault(e.getKey(), BigDecimal.ZERO));
            return row;
        }).collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildCustomerGrowthChart(List<Customer> customers) {
        Map<String, Long> monthly = new TreeMap<>();
        for (Customer c : customers) {
            if (c.getCreatedAt() == null) continue;
            String m = c.getCreatedAt().atZoneSameInstant(ZoneOffset.UTC).format(MONTH_FMT);
            monthly.merge(m, 1L, Long::sum);
        }
        long cumulative = 0;
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map.Entry<String, Long> e : monthly.entrySet()) {
            cumulative += e.getValue();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("month", e.getKey());
            row.put("newCustomers", e.getValue());
            row.put("totalCustomers", cumulative);
            out.add(row);
        }
        return out;
    }

    private List<Map<String, Object>> buildTransactionTypeChart(List<Transaction> txns) {
        Map<String, Long> counts = new LinkedHashMap<>();
        Map<String, BigDecimal> amounts = new LinkedHashMap<>();
        for (Transaction t : txns) {
            String type = t.getType() != null ? t.getType().name() : "OTHER";
            counts.merge(type, 1L, Long::sum);
            amounts.merge(type, t.getAmount() != null ? t.getAmount() : BigDecimal.ZERO, BigDecimal::add);
        }
        return counts.entrySet().stream().map(e -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("type", e.getKey());
            row.put("count", e.getValue());
            row.put("amount", amounts.getOrDefault(e.getKey(), BigDecimal.ZERO));
            return row;
        }).collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildEmployeePerformanceChart(List<BranchEmployeeDto> employees) {
        return employees.stream()
                .filter(e -> !"BRANCH_MANAGER".equals(e.getRole()))
                .map(e -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("name", e.getUsername());
                    row.put("role", e.getRole());
                    row.put("transactions", e.getTransactionsProcessed());
                    row.put("loans", e.getLoansManaged());
                    row.put("workload", e.getActiveWorkloadCount());
                    return row;
                })
                .collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildLoanRepaymentOverdueChart(List<LoanRepaymentSchedule> schedules) {
        Map<String, long[]> byMonth = new TreeMap<>();
        for (LoanRepaymentSchedule s : schedules) {
            if (s.getDueDate() == null) continue;
            String m = s.getDueDate().format(MONTH_FMT);
            byMonth.computeIfAbsent(m, k -> new long[3]);
            if ("PAID".equalsIgnoreCase(s.getStatus())) byMonth.get(m)[0]++;
            else if ("OVERDUE".equalsIgnoreCase(s.getStatus())) byMonth.get(m)[1]++;
            else byMonth.get(m)[2]++;
        }
        return byMonth.entrySet().stream().limit(12).map(e -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("month", e.getKey());
            row.put("paid", e.getValue()[0]);
            row.put("overdue", e.getValue()[1]);
            row.put("upcoming", e.getValue()[2]);
            return row;
        }).collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildCashPositionTrendChart(BigDecimal vaultCash, List<TellerDrawer> drawers) {
        Map<String, BigDecimal> drawerByDate = new TreeMap<>();
        for (TellerDrawer d : drawers) {
            if (d.getBusinessDate() == null) continue;
            drawerByDate.merge(d.getBusinessDate().toString(), d.getCurrentBalance(), BigDecimal::add);
        }
        return drawerByDate.entrySet().stream().map(e -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("date", e.getKey());
            row.put("drawerCash", e.getValue());
            row.put("totalCash", vaultCash.add(e.getValue()));
            return row;
        }).collect(Collectors.toList());
    }

    private Map<String, Object> toTxnRow(Transaction t) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("transactionId", t.getTransactionId());
        row.put("type", t.getType() != null ? t.getType().name() : null);
        row.put("amount", t.getAmount());
        row.put("status", t.getStatus() != null ? t.getStatus().name() : null);
        row.put("sourceAccount", t.getSourceAccount() != null ? t.getSourceAccount().getAccountNumber() : null);
        row.put("destinationAccount", t.getDestinationAccount() != null ? t.getDestinationAccount().getAccountNumber() : null);
        row.put("initiatedBy", t.getInitiatedBy());
        row.put("createdAt", t.getCreatedAt());
        return row;
    }

    private Map<String, Object> toFraudRow(FraudAlert a) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", a.getId());
        row.put("transactionId", a.getTransactionId());
        row.put("accountId", a.getAccountId());
        row.put("status", a.getStatus() != null ? a.getStatus().name() : null);
        row.put("riskScore", a.getRiskAssessment() != null ? a.getRiskAssessment().getRiskScore() : 0);
        row.put("riskLevel", a.getRiskAssessment() != null && a.getRiskAssessment().getRiskLevel() != null ? a.getRiskAssessment().getRiskLevel().name() : "LOW");
        row.put("triggeredRule", a.getRiskAssessment() != null ? a.getRiskAssessment().getTriggeredRule() : null);
        row.put("createdAt", a.getCreatedAt());
        return row;
    }

    private Map<String, Object> toDrawerRow(TellerDrawer d) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("drawerCode", d.getDrawerCode());
        row.put("tellerUsername", d.getTellerProfile() != null && d.getTellerProfile().getUser() != null ? d.getTellerProfile().getUser().getUsername() : "Unknown");
        row.put("openingBalance", d.getOpeningBalance());
        row.put("cashReceived", d.getCashReceived());
        row.put("cashPaidOut", d.getCashPaidOut());
        row.put("currentBalance", d.getCurrentBalance());
        row.put("status", d.getStatus());
        row.put("businessDate", d.getBusinessDate());
        return row;
    }

    private Map<String, Object> toLoanRow(Loan l) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("loanId", l.getLoanId());
        row.put("customerName", l.getCustomer() != null ? l.getCustomer().getFirstName() + " " + l.getCustomer().getLastName() : "N/A");
        row.put("loanCategory", l.getLoanCategory());
        row.put("amount", l.getAmount());
        row.put("status", l.getStatus() != null ? l.getStatus().name() : null);
        row.put("assignedOfficer", l.getAssignedOfficer());
        row.put("creditScore", l.getCreditScore());
        row.put("createdAt", l.getCreatedAt());
        return row;
    }

    private Map<String, Object> toComplaintRow(CustomerComplaint c) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("complaintId", c.getComplaintId());
        row.put("subject", c.getSubject());
        row.put("category", c.getCategory());
        row.put("priority", c.getPriority());
        row.put("status", c.getStatus());
        row.put("escalated", c.isEscalated());
        row.put("createdAt", c.getCreatedAt());
        return row;
    }

    private Map<String, Object> toReconRow(CashReconciliation r) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("reconciliationId", r.getReconciliationId());
        row.put("businessDate", r.getBusinessDate());
        row.put("systemExpectedBalance", r.getSystemExpectedBalance());
        row.put("declaredPhysicalCash", r.getDeclaredPhysicalCash());
        row.put("varianceAmount", r.getVarianceAmount());
        row.put("varianceType", r.getVarianceType());
        row.put("status", r.getStatus());
        row.put("submittedBy", r.getSubmittedBy());
        return row;
    }

    public BranchSummaryDto toBranchSummary(Branch branch) {
        BranchSummaryDto dto = new BranchSummaryDto();
        dto.setId(branch.getId());
        dto.setBranchCode(branch.getBranchCode());
        dto.setBranchName(branch.getBranchName());
        dto.setCity(branch.getCity());
        dto.setIfscCode(branch.getIfscCode());
        dto.setStatus(branch.getStatus());
        dto.setOperatingHours(branch.getOperatingHours());
        dto.setOperationalStatus(branch.getOperationalStatus());
        dto.setVaultCashBalance(branch.getVaultCashBalance());
        dto.setDailyCashLimit(branch.getDailyCashLimit());
        dto.setHighValueTxnThreshold(branch.getHighValueTxnThreshold());
        dto.setDelegatedLoanApprovalLimit(branch.getDelegatedLoanApprovalLimit());
        return dto;
    }

    public BranchManagerProfileDto toManagerProfileDto(User user, BranchManagerProfile profile, Branch branch) {
        BranchManagerProfileDto dto = new BranchManagerProfileDto();
        dto.setUsername(user.getUsername());
        dto.setEmail(user.getEmail());
        dto.setEmployeeId(profile.getEmployeeId());
        dto.setManagerId(profile.getManagerId());
        dto.setBranchCode(branch.getBranchCode());
        dto.setBranchName(branch.getBranchName());
        dto.setCity(branch.getCity());
        dto.setIfscCode(branch.getIfscCode());
        dto.setDepartment(profile.getDepartment());
        dto.setEmploymentStatus(profile.getEmploymentStatus());
        dto.setShiftStatus(profile.getShiftStatus());
        dto.setDelegatedTxnLimit(profile.getDelegatedTxnLimit());
        dto.setDelegatedLoanLimit(profile.getDelegatedLoanLimit());
        dto.setRoles(user.getRoles().stream().map(r -> r.getName().name()).sorted().collect(Collectors.toList()));
        dto.setPermissions(user.getRoles().stream()
                .flatMap(r -> r.getPermissions().stream())
                .map(Permission::getName)
                .distinct()
                .sorted()
                .collect(Collectors.toList()));
        return dto;
    }
}
