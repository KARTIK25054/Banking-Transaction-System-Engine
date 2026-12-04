package com.bank.transaction.service;

import com.bank.transaction.exception.CustomerNotFoundException;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.BranchManagerProfileRepository;
import com.bank.transaction.repository.BranchRepository;
import com.bank.transaction.repository.RiskAnalystProfileRepository;
import com.bank.transaction.repository.RiskAuditLogRepository;
import com.bank.transaction.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class RiskAccessService {

    private final RiskAnalystProfileRepository profileRepository;
    private final BranchManagerProfileRepository branchManagerProfileRepository;
    private final UserRepository userRepository;
    private final BranchRepository branchRepository;
    private final RiskAuditLogRepository auditLogRepository;

    public RiskAccessService(RiskAnalystProfileRepository profileRepository,
                             BranchManagerProfileRepository branchManagerProfileRepository,
                             UserRepository userRepository,
                             BranchRepository branchRepository,
                             RiskAuditLogRepository auditLogRepository) {
        this.profileRepository = profileRepository;
        this.branchManagerProfileRepository = branchManagerProfileRepository;
        this.userRepository = userRepository;
        this.branchRepository = branchRepository;
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(readOnly = true)
    public User getUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new CustomerNotFoundException("Authenticated user not found: " + username));
    }

    public boolean hasRole(User user, RoleName roleName) {
        return user.getRoles().stream().anyMatch(r -> r.hasName(roleName));
    }

    public boolean hasAnyRole(User user, RoleName... roles) {
        for (RoleName role : roles) {
            if (hasRole(user, role)) {
                return true;
            }
        }
        return false;
    }

    @Transactional(readOnly = true)
    public RiskAnalystProfile requireAnalystProfile(String username) {
        return profileRepository.findByUsernameWithDetails(username)
                .orElseGet(() -> buildFallbackProfileIfAuthorized(username));
    }

    private RiskAnalystProfile buildFallbackProfileIfAuthorized(String username) {
        User user = getUser(username);
        if (hasAnyRole(user, RoleName.ADMIN, RoleName.AUDITOR, RoleName.BRANCH_MANAGER, RoleName.BANK_MANAGER)) {
            Branch assignedBranch = branchManagerProfileRepository.findByUsernameWithDetails(username)
                    .map(BranchManagerProfile::getBranch)
                    .orElse(null);
            if (assignedBranch == null) {
                if (hasAnyRole(user, RoleName.ADMIN, RoleName.AUDITOR)) {
                    assignedBranch = branchRepository.findByBranchCode("BR001")
                            .orElseThrow(() -> new InvalidTransactionException("Default branch BR001 not initialized"));
                } else {
                    throw new AccessDeniedException("User '" + username + "' does not hold an assigned branch profile");
                }
            }
            RiskAnalystProfile p = new RiskAnalystProfile();
            p.setUser(user);
            p.setBranch(assignedBranch);
            p.setEmployeeId("EMP-" + user.getId());
            p.setAnalystId("GOV-" + user.getId());
            p.setDepartment("Enterprise Risk Governance");
            p.setCrossBranchScope(hasAnyRole(user, RoleName.ADMIN, RoleName.AUDITOR));
            p.setEmploymentStatus("ACTIVE");
            p.setShiftStatus("ON_SHIFT");
            return p;
        }
        throw new AccessDeniedException("User '" + username + "' does not hold an assigned Risk Analyst profile");
    }

    public boolean isCrossBranchAuthorized(String username) {
        User user = getUser(username);
        if (hasAnyRole(user, RoleName.ADMIN, RoleName.AUDITOR)) {
            return true;
        }
        return profileRepository.findByUsernameWithDetails(username)
                .map(RiskAnalystProfile::isCrossBranchScope)
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public Branch resolveAuthorizedBranch(String username, String requestedBranchCode) {
        if (isCrossBranchAuthorized(username)) {
            if (requestedBranchCode != null && !requestedBranchCode.isBlank()) {
                return branchRepository.findByBranchCode(requestedBranchCode.trim())
                        .orElseThrow(() -> new InvalidTransactionException("Branch not found: " + requestedBranchCode));
            }
            return requireAnalystProfile(username).getBranch();
        }
        Branch assigned = requireAnalystProfile(username).getBranch();
        if (requestedBranchCode != null && !requestedBranchCode.isBlank()
                && !assigned.getBranchCode().equalsIgnoreCase(requestedBranchCode.trim())) {
            throw new AccessDeniedException(
                    "Branch isolation violation: Risk Analyst assigned to " + assigned.getBranchCode()
                            + " cannot access branch " + requestedBranchCode
            );
        }
        return assigned;
    }

    public void assertBranchAccess(String username, Branch targetBranch) {
        if (targetBranch == null || isCrossBranchAuthorized(username)) {
            return;
        }
        Branch assigned = requireAnalystProfile(username).getBranch();
        if (!assigned.getId().equals(targetBranch.getId())) {
            throw new AccessDeniedException(
                    "Branch isolation violation: Risk Analyst assigned to " + assigned.getBranchCode()
                            + " cannot access records from branch " + targetBranch.getBranchCode()
            );
        }
    }

    public void assertNotSelfApproval(String actorUsername, String initiatorUsername, String actionLabel) {
        if (initiatorUsername != null && initiatorUsername.equalsIgnoreCase(actorUsername)) {
            throw new AccessDeniedException(
                    "Segregation of duties violation: User '" + actorUsername + "' cannot approve their own " + actionLabel
            );
        }
    }

    public String primaryRoleOf(User user) {
        if (hasRole(user, RoleName.ADMIN)) return RoleName.ADMIN.name();
        if (hasRole(user, RoleName.RISK_ANALYST)) return RoleName.RISK_ANALYST.name();
        if (hasRole(user, RoleName.BRANCH_MANAGER)) return RoleName.BRANCH_MANAGER.name();
        if (hasRole(user, RoleName.AUDITOR)) return RoleName.AUDITOR.name();
        return user.getRoles().stream().findFirst().map(Role::getName).orElse("STAFF");
    }

    @Transactional
    public void recordAudit(Branch branch, User actor, String actionType, String entityType,
                            String entityRef, String outcome, String reason, String details) {
        if (branch == null || actor == null) return;
        RiskAuditLog log = new RiskAuditLog();
        log.setAuditId("RAUD-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase());
        log.setBranch(branch);
        log.setActorUsername(actor.getUsername());
        log.setActorRole(primaryRoleOf(actor));
        log.setActionType(actionType);
        log.setEntityType(entityType);
        log.setEntityRef(entityRef);
        log.setOutcome(outcome != null ? outcome : "SUCCESS");
        log.setReason(reason);
        log.setDetails(details);
        auditLogRepository.save(log);
    }

    public String maskAccountNumber(String accountNumber) {
        if (accountNumber == null || accountNumber.length() <= 4) return "****";
        return "****" + accountNumber.substring(accountNumber.length() - 4);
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
        if (isCrossBranchAuthorized(username)) {
            return branchRepository.findAll();
        }
        return List.of(requireAnalystProfile(username).getBranch());
    }
}
