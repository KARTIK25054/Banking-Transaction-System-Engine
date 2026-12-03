package com.bank.transaction.service;

import com.bank.transaction.exception.CustomerNotFoundException;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.BranchAuditLogRepository;
import com.bank.transaction.repository.BranchManagerProfileRepository;
import com.bank.transaction.repository.BranchRepository;
import com.bank.transaction.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class BranchAccessService {

    private final BranchManagerProfileRepository managerProfileRepository;
    private final UserRepository userRepository;
    private final BranchRepository branchRepository;
    private final BranchAuditLogRepository branchAuditLogRepository;

    public BranchAccessService(BranchManagerProfileRepository managerProfileRepository,
                               UserRepository userRepository,
                               BranchRepository branchRepository,
                               BranchAuditLogRepository branchAuditLogRepository) {
        this.managerProfileRepository = managerProfileRepository;
        this.userRepository = userRepository;
        this.branchRepository = branchRepository;
        this.branchAuditLogRepository = branchAuditLogRepository;
    }

    @Transactional(readOnly = true)
    public User getUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new CustomerNotFoundException("Authenticated user not found: " + username));
    }

    public boolean hasRole(User user, RoleName roleName) {
        return user.getRoles().stream().anyMatch(r -> r.getName() == roleName);
    }

    public boolean hasAnyRole(User user, RoleName... roles) {
        for (RoleName role : roles) {
            if (hasRole(user, role)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Only HQ ADMIN and Compliance AUDITOR hold cross-branch read visibility.
     * Branch Managers / Bank Managers are strictly scoped to their assigned branch.
     */
    public boolean isCrossBranchAuthorized(User user) {
        return hasAnyRole(user, RoleName.ADMIN, RoleName.AUDITOR);
    }

    @Transactional(readOnly = true)
    public BranchManagerProfile requireManagerProfile(String username) {
        return managerProfileRepository.findByUsernameWithDetails(username)
                .orElseGet(() -> buildFallbackProfileIfHqSupervisor(username));
    }

    private BranchManagerProfile buildFallbackProfileIfHqSupervisor(String username) {
        User user = getUser(username);
        if (hasAnyRole(user, RoleName.ADMIN, RoleName.AUDITOR)) {
            Branch defaultBranch = branchRepository.findByBranchCode("BR001")
                    .orElseThrow(() -> new InvalidTransactionException("Default branch BR001 not initialized"));
            BranchManagerProfile profile = new BranchManagerProfile();
            profile.setUser(user);
            profile.setBranch(defaultBranch);
            profile.setEmployeeId("EMP-" + user.getId());
            profile.setManagerId("HQ-" + user.getId());
            profile.setDepartment("Enterprise Branch Governance");
            profile.setEmploymentStatus("ACTIVE");
            profile.setShiftStatus("ON_SHIFT");
            profile.setDelegatedTxnLimit(new BigDecimal("10000000.00"));
            profile.setDelegatedLoanLimit(new BigDecimal("10000000.00"));
            return profile;
        }
        throw new AccessDeniedException("User '" + username + "' does not hold an assigned Branch Manager profile");
    }

    /**
     * Resolves authorized branch ID; allows ADMIN/AUDITOR to inspect a requested branch or default null for cross-branch,
     * while strictly locking BRANCH_MANAGER / BANK_MANAGER to their assigned branch.
     */
    @Transactional(readOnly = true)
    public Branch resolveAuthorizedBranch(String username, String requestedBranchCode) {
        User user = getUser(username);
        if (isCrossBranchAuthorized(user)) {
            if (requestedBranchCode != null && !requestedBranchCode.isBlank()) {
                return branchRepository.findByBranchCode(requestedBranchCode.trim())
                        .orElseThrow(() -> new InvalidTransactionException("Branch not found: " + requestedBranchCode));
            }
            return requireManagerProfile(username).getBranch();
        }
        Branch assignedBranch = requireManagerProfile(username).getBranch();
        if (requestedBranchCode != null && !requestedBranchCode.isBlank()
                && !assignedBranch.getBranchCode().equalsIgnoreCase(requestedBranchCode.trim())) {
            throw new AccessDeniedException(
                    "Branch isolation violation: Manager assigned to " + assignedBranch.getBranchCode()
                            + " cannot access branch " + requestedBranchCode
            );
        }
        return assignedBranch;
    }

    public void assertBranchAccess(String username, Branch targetBranch) {
        User user = getUser(username);
        if (isCrossBranchAuthorized(user) || targetBranch == null) {
            return;
        }
        Branch assignedBranch = requireManagerProfile(username).getBranch();
        if (!assignedBranch.getId().equals(targetBranch.getId())) {
            throw new AccessDeniedException(
                    "Branch isolation violation: Manager assigned to " + assignedBranch.getBranchCode()
                            + " cannot access records belonging to branch " + targetBranch.getBranchCode()
            );
        }
    }

    public void assertNotSelfApproval(String actorUsername, String initiatorUsername, String entityLabel) {
        if (initiatorUsername != null && initiatorUsername.equalsIgnoreCase(actorUsername)) {
            throw new AccessDeniedException(
                    "Maker-checker violation: User '" + actorUsername + "' cannot approve or reject their own " + entityLabel
            );
        }
    }

    public boolean withinDelegatedTxnLimit(BranchManagerProfile profile, Branch branch, BigDecimal amount) {
        if (amount == null) {
            return true;
        }
        BigDecimal effectiveLimit = profile.getDelegatedTxnLimit();
        if (branch != null && branch.getHighValueTxnThreshold() != null
                && effectiveLimit != null && effectiveLimit.compareTo(BigDecimal.ZERO) > 0) {
            return amount.compareTo(effectiveLimit) <= 0;
        }
        return effectiveLimit == null || amount.compareTo(effectiveLimit) <= 0;
    }

    public boolean withinDelegatedLoanLimit(BranchManagerProfile profile, Branch branch, BigDecimal amount) {
        if (amount == null) {
            return true;
        }
        BigDecimal limit = profile.getDelegatedLoanLimit();
        if (branch != null && branch.getDelegatedLoanApprovalLimit() != null) {
            limit = limit != null ? limit.min(branch.getDelegatedLoanApprovalLimit()) : branch.getDelegatedLoanApprovalLimit();
        }
        return limit == null || amount.compareTo(limit) <= 0;
    }

    public String primaryRoleOf(User user) {
        if (hasRole(user, RoleName.ADMIN)) return RoleName.ADMIN.name();
        if (hasRole(user, RoleName.BRANCH_MANAGER)) return RoleName.BRANCH_MANAGER.name();
        if (hasRole(user, RoleName.BANK_MANAGER)) return RoleName.BANK_MANAGER.name();
        if (hasRole(user, RoleName.AUDITOR)) return RoleName.AUDITOR.name();
        return user.getRoles().stream().findFirst().map(r -> r.getName().name()).orElse("STAFF");
    }

    @Transactional
    public void recordAudit(Branch branch, User actor, String actionType, String entityType,
                            String entityRef, String outcome, String reason, String details) {
        if (branch == null || actor == null) {
            return;
        }
        BranchAuditLog entry = new BranchAuditLog();
        entry.setAuditId("BAL-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase());
        entry.setBranch(branch);
        entry.setActorUsername(actor.getUsername());
        entry.setActorRole(primaryRoleOf(actor));
        entry.setActionType(actionType);
        entry.setEntityType(entityType);
        entry.setEntityRef(entityRef);
        entry.setOutcome(outcome != null ? outcome : "SUCCESS");
        entry.setReason(reason);
        entry.setDetails(details);
        branchAuditLogRepository.save(entry);
    }

    public String maskEmail(String email) {
        if (email == null || !email.contains("@")) return "***";
        String[] parts = email.split("@", 2);
        String prefix = parts[0].length() <= 2 ? "*" : parts[0].substring(0, 2) + "***";
        return prefix + "@" + parts[1];
    }

    public String maskPhone(String phone) {
        if (phone == null || phone.length() < 4) return "****";
        return "******" + phone.substring(phone.length() - 4);
    }

    public List<Branch> listAuthorizedBranches(String username) {
        User user = getUser(username);
        if (isCrossBranchAuthorized(user)) {
            return branchRepository.findAll();
        }
        return List.of(requireManagerProfile(username).getBranch());
    }
}
