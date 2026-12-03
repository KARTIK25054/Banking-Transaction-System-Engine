package com.bank.transaction.service;

import com.bank.transaction.dto.AccountRiskProfileResponse;
import com.bank.transaction.dto.AccountStatusHistoryResponse;
import com.bank.transaction.dto.AccountTransactionLimitResponse;
import com.bank.transaction.dto.NotificationEvent;
import com.bank.transaction.dto.branch.*;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class BranchManagerService {

    private final BranchAccessService accessService;
    private final BranchAnalyticsService analyticsService;
    private final ApprovalService approvalService;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final AccountRepository accountRepository;
    private final AccountService accountService;
    private final TransactionRepository transactionRepository;
    private final TransactionAuditRepository transactionAuditRepository;
    private final LoanRepository loanRepository;
    private final LoanCreditAssessmentRepository loanAssessmentRepository;
    private final LoanRepaymentScheduleRepository scheduleRepository;
    private final LoanStatusHistoryRepository loanHistoryRepository;
    private final TellerDrawerRepository drawerRepository;
    private final CashReconciliationRepository reconciliationRepository;
    private final TellerProfileRepository tellerProfileRepository;
    private final LoanOfficerProfileRepository loanOfficerProfileRepository;
    private final EmployeeAssignmentRepository assignmentRepository;
    private final ServiceRequestRepository serviceRequestRepository;
    private final CustomerComplaintRepository complaintRepository;
    private final FraudAlertRepository fraudAlertRepository;
    private final RiskAssessmentRepository riskAssessmentRepository;
    private final FraudAlertEscalationRepository escalationRepository;
    private final SecurityEventRepository securityEventRepository;
    private final OutboxService outboxService;

    public BranchManagerService(BranchAccessService accessService,
                                BranchAnalyticsService analyticsService,
                                ApprovalService approvalService,
                                BranchRepository branchRepository,
                                UserRepository userRepository,
                                CustomerRepository customerRepository,
                                AccountRepository accountRepository,
                                AccountService accountService,
                                TransactionRepository transactionRepository,
                                TransactionAuditRepository transactionAuditRepository,
                                LoanRepository loanRepository,
                                LoanCreditAssessmentRepository loanAssessmentRepository,
                                LoanRepaymentScheduleRepository scheduleRepository,
                                LoanStatusHistoryRepository loanHistoryRepository,
                                TellerDrawerRepository drawerRepository,
                                CashReconciliationRepository reconciliationRepository,
                                TellerProfileRepository tellerProfileRepository,
                                LoanOfficerProfileRepository loanOfficerProfileRepository,
                                EmployeeAssignmentRepository assignmentRepository,
                                ServiceRequestRepository serviceRequestRepository,
                                CustomerComplaintRepository complaintRepository,
                                FraudAlertRepository fraudAlertRepository,
                                RiskAssessmentRepository riskAssessmentRepository,
                                FraudAlertEscalationRepository escalationRepository,
                                SecurityEventRepository securityEventRepository,
                                OutboxService outboxService) {
        this.accessService = accessService;
        this.analyticsService = analyticsService;
        this.approvalService = approvalService;
        this.branchRepository = branchRepository;
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.accountRepository = accountRepository;
        this.accountService = accountService;
        this.transactionRepository = transactionRepository;
        this.transactionAuditRepository = transactionAuditRepository;
        this.loanRepository = loanRepository;
        this.loanAssessmentRepository = loanAssessmentRepository;
        this.scheduleRepository = scheduleRepository;
        this.loanHistoryRepository = loanHistoryRepository;
        this.drawerRepository = drawerRepository;
        this.reconciliationRepository = reconciliationRepository;
        this.tellerProfileRepository = tellerProfileRepository;
        this.loanOfficerProfileRepository = loanOfficerProfileRepository;
        this.assignmentRepository = assignmentRepository;
        this.serviceRequestRepository = serviceRequestRepository;
        this.complaintRepository = complaintRepository;
        this.fraudAlertRepository = fraudAlertRepository;
        this.riskAssessmentRepository = riskAssessmentRepository;
        this.escalationRepository = escalationRepository;
        this.securityEventRepository = securityEventRepository;
        this.outboxService = outboxService;
    }

    @Transactional
    public BranchSummaryDto updateBranchConfig(String username, String branchCodeParam, BranchRequests.BranchConfigUpdateRequest req) {
        User actor = accessService.getUser(username);
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);

        String opStatus = req.getOperationalStatus().trim().toUpperCase();
        if (!Set.of("OPEN", "RESTRICTED", "CLOSED", "MAINTENANCE").contains(opStatus)) {
            throw new InvalidTransactionException("Invalid operational status: " + opStatus);
        }

        branch.setOperatingHours(req.getOperatingHours().trim());
        branch.setOperationalStatus(opStatus);
        if (req.getDailyCashLimit() != null) branch.setDailyCashLimit(req.getDailyCashLimit());
        if (req.getHighValueTxnThreshold() != null) branch.setHighValueTxnThreshold(req.getHighValueTxnThreshold());
        Branch saved = branchRepository.save(branch);

        accessService.recordAudit(saved, actor, "BRANCH_CONFIG_UPDATED", "BRANCH",
                saved.getBranchCode(), "SUCCESS", req.getReason(),
                "status=" + opStatus + ", hours=" + saved.getOperatingHours());
        return analyticsService.toBranchSummary(saved);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getEmployeesOverview(String username, String branchCodeParam, String roleFilter, String statusFilter) {
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        Long branchId = branch.getId();
        List<Transaction> branchTxns = transactionRepository.searchBranchTransactions(
                branchId, null, null, null, null, null, PageRequest.of(0, 500)).getContent();
        List<Loan> branchLoans = loanRepository.searchBranchLoans(
                branchId, null, null, null, null, null, null, null, null, PageRequest.of(0, 500)).getContent();
        List<TellerDrawer> drawers = drawerRepository.findByBranchIdOrderByBusinessDateDesc(branchId);

        List<BranchEmployeeDto> employees = analyticsService.collectBranchEmployees(branch, branchTxns, branchLoans, drawers).stream()
                .filter(e -> roleFilter == null || roleFilter.isBlank() || "ALL".equalsIgnoreCase(roleFilter) || roleFilter.equalsIgnoreCase(e.getRole()))
                .filter(e -> statusFilter == null || statusFilter.isBlank() || "ALL".equalsIgnoreCase(statusFilter) || statusFilter.equalsIgnoreCase(e.getEmploymentStatus()))
                .collect(Collectors.toList());

        List<Map<String, Object>> assignments = assignmentRepository.findByBranchIdOrderByCreatedAtDesc(branchId).stream()
                .map(a -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("assignmentRef", a.getAssignmentRef());
                    m.put("employeeUsername", a.getEmployeeUsername());
                    m.put("employeeRole", a.getEmployeeRole());
                    m.put("targetType", a.getTargetType());
                    m.put("targetRef", a.getTargetRef());
                    m.put("priority", a.getPriority());
                    m.put("status", a.getStatus());
                    m.put("notes", a.getNotes());
                    m.put("assignedBy", a.getAssignedBy());
                    m.put("createdAt", a.getCreatedAt());
                    return m;
                }).collect(Collectors.toList());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("employees", employees);
        out.put("assignments", assignments);
        return out;
    }

    @Transactional
    public Map<String, Object> assignEmployeeTask(String username, BranchRequests.EmployeeAssignRequest req) {
        User actor = accessService.getUser(username);
        Branch branch = accessService.resolveAuthorizedBranch(username, null);
        User targetEmp = accessService.getUser(req.getEmployeeUsername().trim());
        if (accessService.hasRole(targetEmp, RoleName.ADMIN)) {
            throw new AccessDeniedException("Branch Managers cannot assign or alter system administrator accounts");
        }

        // Verify employee belongs to the same branch
        boolean inBranch = tellerProfileRepository.findByUsernameWithDetails(targetEmp.getUsername())
                .map(tp -> tp.getBranch().getId().equals(branch.getId())).orElse(false)
                || loanOfficerProfileRepository.findByUsernameWithDetails(targetEmp.getUsername())
                .map(lp -> lp.getBranch().getId().equals(branch.getId())).orElse(false);

        if (!inBranch) {
            throw new AccessDeniedException("Branch isolation violation: Employee '" + targetEmp.getUsername()
                    + "' is not assigned to branch " + branch.getBranchCode());
        }

        String empRole = accessService.hasRole(targetEmp, RoleName.LOAN_OFFICER) ? "LOAN_OFFICER" : "TELLER";
        EmployeeAssignment ea = new EmployeeAssignment();
        ea.setAssignmentRef("ASG-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
        ea.setBranch(branch);
        ea.setEmployeeUsername(targetEmp.getUsername());
        ea.setEmployeeRole(empRole);
        ea.setTargetType(req.getTargetType().trim().toUpperCase());
        ea.setTargetRef(req.getTargetRef().trim());
        ea.setAssignedBy(username);
        ea.setPriority(req.getPriority() != null ? req.getPriority().toUpperCase() : "NORMAL");
        ea.setNotes(req.getNotes());
        assignmentRepository.save(ea);

        if ("LOAN".equalsIgnoreCase(ea.getTargetType())) {
            loanRepository.findByLoanId(ea.getTargetRef()).ifPresent(loan -> {
                accessService.assertBranchAccess(username, loan.getBranch());
                loan.setAssignedOfficer(targetEmp.getUsername());
                loanRepository.save(loan);
            });
        }

        accessService.recordAudit(branch, actor, "EMPLOYEE_ASSIGNED", ea.getTargetType(), ea.getTargetRef(),
                "SUCCESS", req.getNotes(), "Assigned to " + targetEmp.getUsername());
        outboxService.publishNotificationEvent(new NotificationEvent(
                "BRANCH_ASSIGNMENT", null, null, targetEmp.getId(), targetEmp.getUsername(), null,
                "New Branch Assignment (" + ea.getTargetType() + ")",
                "Assigned " + ea.getTargetRef() + " by " + username + ": " + req.getNotes(), "INFO"));

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("assignmentRef", ea.getAssignmentRef());
        m.put("employeeUsername", ea.getEmployeeUsername());
        m.put("targetRef", ea.getTargetRef());
        m.put("status", ea.getStatus());
        return m;
    }

    @Transactional
    public BranchApprovalDto requestEmployeeSuspension(String username, String targetUsername, BranchRequests.SuspensionRequest req) {
        User actor = accessService.getUser(username);
        Branch branch = accessService.resolveAuthorizedBranch(username, null);
        User targetEmp = accessService.getUser(targetUsername.trim());
        if (accessService.hasRole(targetEmp, RoleName.ADMIN)) {
            throw new AccessDeniedException("Branch Managers cannot suspend or modify system administrator roles");
        }
        if (username.equalsIgnoreCase(targetEmp.getUsername())) {
            throw new AccessDeniedException("Cannot initiate self-suspension");
        }
        boolean inBranch = tellerProfileRepository.findByUsernameWithDetails(targetEmp.getUsername())
                .map(tp -> tp.getBranch().getId().equals(branch.getId())).orElse(false)
                || loanOfficerProfileRepository.findByUsernameWithDetails(targetEmp.getUsername())
                .map(lp -> lp.getBranch().getId().equals(branch.getId())).orElse(false);
        if (!inBranch) {
            throw new AccessDeniedException("Branch isolation violation: Target employee belongs to another branch");
        }

        BranchRequests.CreateApprovalRequest apr = new BranchRequests.CreateApprovalRequest();
        apr.setRequestType(req.getActionType() != null ? req.getActionType() : "EMPLOYEE_SUSPENSION");
        apr.setTargetEntityType("EMPLOYEE");
        apr.setTargetEntityRef(targetEmp.getUsername());
        apr.setRiskLevel("HIGH");
        apr.setNotes("HQ Authorization Required — " + req.getReason());
        BranchApprovalDto created = approvalService.createBranchApprovalRequest(username, apr);

        accessService.recordAudit(branch, actor, "EMPLOYEE_SUSPENSION_REQUESTED", "EMPLOYEE", targetEmp.getUsername(),
                "PENDING", req.getReason(), "ApprovalRef=" + created.getApprovalRef());
        return created;
    }

    @Transactional(readOnly = true)
    public Page<Map<String, Object>> searchBranchCustomers(String username, String branchCodeParam, String kycStatus, String q, int page, int size) {
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)), Sort.by(Sort.Direction.DESC, "createdAt"));
        return customerRepository.searchCustomers(branch.getId(), "ALL".equalsIgnoreCase(kycStatus) ? null : kycStatus, q, pageable)
                .map(c -> {
                    List<Account> accs = accountRepository.findByCustomerId(c.getId());
                    boolean hasFrozen = accs.stream().anyMatch(a -> a.getStatus() == AccountStatus.FROZEN);
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("customerNumber", c.getCustomerNumber());
                    m.put("fullName", c.getFirstName() + " " + c.getLastName());
                    m.put("maskedEmail", accessService.maskEmail(c.getEmail()));
                    m.put("maskedPhone", accessService.maskPhone(c.getPhone()));
                    m.put("kycStatus", c.getKycStatus());
                    m.put("branchCode", c.getBranch() != null ? c.getBranch().getBranchCode() : null);
                    m.put("accountCount", accs.size());
                    m.put("totalBalance", accs.stream().map(Account::getBalance).reduce(BigDecimal.ZERO, BigDecimal::add));
                    m.put("accountNumbers", accs.stream().map(Account::getAccountNumber).collect(Collectors.toList()));
                    m.put("riskFlag", hasFrozen ? "HIGH_RISK" : ("VERIFIED".equalsIgnoreCase(c.getKycStatus()) ? "LOW" : "KYC_PENDING"));
                    m.put("createdAt", c.getCreatedAt());
                    return m;
                });
    }

    @Transactional
    public Map<String, Object> reviewCustomerKyc(String username, String customerNumber, BranchRequests.ReasonNoteRequest req) {
        User actor = accessService.getUser(username);
        Customer customer = customerRepository.findByCustomerNumber(customerNumber)
                .orElseThrow(() -> new InvalidTransactionException("Customer not found: " + customerNumber));
        accessService.assertBranchAccess(username, customer.getBranch());

        String targetStatus = req.getStatus() != null ? req.getStatus().trim().toUpperCase() : "VERIFIED";
        if (!Set.of("VERIFIED", "REJECTED", "PENDING").contains(targetStatus)) {
            throw new InvalidTransactionException("Invalid KYC status: " + targetStatus);
        }
        customer.setKycStatus(targetStatus);
        customerRepository.save(customer);

        accessService.recordAudit(customer.getBranch(), actor, "KYC_" + targetStatus, "CUSTOMER",
                customerNumber, "SUCCESS", req.getReason(), "Updated KYC status");

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("customerNumber", customer.getCustomerNumber());
        res.put("kycStatus", customer.getKycStatus());
        res.put("updatedBy", username);
        return res;
    }

    @Transactional(readOnly = true)
    public Page<Map<String, Object>> searchBranchAccounts(String username, String branchCodeParam, String statusStr, String q, int page, int size) {
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        AccountStatus status = null;
        if (statusStr != null && !statusStr.isBlank() && !"ALL".equalsIgnoreCase(statusStr)) {
            status = AccountStatus.valueOf(statusStr.trim().toUpperCase());
        }
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)), Sort.by(Sort.Direction.DESC, "createdAt"));
        return accountRepository.searchBranchAccounts(branch.getId(), status, q, pageable).map(a -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("accountNumber", a.getAccountNumber());
            m.put("customerNumber", a.getCustomer() != null ? a.getCustomer().getCustomerNumber() : null);
            m.put("customerName", a.getCustomer() != null ? a.getCustomer().getFirstName() + " " + a.getCustomer().getLastName() : null);
            m.put("balance", a.getBalance());
            m.put("currency", a.getCurrency());
            m.put("status", a.getStatus().name());
            m.put("branchCode", a.getBranch() != null ? a.getBranch().getBranchCode() : null);
            m.put("createdAt", a.getCreatedAt());
            return m;
        });
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAccountOversightDetail(String username, String accountNumber) {
        Account acc = accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new InvalidTransactionException("Account not found: " + accountNumber));
        accessService.assertBranchAccess(username, acc.getBranch());

        List<AccountStatusHistoryResponse> history = accountService.getAccountStatusHistory(accountNumber);
        AccountTransactionLimitResponse limits = accountService.getAccountLimits(accountNumber);
        AccountRiskProfileResponse risk = accountService.getAccountRiskProfile(accountNumber);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("accountNumber", acc.getAccountNumber());
        out.put("status", acc.getStatus().name());
        out.put("balance", acc.getBalance());
        out.put("currency", acc.getCurrency());
        out.put("limits", limits);
        out.put("riskProfile", risk);
        out.put("statusHistory", history);
        return out;
    }

    @Transactional
    public BranchApprovalDto requestAccountControlAction(String username, String accountNumber, BranchRequests.ReasonNoteRequest req) {
        Account acc = accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new InvalidTransactionException("Account not found: " + accountNumber));
        accessService.assertBranchAccess(username, acc.getBranch());

        String action = req.getStatus() != null ? req.getStatus().trim().toUpperCase() : "FREEZE";
        String requestType;
        if ("FROZEN".equals(action) || "FREEZE".equals(action)) requestType = "ACCOUNT_FREEZE";
        else if ("ACTIVE".equals(action) || "UNFREEZE".equals(action)) requestType = "ACCOUNT_UNFREEZE";
        else if ("CLOSED".equals(action) || "CLOSE".equals(action)) requestType = "ACCOUNT_CLOSURE";
        else throw new InvalidTransactionException("Unsupported account action: " + action);

        BranchRequests.CreateApprovalRequest apr = new BranchRequests.CreateApprovalRequest();
        apr.setRequestType(requestType);
        apr.setTargetEntityType("ACCOUNT");
        apr.setTargetEntityRef(accountNumber);
        apr.setCustomerNumber(acc.getCustomer() != null ? acc.getCustomer().getCustomerNumber() : null);
        apr.setAccountNumber(accountNumber);
        apr.setAmount(acc.getBalance());
        apr.setRiskLevel("HIGH");
        apr.setNotes(req.getReason());
        return approvalService.createBranchApprovalRequest(username, apr);
    }

    @Transactional(readOnly = true)
    public Page<Map<String, Object>> searchBranchTransactions(String username, String branchCodeParam, String typeStr,
                                                              String statusStr, Boolean highValueOnly, String q, int page, int size) {
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        TransactionType type = (typeStr != null && !typeStr.isBlank() && !"ALL".equalsIgnoreCase(typeStr))
                ? TransactionType.valueOf(typeStr.trim().toUpperCase()) : null;
        TransactionStatus status = (statusStr != null && !statusStr.isBlank() && !"ALL".equalsIgnoreCase(statusStr))
                ? TransactionStatus.valueOf(statusStr.trim().toUpperCase()) : null;

        BigDecimal threshold = branch.getHighValueTxnThreshold() != null ? branch.getHighValueTxnThreshold() : new BigDecimal("200000.00");
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)), Sort.by(Sort.Direction.DESC, "createdAt"));

        return transactionRepository.searchBranchTransactions(branch.getId(), type, status, null, null, q, pageable)
                .map(t -> {
                    boolean hv = t.getAmount() != null && t.getAmount().compareTo(threshold) >= 0;
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("transactionId", t.getTransactionId());
                    m.put("type", t.getType() != null ? t.getType().name() : null);
                    m.put("status", t.getStatus() != null ? t.getStatus().name() : null);
                    m.put("amount", t.getAmount());
                    m.put("highValue", hv);
                    m.put("sourceAccount", t.getSourceAccount() != null ? t.getSourceAccount().getAccountNumber() : null);
                    m.put("destinationAccount", t.getDestinationAccount() != null ? t.getDestinationAccount().getAccountNumber() : null);
                    m.put("initiatedBy", t.getInitiatedBy());
                    m.put("description", t.getFailureReason());
                    m.put("createdAt", t.getCreatedAt());
                    return m;
                });
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getTransactionReceiptAndAudit(String username, String transactionId) {
        Transaction t = transactionRepository.findByTransactionId(transactionId)
                .orElseThrow(() -> new InvalidTransactionException("Transaction not found: " + transactionId));
        Branch targetBranch = t.getSourceAccount() != null ? t.getSourceAccount().getBranch()
                : (t.getDestinationAccount() != null ? t.getDestinationAccount().getBranch() : null);
        accessService.assertBranchAccess(username, targetBranch);

        List<TransactionAudit> audits = transactionAuditRepository.findByTransactionIdOrderByCreatedAtDesc(transactionId);
        RiskAssessment risk = riskAssessmentRepository.findByTransactionId(transactionId).orElse(null);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("transactionId", t.getTransactionId());
        out.put("type", t.getType() != null ? t.getType().name() : null);
        out.put("status", t.getStatus() != null ? t.getStatus().name() : null);
        out.put("amount", t.getAmount());
        out.put("sourceAccount", t.getSourceAccount() != null ? t.getSourceAccount().getAccountNumber() : null);
        out.put("destinationAccount", t.getDestinationAccount() != null ? t.getDestinationAccount().getAccountNumber() : null);
        out.put("initiatedBy", t.getInitiatedBy());
        out.put("description", t.getFailureReason());
        out.put("createdAt", t.getCreatedAt());
        out.put("auditTrail", audits);
        out.put("riskAssessment", risk);
        return out;
    }

    @Transactional
    public Map<String, Object> escalateTransactionToFraud(String username, String transactionId, BranchRequests.FraudEscalateRequest req) {
        User actor = accessService.getUser(username);
        Transaction t = transactionRepository.findByTransactionId(transactionId)
                .orElseThrow(() -> new InvalidTransactionException("Transaction not found: " + transactionId));
        Branch branch = t.getSourceAccount() != null ? t.getSourceAccount().getBranch()
                : (t.getDestinationAccount() != null ? t.getDestinationAccount().getBranch() : null);
        accessService.assertBranchAccess(username, branch);

        Long accountId = t.getSourceAccount() != null ? t.getSourceAccount().getId()
                : (t.getDestinationAccount() != null ? t.getDestinationAccount().getId() : null);

        FraudAlert alert = fraudAlertRepository.findByTransactionId(transactionId)
                .orElseGet(() -> {
                    FraudAlert created = new FraudAlert(null, transactionId, accountId);
                    created.setStatus(FraudAlertStatus.ESCALATED);
                    created.setReviewerNotes(req.getNotes());
                    return fraudAlertRepository.save(created);
                });

        alert.setStatus(FraudAlertStatus.ESCALATED);
        alert.setReviewerNotes(req.getNotes());
        fraudAlertRepository.save(alert);

        FraudAlertEscalation esc = new FraudAlertEscalation();
        esc.setEscalationRef("ESC-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
        esc.setFraudAlert(alert);
        esc.setBranch(branch != null ? branch : accessService.resolveAuthorizedBranch(username, null));
        esc.setActionType("ESCALATE");
        esc.setEscalatedBy(username);
        esc.setEscalatedTo(req.getEscalatedTo() != null ? req.getEscalatedTo() : "FRAUD_INVESTIGATION_HQ");
        esc.setPriority(req.getPriority() != null ? req.getPriority() : "HIGH");
        esc.setNotes(req.getNotes());
        escalationRepository.save(esc);

        accessService.recordAudit(esc.getBranch(), actor, "SUSPICIOUS_TXN_ESCALATED", "TRANSACTION",
                transactionId, "SUCCESS", req.getNotes(), "EscalationRef=" + esc.getEscalationRef());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("escalationRef", esc.getEscalationRef());
        out.put("fraudAlertId", alert.getId());
        out.put("status", alert.getStatus().name());
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getCashOperationsOverview(String username, String branchCodeParam) {
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        List<TellerDrawer> drawers = drawerRepository.findByBranchIdOrderByBusinessDateDesc(branch.getId());
        List<CashReconciliation> reconciliations = reconciliationRepository.findByBranchIdOrderByCreatedAtDesc(branch.getId());

        List<Map<String, Object>> drawerRows = drawers.stream().map(d -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("drawerCode", d.getDrawerCode());
            m.put("tellerUsername", d.getTellerProfile() != null && d.getTellerProfile().getUser() != null ? d.getTellerProfile().getUser().getUsername() : "N/A");
            m.put("businessDate", d.getBusinessDate());
            m.put("openingBalance", d.getOpeningBalance());
            m.put("cashReceived", d.getCashReceived());
            m.put("cashPaidOut", d.getCashPaidOut());
            m.put("currentBalance", d.getCurrentBalance());
            m.put("status", d.getStatus());
            return m;
        }).collect(Collectors.toList());

        List<Map<String, Object>> reconRows = reconciliations.stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("reconciliationId", r.getReconciliationId());
            m.put("businessDate", r.getBusinessDate());
            m.put("drawerCode", r.getDrawer() != null ? r.getDrawer().getDrawerCode() : null);
            m.put("systemExpectedBalance", r.getSystemExpectedBalance());
            m.put("declaredPhysicalCash", r.getDeclaredPhysicalCash());
            m.put("varianceAmount", r.getVarianceAmount());
            m.put("varianceType", r.getVarianceType());
            m.put("status", r.getStatus());
            m.put("submittedBy", r.getSubmittedBy());
            m.put("verifiedBy", r.getVerifiedBy());
            m.put("remarks", r.getRemarks());
            m.put("verifiedAt", r.getVerifiedAt());
            return m;
        }).collect(Collectors.toList());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("vaultCashBalance", branch.getVaultCashBalance());
        out.put("dailyCashLimit", branch.getDailyCashLimit());
        out.put("drawers", drawerRows);
        out.put("reconciliations", reconRows);
        return out;
    }

    @Transactional
    public Map<String, Object> reviewCashReconciliation(String username, String reconciliationId, BranchRequests.ApprovalDecisionRequest req) {
        User actor = accessService.getUser(username);
        CashReconciliation rec = reconciliationRepository.findByReconciliationId(reconciliationId)
                .orElseThrow(() -> new InvalidTransactionException("Cash reconciliation not found: " + reconciliationId));
        accessService.assertBranchAccess(username, rec.getBranch());
        accessService.assertNotSelfApproval(username, rec.getSubmittedBy(), "cash reconciliation");

        String decision = req.getDecision().trim().toUpperCase();
        if (!Set.of("VERIFIED", "APPROVED", "REJECTED").contains(decision)) {
            throw new InvalidTransactionException("Invalid reconciliation review status: " + decision);
        }
        rec.setStatus("REJECTED".equals(decision) ? "REJECTED" : "VERIFIED");
        rec.setVerifiedBy(username);
        rec.setVerifiedAt(OffsetDateTime.now());
        rec.setRemarks(req.getReason());
        reconciliationRepository.save(rec);

        accessService.recordAudit(rec.getBranch(), actor, "CASH_RECONCILIATION_" + rec.getStatus(),
                "CASH_RECONCILIATION", reconciliationId, "SUCCESS", req.getReason(),
                "Variance=" + rec.getVarianceAmount() + " (" + rec.getVarianceType() + ")");

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("reconciliationId", rec.getReconciliationId());
        out.put("status", rec.getStatus());
        out.put("verifiedBy", rec.getVerifiedBy());
        return out;
    }

    @Transactional(readOnly = true)
    public Page<Map<String, Object>> searchBranchLoans(String username, String branchCodeParam, String statusStr, String category, String q, int page, int size) {
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        BranchManagerProfile profile = accessService.requireManagerProfile(username);
        LoanStatus status = (statusStr != null && !statusStr.isBlank() && !"ALL".equalsIgnoreCase(statusStr))
                ? LoanStatus.valueOf(statusStr.trim().toUpperCase()) : null;
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)), Sort.by(Sort.Direction.DESC, "createdAt"));

        return loanRepository.searchBranchLoans(branch.getId(), null, status, "ALL".equalsIgnoreCase(category) ? null : category, q, null, null, null, null, pageable)
                .map(l -> {
                    LoanCreditAssessment latestAssess = loanAssessmentRepository.findTopByLoanIdOrderByAssessedAtDesc(l.getId()).orElse(null);
                    long overdueCount = scheduleRepository.findByLoanIdOrderByInstallmentNumberAsc(l.getId()).stream()
                            .filter(s -> "OVERDUE".equalsIgnoreCase(s.getStatus())).count();
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("loanId", l.getLoanId());
                    m.put("customerNumber", l.getCustomer() != null ? l.getCustomer().getCustomerNumber() : null);
                    m.put("customerName", l.getCustomer() != null ? l.getCustomer().getFirstName() + " " + l.getCustomer().getLastName() : null);
                    m.put("loanCategory", l.getLoanCategory());
                    m.put("amount", l.getAmount());
                    m.put("interestRate", l.getInterestRate());
                    m.put("termMonths", l.getTermMonths());
                    m.put("emiAmount", l.getEmiAmount());
                    m.put("outstandingBalance", l.getOutstandingBalance());
                    m.put("creditScore", l.getCreditScore());
                    m.put("dtiRatio", l.getDtiRatio());
                    m.put("status", l.getStatus() != null ? l.getStatus().name() : null);
                    m.put("assignedOfficer", l.getAssignedOfficer());
                    m.put("exceedsDelegatedLimit", !accessService.withinDelegatedLoanLimit(profile, branch, l.getAmount()));
                    m.put("riskTier", latestAssess != null ? latestAssess.getRiskCategory() : null);
                    m.put("eligibilityResult", latestAssess != null ? latestAssess.getRecommendation() : null);
                    m.put("overdueInstallments", overdueCount);
                    m.put("createdAt", l.getCreatedAt());
                    return m;
                });
    }

    @Transactional
    public Map<String, Object> decideBranchLoan(String username, String loanId, BranchRequests.ApprovalDecisionRequest req) {
        User actor = accessService.getUser(username);
        BranchManagerProfile profile = accessService.requireManagerProfile(username);
        Loan loan = loanRepository.findByLoanId(loanId)
                .orElseThrow(() -> new InvalidTransactionException("Loan not found: " + loanId));
        Branch branch = loan.getBranch() != null ? loan.getBranch() : loan.getCustomer().getBranch();
        accessService.assertBranchAccess(username, branch);
        accessService.assertNotSelfApproval(username, loan.getAssignedOfficer(), "assigned loan application");

        String decision = req.getDecision().trim().toUpperCase();
        boolean isAdmin = accessService.hasRole(actor, RoleName.ADMIN);

        if ("APPROVED".equals(decision) && !isAdmin
                && !accessService.withinDelegatedLoanLimit(profile, branch, loan.getAmount())) {
            throw new AccessDeniedException(
                    "Loan amount " + loan.getAmount() + " exceeds delegated branch limit (" + profile.getDelegatedLoanLimit()
                            + "). Select ESCALATED to forward to HQ Credit Committee.");
        }

        LoanStatus prev = loan.getStatus();
        if ("APPROVED".equals(decision)) {
            loan.setStatus(LoanStatus.APPROVED);
            loan.setFinalApprovedBy(username);
        } else if ("REJECTED".equals(decision)) {
            loan.setStatus(LoanStatus.REJECTED);
            loan.setRejectionReason(req.getReason());
        } else if ("ESCALATED".equals(decision)) {
            loan.setRequiresAdminApproval(true);
            loan.setStatus(LoanStatus.APPROVAL_PENDING);
        } else {
            throw new InvalidTransactionException("Loan decision must be APPROVED, REJECTED, or ESCALATED");
        }
        loan.setReviewedBy(username);
        loanRepository.save(loan);

        LoanStatusHistory h = new LoanStatusHistory();
        h.setLoan(loan);
        h.setPreviousStatus(prev);
        h.setNewStatus(loan.getStatus());
        h.setChangedBy(username);
        h.setRemarks("Branch Manager [" + decision + "]: " + req.getReason());
        loanHistoryRepository.save(h);

        accessService.recordAudit(branch, actor, "BRANCH_LOAN_" + decision, "LOAN", loanId,
                "SUCCESS", req.getReason(), "Previous status=" + prev);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("loanId", loan.getLoanId());
        out.put("status", loan.getStatus().name());
        out.put("requiresAdminApproval", loan.isRequiresAdminApproval());
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getRiskAndFraudOverview(String username, String branchCodeParam) {
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        List<Account> branchAccounts = accountRepository.findByBranchId(branch.getId());
        Map<Long, Account> accById = branchAccounts.stream().collect(Collectors.toMap(Account::getId, a -> a));

        List<Map<String, Object>> alerts = fraudAlertRepository.findAll().stream()
                .filter(a -> a.getAccountId() != null && accById.containsKey(a.getAccountId()))
                .sorted(Comparator.comparing(FraudAlert::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(a -> {
                    Account acc = accById.get(a.getAccountId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", a.getId());
                    m.put("transactionId", a.getTransactionId());
                    m.put("accountNumber", acc.getAccountNumber());
                    m.put("customerName", acc.getCustomer() != null ? acc.getCustomer().getFirstName() + " " + acc.getCustomer().getLastName() : null);
                    m.put("status", a.getStatus().name());
                    m.put("riskScore", a.getRiskAssessment() != null ? a.getRiskAssessment().getRiskScore() : 0);
                    m.put("riskLevel", a.getRiskAssessment() != null && a.getRiskAssessment().getRiskLevel() != null ? a.getRiskAssessment().getRiskLevel().name() : "LOW");
                    m.put("triggeredRule", a.getRiskAssessment() != null ? a.getRiskAssessment().getTriggeredRule() : null);
                    m.put("details", a.getRiskAssessment() != null ? a.getRiskAssessment().getDetails() : null);
                    m.put("reviewerNotes", a.getReviewerNotes());
                    m.put("createdAt", a.getCreatedAt());
                    return m;
                }).collect(Collectors.toList());

        List<Map<String, Object>> frozenAccounts = branchAccounts.stream()
                .filter(a -> a.getStatus() == AccountStatus.FROZEN)
                .map(a -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("accountNumber", a.getAccountNumber());
                    m.put("customerNumber", a.getCustomer() != null ? a.getCustomer().getCustomerNumber() : null);
                    m.put("customerName", a.getCustomer() != null ? a.getCustomer().getFirstName() + " " + a.getCustomer().getLastName() : null);
                    m.put("balance", a.getBalance());
                    m.put("status", a.getStatus().name());
                    return m;
                }).collect(Collectors.toList());

        List<Map<String, Object>> escalations = escalationRepository.findByBranchIdOrderByCreatedAtDesc(branch.getId()).stream()
                .map(e -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("escalationRef", e.getEscalationRef());
                    m.put("fraudAlertId", e.getFraudAlert().getId());
                    m.put("actionType", e.getActionType());
                    m.put("escalatedBy", e.getEscalatedBy());
                    m.put("escalatedTo", e.getEscalatedTo());
                    m.put("priority", e.getPriority());
                    m.put("notes", e.getNotes());
                    m.put("status", e.getStatus());
                    m.put("createdAt", e.getCreatedAt());
                    return m;
                }).collect(Collectors.toList());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("alerts", alerts);
        out.put("frozenAccounts", frozenAccounts);
        out.put("escalations", escalations);
        return out;
    }

    @Transactional
    public Map<String, Object> acknowledgeOrEscalateFraudAlert(String username, Long alertId, BranchRequests.FraudEscalateRequest req) {
        User actor = accessService.getUser(username);
        FraudAlert alert = fraudAlertRepository.findById(alertId)
                .orElseThrow(() -> new InvalidTransactionException("Fraud alert not found: " + alertId));

        Branch targetBranch = null;
        if (alert.getAccountId() != null) {
            targetBranch = accountRepository.findById(alert.getAccountId()).map(Account::getBranch).orElse(null);
        }
        accessService.assertBranchAccess(username, targetBranch);

        String action = req.getActionType() != null ? req.getActionType().trim().toUpperCase() : "ESCALATE";
        if (!Set.of("ACKNOWLEDGE", "ESCALATE").contains(action)) {
            throw new AccessDeniedException("Branch Managers may only ACKNOWLEDGE or ESCALATE alerts; evidence and detection rules remain immutable");
        }

        // Branch Manager never modifies RiskAssessment or marks RESOLVED/DISMISSED directly if escalating
        alert.setStatus("ACKNOWLEDGE".equals(action) ? FraudAlertStatus.UNDER_REVIEW : FraudAlertStatus.ESCALATED);
        alert.setReviewerNotes(req.getNotes());
        fraudAlertRepository.save(alert);

        Branch branch = targetBranch != null ? targetBranch : accessService.resolveAuthorizedBranch(username, null);
        FraudAlertEscalation esc = new FraudAlertEscalation();
        esc.setEscalationRef("ESC-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
        esc.setFraudAlert(alert);
        esc.setBranch(branch);
        esc.setActionType(action);
        esc.setEscalatedBy(username);
        esc.setEscalatedTo(req.getEscalatedTo() != null ? req.getEscalatedTo() : "FRAUD_INVESTIGATION_HQ");
        esc.setPriority(req.getPriority() != null ? req.getPriority() : "HIGH");
        esc.setNotes(req.getNotes());
        escalationRepository.save(esc);

        accessService.recordAudit(branch, actor, "FRAUD_ALERT_" + action, "FRAUD_ALERT",
                String.valueOf(alertId), "SUCCESS", req.getNotes(), "EscalationRef=" + esc.getEscalationRef());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("escalationRef", esc.getEscalationRef());
        out.put("alertId", alert.getId());
        out.put("status", alert.getStatus().name());
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getCustomerServiceOverview(String username, String branchCodeParam) {
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        List<Map<String, Object>> complaints = complaintRepository.findByBranchIdOrderByCreatedAtDesc(branch.getId(), PageRequest.of(0, 100))
                .getContent().stream().map(c -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("complaintId", c.getComplaintId());
                    m.put("customerNumber", c.getCustomer() != null ? c.getCustomer().getCustomerNumber() : null);
                    m.put("customerName", c.getCustomer() != null ? c.getCustomer().getFirstName() + " " + c.getCustomer().getLastName() : null);
                    m.put("category", c.getCategory());
                    m.put("subject", c.getSubject());
                    m.put("description", c.getDescription());
                    m.put("priority", c.getPriority());
                    m.put("status", c.getStatus());
                    m.put("escalated", c.isEscalated());
                    m.put("assignedTo", c.getAssignedTo());
                    m.put("internalRemarks", c.getInternalRemarks());
                    m.put("createdAt", c.getCreatedAt());
                    return m;
                }).collect(Collectors.toList());

        List<Map<String, Object>> requests = serviceRequestRepository.findByBranchIdOrderByCreatedAtDesc(branch.getId(), PageRequest.of(0, 100))
                .getContent().stream().map(s -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("requestId", s.getRequestId());
                    m.put("customerNumber", s.getCustomer() != null ? s.getCustomer().getCustomerNumber() : null);
                    m.put("requestType", s.getRequestType());
                    m.put("description", s.getDescription());
                    m.put("status", s.getStatus());
                    m.put("approvalStatus", s.getApprovalStatus());
                    m.put("submittedBy", s.getSubmittedBy());
                    m.put("createdAt", s.getCreatedAt());
                    return m;
                }).collect(Collectors.toList());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("complaints", complaints);
        out.put("serviceRequests", requests);
        return out;
    }

    @Transactional
    public Map<String, Object> resolveOrEscalateComplaint(String username, String complaintId, BranchRequests.ReasonNoteRequest req) {
        User actor = accessService.getUser(username);
        CustomerComplaint c = complaintRepository.findByComplaintId(complaintId)
                .orElseThrow(() -> new InvalidTransactionException("Complaint not found: " + complaintId));
        accessService.assertBranchAccess(username, c.getBranch());

        String status = req.getStatus() != null ? req.getStatus().trim().toUpperCase() : "RESOLVED";
        c.setStatus(status);
        if ("ESCALATED".equals(status)) {
            c.setEscalated(true);
        }
        if (req.getAssignedTo() != null && !req.getAssignedTo().isBlank()) {
            c.setAssignedTo(req.getAssignedTo().trim());
        }
        c.setInternalRemarks(req.getReason());
        complaintRepository.save(c);

        accessService.recordAudit(c.getBranch(), actor, "COMPLAINT_" + status, "COMPLAINT",
                complaintId, "SUCCESS", req.getReason(), "Updated complaint resolution");

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("complaintId", c.getComplaintId());
        out.put("status", c.getStatus());
        out.put("escalated", c.isEscalated());
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getComplianceOverview(String username, String branchCodeParam) {
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        Long branchId = branch.getId();
        List<Customer> customers = customerRepository.searchCustomers(branchId, null, null, PageRequest.of(0, 500)).getContent();
        long verifiedKyc = customers.stream().filter(c -> "VERIFIED".equalsIgnoreCase(c.getKycStatus())).count();
        long pendingKyc = customers.stream().filter(c -> "PENDING".equalsIgnoreCase(c.getKycStatus())).count();
        long rejectedKyc = customers.stream().filter(c -> "REJECTED".equalsIgnoreCase(c.getKycStatus())).count();

        List<CashReconciliation> varianceRecons = reconciliationRepository.findByBranchIdOrderByCreatedAtDesc(branchId).stream()
                .filter(r -> r.getVarianceAmount() != null && r.getVarianceAmount().compareTo(BigDecimal.ZERO) != 0)
                .collect(Collectors.toList());

        List<SecurityEvent> loginHistory = securityEventRepository.findByUserIdOrderByCreatedAtDesc(
                accessService.getUser(username).getId(), PageRequest.of(0, 15)).getContent();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("branchCode", branch.getBranchCode());
        out.put("totalCustomers", customers.size());
        out.put("kycVerified", verifiedKyc);
        out.put("kycPending", pendingKyc);
        out.put("kycRejected", rejectedKyc);
        out.put("cashVarianceCount", varianceRecons.size());
        out.put("recentLoginHistory", loginHistory);
        return out;
    }
}
