package com.bank.transaction.service;

import com.bank.transaction.exception.CustomerNotFoundException;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.*;
import org.slf4j.MDC;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class SystemAccessService {

    public static final Set<String> RESTRICTED_FINANCIAL_PERMISSIONS = Set.of(
            "CASH_DEPOSIT", "CASH_WITHDRAWAL", "FUND_TRANSFER_INITIATE",
            "LOAN_FINAL_APPROVE", "LOAN_DISBURSEMENT_APPROVE",
            "BRANCH_APPROVAL_DECIDE", "BRANCH_LOAN_APPROVE",
            "BRANCH_TRANSACTION_REVERSE", "BRANCH_CASH_RECONCILE_APPROVE"
    );

    public static final List<String> PRIMARY_ADMIN_ONLY_PRIVILEGES = List.of(
            "SYSTEM_SECURITY_CONFIG_UPDATE",
            "SYSTEM_ROLE_CREATE",
            "SYSTEM_PERMISSION_UPDATE",
            "SYSTEM_RECOVERY_APPROVE",
            "SYSTEM_MAINTENANCE_MANAGE"
    );

    private final UserRepository userRepository;
    private final SystemAdminProfileRepository profileRepository;
    private final SystemAuditLogRepository auditLogRepository;
    private final AuthenticationChallengeRepository challengeRepository;
    private final PasswordEncoder passwordEncoder;

    public SystemAccessService(UserRepository userRepository,
                               SystemAdminProfileRepository profileRepository,
                               SystemAuditLogRepository auditLogRepository,
                               AuthenticationChallengeRepository challengeRepository,
                               PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.auditLogRepository = auditLogRepository;
        this.challengeRepository = challengeRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public User getUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new CustomerNotFoundException("Authenticated user not found: " + username));
    }

    public boolean hasRole(User user, RoleName roleName) {
        return user.getRoles().stream().anyMatch(r -> r.hasName(roleName));
    }

    public boolean hasRoleName(User user, String roleName) {
        return user.getRoles().stream().anyMatch(r -> r.getName().equalsIgnoreCase(roleName));
    }

    @Transactional(readOnly = true)
    public SystemAdminProfile requireAdminProfile(String username) {
        User user = getUser(username);
        Optional<SystemAdminProfile> opt = profileRepository.findByUsernameWithUser(username);
        if (opt.isPresent()) {
            return opt.get();
        }
        if (hasRole(user, RoleName.ADMIN)) {
            SystemAdminProfile fallback = new SystemAdminProfile();
            fallback.setUser(user);
            fallback.setEmployeeId("EMP0001");
            fallback.setAdminId("SYSADM-HQ");
            fallback.setAdminTier("PRIMARY_SYSTEM_ADMIN");
            fallback.setPrimaryAdmin(true);
            fallback.setMfaEnforced(true);
            return fallback;
        }
        throw new AccessDeniedException("User '" + username + "' does not hold an authorized System Administrator profile");
    }

    @Transactional(readOnly = true)
    public boolean isPrimarySystemAdmin(String username) {
        SystemAdminProfile profile = requireAdminProfile(username);
        return profile.isPrimaryAdmin() || "PRIMARY_SYSTEM_ADMIN".equalsIgnoreCase(profile.getAdminTier());
    }

    @Transactional(readOnly = true)
    public void requirePrivilegedTier(String username, String operationName) {
        if (!isPrimarySystemAdmin(username)) {
            throw new AccessDeniedException("Delegated System Administrator '" + username
                    + "' requires Primary System Administrator privilege for: " + operationName);
        }
    }

    @Transactional(readOnly = true)
    public void requireReauthentication(String username, String rawPassword, String challengeId) {
        User actor = getUser(username);
        boolean validPassword = rawPassword != null && !rawPassword.isBlank()
                && passwordEncoder.matches(rawPassword, actor.getPasswordHash());
        if (validPassword) {
            return;
        }
        if (challengeId != null && !challengeId.isBlank()) {
            AuthenticationChallenge ch = challengeRepository.findByChallengeIdAndUserId(challengeId, actor.getId())
                    .orElseThrow(() -> new AccessDeniedException("Invalid MFA reauthentication challenge"));
            if (ch.getStatus() == ChallengeStatus.VERIFIED
                    && ch.getExpiresAt() != null
                    && ch.getExpiresAt().isAfter(OffsetDateTime.now(ZoneOffset.UTC))) {
                return;
            }
        }
        throw new AccessDeniedException("Privileged administrative action requires valid password reauthentication or verified MFA challenge");
    }

    public void assertNotSelfLockout(String actorUsername, String targetUsername, String actionLabel) {
        if (actorUsername != null && actorUsername.equalsIgnoreCase(targetUsername)) {
            throw new InvalidTransactionException("Self-lockout guard: cannot perform '" + actionLabel + "' on your own active administrator account");
        }
    }

    @Transactional(readOnly = true)
    public void assertNotLastActiveSystemAdmin(User targetUser) {
        boolean isSysAdmin = hasRole(targetUser, RoleName.SYSTEM_ADMIN);
        if (!isSysAdmin) {
            return;
        }
        long activeCount = userRepository.findAll().stream()
                .filter(u -> u.isEnabled() && "ACTIVE".equalsIgnoreCase(u.getStatus()))
                .filter(u -> hasRole(u, RoleName.SYSTEM_ADMIN))
                .count();
        if (activeCount <= 1) {
            throw new InvalidTransactionException("Continuity guard: cannot suspend, disable, or strip the last active SYSTEM_ADMIN account");
        }
    }

    public void assertNonFinancialPermissionsOnly(Collection<String> permissionNames) {
        if (permissionNames == null) return;
        for (String perm : permissionNames) {
            if (RESTRICTED_FINANCIAL_PERMISSIONS.contains(perm.toUpperCase())) {
                throw new AccessDeniedException("Separation of duties violation: financial approval/execution authority '"
                        + perm + "' cannot be assigned to technical System Administrator or custom technical roles");
            }
        }
    }

    public String primaryRoleOf(User user) {
        if (hasRole(user, RoleName.SYSTEM_ADMIN)) return RoleName.SYSTEM_ADMIN.name();
        if (hasRole(user, RoleName.ADMIN)) return RoleName.ADMIN.name();
        return user.getRoles().stream().findFirst().map(Role::getName).orElse("SYSTEM_OPERATOR");
    }

    @Transactional
    public void recordAudit(User actor, String actionType, String module, String resourceType,
                            String resourceId, String prevVal, String newVal,
                            String outcome, String severity, String reason) {
        SystemAuditLog entry = new SystemAuditLog();
        entry.setAuditId("SYSAUD-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase());
        entry.setCorrelationId(MDC.get("traceId"));
        entry.setActorUsername(actor != null ? actor.getUsername() : "SYSTEM");
        entry.setActorRole(actor != null ? primaryRoleOf(actor) : "SYSTEM");
        entry.setActionType(actionType);
        entry.setModule(module);
        entry.setResourceType(resourceType);
        entry.setResourceId(resourceId);
        entry.setPreviousValue(truncate(prevVal, 950));
        entry.setNewValue(truncate(newVal, 950));
        entry.setOutcome(outcome != null ? outcome : "SUCCESS");
        entry.setSeverity(severity != null ? severity : "INFO");
        entry.setIpAddress(MDC.get("clientIp"));
        entry.setReason(truncate(reason, 490));
        auditLogRepository.save(entry);
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() > max ? s.substring(0, max) : s;
    }
}
