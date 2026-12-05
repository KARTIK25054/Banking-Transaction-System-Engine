package com.bank.transaction.service;

import com.bank.transaction.dto.AccountStatusUpdateRequest;
import com.bank.transaction.dto.NotificationEvent;
import com.bank.transaction.dto.branch.BranchApprovalDto;
import com.bank.transaction.dto.branch.BranchRequests;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ApprovalService {

    private static final Logger log = LoggerFactory.getLogger(ApprovalService.class);
    private static final Set<String> ALLOWED_STATUSES = Set.of(
            "PENDING", "UNDER_REVIEW", "APPROVED", "REJECTED", "ESCALATED", "CANCELLED"
    );

    private final BranchAccessService accessService;
    private final BranchApprovalRequestRepository branchApprovalRepository;
    private final TellerApprovalRequestRepository tellerApprovalRepository;
    private final TransactionReversalRequestRepository reversalRepository;
    private final ServiceRequestRepository serviceRequestRepository;
    private final LoanApprovalRequestRepository loanApprovalRepository;
    private final LoanRepository loanRepository;
    private final LoanStatusHistoryRepository loanHistoryRepository;
    private final AccountService accountService;
    private final TellerOperationsService tellerOperationsService;
    private final OutboxService outboxService;
    private final UserRepository userRepository;

    public ApprovalService(BranchAccessService accessService,
                           BranchApprovalRequestRepository branchApprovalRepository,
                           TellerApprovalRequestRepository tellerApprovalRepository,
                           TransactionReversalRequestRepository reversalRepository,
                           ServiceRequestRepository serviceRequestRepository,
                           LoanApprovalRequestRepository loanApprovalRepository,
                           LoanRepository loanRepository,
                           LoanStatusHistoryRepository loanHistoryRepository,
                           AccountService accountService,
                           TellerOperationsService tellerOperationsService,
                           OutboxService outboxService,
                           UserRepository userRepository) {
        this.accessService = accessService;
        this.branchApprovalRepository = branchApprovalRepository;
        this.tellerApprovalRepository = tellerApprovalRepository;
        this.reversalRepository = reversalRepository;
        this.serviceRequestRepository = serviceRequestRepository;
        this.loanApprovalRepository = loanApprovalRepository;
        this.loanRepository = loanRepository;
        this.loanHistoryRepository = loanHistoryRepository;
        this.accountService = accountService;
        this.tellerOperationsService = tellerOperationsService;
        this.outboxService = outboxService;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<BranchApprovalDto> listUnifiedApprovals(String username, String branchCodeParam, String statusFilter, String typeFilter) {
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        BranchManagerProfile profile = accessService.requireManagerProfile(username);
        Long branchId = branch.getId();
        List<BranchApprovalDto> result = new ArrayList<>();

        for (BranchApprovalRequest r : branchApprovalRepository.findByBranchIdOrderByCreatedAtDesc(branchId)) {
            BranchApprovalDto dto = new BranchApprovalDto();
            dto.setApprovalRef(r.getApprovalRef());
            dto.setSourceQueue("BRANCH");
            dto.setRequestType(r.getRequestType());
            dto.setInitiatedBy(r.getInitiatedBy());
            dto.setCustomerNumber(r.getCustomerNumber());
            dto.setAccountNumber(r.getAccountNumber());
            dto.setBranchCode(branch.getBranchCode());
            dto.setAmount(r.getAmount());
            dto.setRiskLevel(r.getRiskLevel());
            dto.setStatus(r.getStatus());
            dto.setSubmittedNotes(r.getSubmittedNotes());
            dto.setSupportingDocRef(r.getSupportingDocRef());
            dto.setReviewedBy(r.getReviewedBy());
            dto.setDecisionReason(r.getDecisionReason());
            dto.setEscalatedTo(r.getEscalatedTo());
            dto.setCreatedAt(r.getCreatedAt());
            dto.setReviewedAt(r.getReviewedAt());
            dto.setSelfSubmitted(username.equalsIgnoreCase(r.getInitiatedBy()));
            dto.setExceedsDelegatedLimit(!accessService.withinDelegatedTxnLimit(profile, branch, r.getAmount()));
            result.add(dto);
        }

        for (TellerApprovalRequest r : tellerApprovalRepository.findByBranchIdOrderByCreatedAtDesc(branchId, PageRequest.of(0, 100))) {
            BranchApprovalDto dto = new BranchApprovalDto();
            dto.setApprovalRef(r.getApprovalId());
            dto.setSourceQueue("TELLER");
            dto.setRequestType(r.getActionType());
            dto.setInitiatedBy(r.getRequestedBy());
            dto.setBranchCode(branch.getBranchCode());
            dto.setAmount(r.getAmount());
            dto.setRiskLevel("MEDIUM");
            dto.setStatus(normalizeStatus(r.getStatus()));
            dto.setSubmittedNotes(r.getEntityType() + " • " + r.getEntityRef());
            dto.setReviewedBy(r.getReviewedBy());
            dto.setDecisionReason(r.getReviewNotes());
            dto.setCreatedAt(r.getCreatedAt());
            dto.setReviewedAt(r.getReviewedAt());
            dto.setSelfSubmitted(username.equalsIgnoreCase(r.getRequestedBy()));
            dto.setExceedsDelegatedLimit(!accessService.withinDelegatedTxnLimit(profile, branch, r.getAmount()));
            result.add(dto);
        }

        for (TransactionReversalRequest r : reversalRepository.findByBranchIdOrderByCreatedAtDesc(branchId, PageRequest.of(0, 100))) {
            BranchApprovalDto dto = new BranchApprovalDto();
            dto.setApprovalRef(r.getReversalId());
            dto.setSourceQueue("REVERSAL");
            dto.setRequestType("TXN_REVERSAL");
            dto.setInitiatedBy(r.getRequestedBy());
            dto.setAccountNumber(r.getAccount() != null ? r.getAccount().getAccountNumber() : null);
            dto.setBranchCode(branch.getBranchCode());
            dto.setAmount(r.getAmount());
            dto.setRiskLevel("HIGH");
            dto.setStatus(normalizeStatus(r.getStatus()));
            dto.setSubmittedNotes(r.getReason());
            dto.setReviewedBy(r.getReviewedBy());
            dto.setDecisionReason(r.getReviewNotes());
            dto.setCreatedAt(r.getCreatedAt());
            dto.setReviewedAt(r.getReviewedAt());
            dto.setSelfSubmitted(username.equalsIgnoreCase(r.getRequestedBy()));
            dto.setExceedsDelegatedLimit(!accessService.withinDelegatedTxnLimit(profile, branch, r.getAmount()));
            result.add(dto);
        }

        for (ServiceRequest sr : serviceRequestRepository.findByBranchIdOrderByCreatedAtDesc(branchId, PageRequest.of(0, 100))) {
            if ("PENDING_APPROVAL".equalsIgnoreCase(sr.getApprovalStatus()) || "APPROVED".equalsIgnoreCase(sr.getApprovalStatus()) || "REJECTED".equalsIgnoreCase(sr.getApprovalStatus())) {
                BranchApprovalDto dto = new BranchApprovalDto();
                dto.setApprovalRef(sr.getRequestId());
                dto.setSourceQueue("SERVICE_REQUEST");
                dto.setRequestType(sr.getRequestType());
                dto.setInitiatedBy(sr.getSubmittedBy());
                dto.setCustomerNumber(sr.getCustomer() != null ? sr.getCustomer().getCustomerNumber() : null);
                dto.setAccountNumber(sr.getAccount() != null ? sr.getAccount().getAccountNumber() : null);
                dto.setBranchCode(branch.getBranchCode());
                dto.setRiskLevel("LOW");
                dto.setStatus(normalizeStatus(sr.getApprovalStatus()));
                dto.setSubmittedNotes(sr.getDescription());
                dto.setReviewedBy(sr.getApprovedBy());
                dto.setDecisionReason(sr.getResolutionRemarks());
                dto.setCreatedAt(sr.getCreatedAt());
                dto.setReviewedAt(sr.getUpdatedAt());
                dto.setSelfSubmitted(username.equalsIgnoreCase(sr.getSubmittedBy()));
                result.add(dto);
            }
        }

        for (LoanApprovalRequest lr : loanApprovalRepository.searchApprovals(branchId, "ALL", PageRequest.of(0, 100))) {
            BranchApprovalDto dto = new BranchApprovalDto();
            dto.setApprovalRef(lr.getApprovalId());
            dto.setSourceQueue("LOAN");
            dto.setRequestType("LOAN_" + lr.getRecommendedAction());
            dto.setInitiatedBy(lr.getSubmittedBy());
            dto.setCustomerNumber(lr.getLoan() != null && lr.getLoan().getCustomer() != null ? lr.getLoan().getCustomer().getCustomerNumber() : null);
            dto.setAccountNumber(lr.getLoan() != null ? lr.getLoan().getLoanId() : null);
            dto.setBranchCode(branch.getBranchCode());
            dto.setAmount(lr.getRecommendedAmount());
            dto.setRiskLevel("MEDIUM");
            dto.setStatus(normalizeStatus(lr.getStatus()));
            dto.setSubmittedNotes(lr.getOfficerRemarks());
            dto.setReviewedBy(lr.getDecisionBy());
            dto.setDecisionReason(lr.getDecisionRemarks());
            dto.setCreatedAt(lr.getCreatedAt());
            dto.setReviewedAt(lr.getDecidedAt());
            dto.setSelfSubmitted(username.equalsIgnoreCase(lr.getSubmittedBy()));
            dto.setExceedsDelegatedLimit(!accessService.withinDelegatedLoanLimit(profile, branch, lr.getRecommendedAmount()));
            result.add(dto);
        }

        return result.stream()
                .filter(d -> statusFilter == null || statusFilter.isBlank() || "ALL".equalsIgnoreCase(statusFilter)
                        || statusFilter.equalsIgnoreCase(d.getStatus()))
                .filter(d -> typeFilter == null || typeFilter.isBlank() || "ALL".equalsIgnoreCase(typeFilter)
                        || (d.getRequestType() != null && d.getRequestType().toUpperCase().contains(typeFilter.trim().toUpperCase()))
                        || typeFilter.equalsIgnoreCase(d.getSourceQueue()))
                .sorted(Comparator.comparing(BranchApprovalDto::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    @Transactional
    public BranchApprovalDto createBranchApprovalRequest(String username, BranchRequests.CreateApprovalRequest req) {
        User actor = accessService.getUser(username);
        Branch branch = accessService.resolveAuthorizedBranch(username, null);

        BranchApprovalRequest entity = new BranchApprovalRequest();
        entity.setApprovalRef("BR-APR-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
        entity.setBranch(branch);
        entity.setRequestType(req.getRequestType().trim().toUpperCase());
        entity.setTargetEntityType(req.getTargetEntityType().trim().toUpperCase());
        entity.setTargetEntityRef(req.getTargetEntityRef().trim());
        entity.setCustomerNumber(req.getCustomerNumber());
        entity.setAccountNumber(req.getAccountNumber());
        entity.setAmount(req.getAmount());
        entity.setRiskLevel(req.getRiskLevel() != null ? req.getRiskLevel().toUpperCase() : "MEDIUM");
        entity.setStatus("PENDING");
        entity.setInitiatedBy(username);
        entity.setSubmittedNotes(req.getNotes().trim());
        entity.setSupportingDocRef(req.getSupportingDocRef());
        BranchApprovalRequest saved = branchApprovalRepository.save(entity);
        log.info("Branch approval request created: ref={}, type={}, branch={}, actor={}, account={}",
                saved.getApprovalRef(), saved.getRequestType(), branch.getBranchCode(),
                username, TransactionLoggingService.maskAccountIdentifier(saved.getAccountNumber()));

        accessService.recordAudit(branch, actor, "APPROVAL_REQUEST_CREATED", entity.getTargetEntityType(),
                saved.getApprovalRef(), "SUCCESS", req.getNotes(),
                "Submitted " + entity.getRequestType() + " for " + entity.getTargetEntityRef());

        BranchApprovalDto dto = new BranchApprovalDto();
        dto.setApprovalRef(saved.getApprovalRef());
        dto.setSourceQueue("BRANCH");
        dto.setRequestType(saved.getRequestType());
        dto.setInitiatedBy(saved.getInitiatedBy());
        dto.setCustomerNumber(saved.getCustomerNumber());
        dto.setAccountNumber(saved.getAccountNumber());
        dto.setBranchCode(branch.getBranchCode());
        dto.setAmount(saved.getAmount());
        dto.setRiskLevel(saved.getRiskLevel());
        dto.setStatus(saved.getStatus());
        dto.setSubmittedNotes(saved.getSubmittedNotes());
        dto.setCreatedAt(saved.getCreatedAt());
        dto.setSelfSubmitted(true);
        return dto;
    }

    @Transactional
    public BranchApprovalDto decideApproval(String username, String sourceQueue, String approvalRef,
                                            BranchRequests.ApprovalDecisionRequest decisionReq) {
        User actor = accessService.getUser(username);
        BranchManagerProfile profile = accessService.requireManagerProfile(username);
        String targetStatus = decisionReq.getDecision().trim().toUpperCase();
        if (!ALLOWED_STATUSES.contains(targetStatus)) {
            throw new InvalidTransactionException("Invalid approval status: " + targetStatus);
        }

        String queue = sourceQueue != null ? sourceQueue.trim().toUpperCase() : "BRANCH";
        if ("BRANCH".equals(queue)) {
            return decideBranchTableRequest(actor, profile, approvalRef, targetStatus, decisionReq);
        }
        if ("SERVICE_REQUEST".equals(queue)) {
            boolean approved = "APPROVED".equals(targetStatus);
            if (!approved && !"REJECTED".equals(targetStatus)) {
                throw new InvalidTransactionException("Service requests support APPROVED or REJECTED decisions");
            }
            com.bank.transaction.dto.teller.ApprovalDecisionRequest req = new com.bank.transaction.dto.teller.ApprovalDecisionRequest();
            req.setApproved(approved);
            req.setRemarks(decisionReq.getReason());
            tellerOperationsService.decideServiceRequest(username, approvalRef, req);
            return findInUnifiedOrThrow(username, approvalRef);
        }
        if ("LOAN".equals(queue)) {
            return decideLoanRecommendation(actor, profile, approvalRef, targetStatus, decisionReq);
        }
        if ("REVERSAL".equals(queue)) {
            TransactionReversalRequest rev = reversalRepository.findByReversalId(approvalRef)
                    .orElseThrow(() -> new InvalidTransactionException("Reversal request not found: " + approvalRef));
            assertDecidable(rev.getStatus(), approvalRef);
            accessService.assertBranchAccess(username, rev.getBranch());
            accessService.assertNotSelfApproval(username, rev.getRequestedBy(), "reversal request");
            if ("APPROVED".equals(targetStatus) && !accessService.withinDelegatedTxnLimit(profile, rev.getBranch(), rev.getAmount())) {
                throw new AccessDeniedException("Reversal amount exceeds branch manager delegated transaction limit; escalate to HQ Admin.");
            }
            rev.setStatus(targetStatus);
            rev.setReviewedBy(username);
            rev.setReviewNotes(decisionReq.getReason());
            rev.setReviewedAt(OffsetDateTime.now());
            reversalRepository.save(rev);
            accessService.recordAudit(rev.getBranch(), actor, "REVERSAL_" + targetStatus, "REVERSAL", approvalRef,
                    "SUCCESS", decisionReq.getReason(), "Decision recorded on reversal queue");
            return findInUnifiedOrThrow(username, approvalRef);
        }
        if ("TELLER".equals(queue)) {
            TellerApprovalRequest tar = tellerApprovalRepository.findByApprovalId(approvalRef)
                    .orElseThrow(() -> new InvalidTransactionException("Teller approval not found: " + approvalRef));
            assertDecidable(tar.getStatus(), approvalRef);
            accessService.assertBranchAccess(username, tar.getBranch());
            accessService.assertNotSelfApproval(username, tar.getRequestedBy(), "teller approval request");
            tar.setStatus(targetStatus);
            tar.setReviewedBy(username);
            tar.setReviewNotes(decisionReq.getReason());
            tar.setReviewedAt(OffsetDateTime.now());
            tellerApprovalRepository.save(tar);
            accessService.recordAudit(tar.getBranch(), actor, "TELLER_APPROVAL_" + targetStatus, "TELLER_APPROVAL", approvalRef,
                    "SUCCESS", decisionReq.getReason(), tar.getActionType());
            return findInUnifiedOrThrow(username, approvalRef);
        }
        throw new InvalidTransactionException("Unsupported approval queue: " + queue);
    }

    private void assertDecidable(String currentStatus, String approvalRef) {
        if ("APPROVED".equalsIgnoreCase(currentStatus)
                || "REJECTED".equalsIgnoreCase(currentStatus)
                || "CANCELLED".equalsIgnoreCase(currentStatus)) {
            throw new InvalidTransactionException(
                    "Duplicate decision rejected: approval " + approvalRef + " is already in terminal status " + currentStatus);
        }
    }

    private BranchApprovalDto decideBranchTableRequest(User actor, BranchManagerProfile profile, String approvalRef,
                                                       String targetStatus, BranchRequests.ApprovalDecisionRequest decisionReq) {
        BranchApprovalRequest req = branchApprovalRepository.findByApprovalRef(approvalRef)
                .orElseThrow(() -> new InvalidTransactionException("Branch approval request not found: " + approvalRef));
        assertDecidable(req.getStatus(), approvalRef);
        accessService.assertBranchAccess(actor.getUsername(), req.getBranch());

        if (!"CANCELLED".equals(targetStatus) && !"UNDER_REVIEW".equals(targetStatus)) {
            accessService.assertNotSelfApproval(actor.getUsername(), req.getInitiatedBy(), "branch approval request");
        }

        boolean isAdmin = accessService.hasRole(actor, RoleName.ADMIN);
        if ("APPROVED".equals(targetStatus) && !isAdmin
                && !accessService.withinDelegatedTxnLimit(profile, req.getBranch(), req.getAmount())) {
            throw new AccessDeniedException(
                    "Delegated authority limit exceeded (" + req.getAmount() + " > " + profile.getDelegatedTxnLimit()
                            + "). Escalate this request to HQ Compliance/Admin.");
        }

        if ("APPROVED".equals(targetStatus) && req.getAccountNumber() != null && !req.getAccountNumber().isBlank()) {
            if ("ACCOUNT_FREEZE".equalsIgnoreCase(req.getRequestType())) {
                accountService.freezeAccount(req.getAccountNumber(), decisionReq.getReason(), actor.getUsername());
            } else if ("ACCOUNT_UNFREEZE".equalsIgnoreCase(req.getRequestType())) {
                accountService.unfreezeAccount(req.getAccountNumber(), decisionReq.getReason(), actor.getUsername());
            } else if ("ACCOUNT_CLOSURE".equalsIgnoreCase(req.getRequestType())) {
                AccountStatusUpdateRequest upd = new AccountStatusUpdateRequest();
                upd.setStatus(AccountStatus.CLOSED);
                upd.setReason(decisionReq.getReason());
                accountService.updateAccountStatus(req.getAccountNumber(), upd);
            } else if ("ACCOUNT_ACTIVATION".equalsIgnoreCase(req.getRequestType())) {
                AccountStatusUpdateRequest upd = new AccountStatusUpdateRequest();
                upd.setStatus(AccountStatus.ACTIVE);
                upd.setReason(decisionReq.getReason());
                accountService.updateAccountStatus(req.getAccountNumber(), upd);
            }
        }

        req.setStatus(targetStatus);
        req.setReviewedBy(actor.getUsername());
        req.setDecisionReason(decisionReq.getReason());
        if ("ESCALATED".equals(targetStatus)) {
            req.setEscalatedTo(decisionReq.getEscalateTo() != null ? decisionReq.getEscalateTo() : "HQ_ADMIN");
        }
        req.setReviewedAt(OffsetDateTime.now());
        BranchApprovalRequest saved = branchApprovalRepository.save(req);

        accessService.recordAudit(req.getBranch(), actor, "BRANCH_APPROVAL_" + targetStatus,
                req.getTargetEntityType(), approvalRef, "SUCCESS", decisionReq.getReason(),
                "Request type=" + req.getRequestType() + ", initiator=" + req.getInitiatedBy());

        notifyUser(req.getInitiatedBy(), "BRANCH_APPROVAL_" + targetStatus,
                "Approval " + targetStatus + ": " + approvalRef,
                "Your request (" + req.getRequestType() + ") was marked " + targetStatus + " by " + actor.getUsername() + ": " + decisionReq.getReason(),
                "REJECTED".equals(targetStatus) ? "WARNING" : "INFO");

        return findInUnifiedOrThrow(actor.getUsername(), saved.getApprovalRef());
    }

    private BranchApprovalDto decideLoanRecommendation(User actor, BranchManagerProfile profile, String approvalRef,
                                                       String targetStatus, BranchRequests.ApprovalDecisionRequest decisionReq) {
        LoanApprovalRequest lr = loanApprovalRepository.findByApprovalId(approvalRef)
                .orElseThrow(() -> new InvalidTransactionException("Loan approval request not found: " + approvalRef));
        assertDecidable(lr.getStatus(), approvalRef);
        Branch branch = lr.getBranch() != null ? lr.getBranch() : lr.getLoan().getBranch();
        accessService.assertBranchAccess(actor.getUsername(), branch);
        accessService.assertNotSelfApproval(actor.getUsername(), lr.getSubmittedBy(), "loan recommendation");

        boolean isAdmin = accessService.hasRole(actor, RoleName.ADMIN);
        if ("APPROVED".equals(targetStatus) && !isAdmin
                && !accessService.withinDelegatedLoanLimit(profile, branch, lr.getRecommendedAmount())) {
            throw new AccessDeniedException(
                    "Loan amount " + lr.getRecommendedAmount() + " exceeds delegated branch limit ("
                            + profile.getDelegatedLoanLimit() + "). Escalate to HQ Credit Committee.");
        }

        Loan loan = lr.getLoan();
        LoanStatus prevStatus = loan.getStatus();
        lr.setStatus(targetStatus);
        lr.setDecisionBy(actor.getUsername());
        lr.setDecisionRemarks(decisionReq.getReason());
        lr.setDecidedAt(OffsetDateTime.now());
        loanApprovalRepository.save(lr);

        if ("APPROVED".equals(targetStatus)) {
            loan.setStatus(LoanStatus.APPROVED);
            loan.setFinalApprovedBy(actor.getUsername());
            loanRepository.save(loan);
        } else if ("REJECTED".equals(targetStatus)) {
            loan.setStatus(LoanStatus.REJECTED);
            loan.setRejectionReason(decisionReq.getReason());
            loanRepository.save(loan);
        } else if ("ESCALATED".equals(targetStatus)) {
            loan.setRequiresAdminApproval(true);
            loan.setStatus(LoanStatus.APPROVAL_PENDING);
            loanRepository.save(loan);
        }

        LoanStatusHistory history = new LoanStatusHistory();
        history.setLoan(loan);
        history.setPreviousStatus(prevStatus);
        history.setNewStatus(loan.getStatus());
        history.setChangedBy(actor.getUsername());
        history.setRemarks("Branch Manager [" + targetStatus + "]: " + decisionReq.getReason());
        loanHistoryRepository.save(history);

        accessService.recordAudit(branch, actor, "LOAN_APPROVAL_" + targetStatus, "LOAN",
                loan.getLoanId(), "SUCCESS", decisionReq.getReason(), "ApprovalRef=" + approvalRef);

        notifyUser(lr.getSubmittedBy(), "LOAN_DECISION_" + targetStatus,
                "Loan " + loan.getLoanId() + " " + targetStatus,
                "Branch Manager decision by " + actor.getUsername() + ": " + decisionReq.getReason(),
                "APPROVED".equals(targetStatus) ? "SUCCESS" : "WARNING");

        return findInUnifiedOrThrow(actor.getUsername(), approvalRef);
    }

    private BranchApprovalDto findInUnifiedOrThrow(String username, String approvalRef) {
        return listUnifiedApprovals(username, null, "ALL", "ALL").stream()
                .filter(d -> approvalRef.equals(d.getApprovalRef()))
                .findFirst()
                .orElseThrow(() -> new InvalidTransactionException("Approval record not found after update: " + approvalRef));
    }

    private void notifyUser(String username, String eventType, String title, String message, String severity) {
        if (username == null) return;
        userRepository.findByUsername(username).ifPresent(target -> outboxService.publishNotificationEvent(
                new NotificationEvent(eventType, null, null, target.getId(), target.getUsername(), null, title, message, severity)
        ));
    }

    private String normalizeStatus(String raw) {
        if (raw == null) return "PENDING";
        String up = raw.trim().toUpperCase();
        if ("PENDING_APPROVAL".equals(up) || "NOT_REQUIRED".equals(up)) return "PENDING";
        return ALLOWED_STATUSES.contains(up) ? up : up;
    }
}
