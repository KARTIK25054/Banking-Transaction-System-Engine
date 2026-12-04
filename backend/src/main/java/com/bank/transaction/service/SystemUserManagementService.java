package com.bank.transaction.service;

import com.bank.transaction.dto.sysadmin.SystemAdminWorkflowDtos.*;
import com.bank.transaction.exception.CustomerNotFoundException;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class SystemUserManagementService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final BranchRepository branchRepository;
    private final UserMfaSettingsRepository mfaSettingsRepository;
    private final UserSessionRepository sessionRepository;
    private final SecurityEventRepository securityEventRepository;
    private final SystemAdminProfileRepository systemAdminProfileRepository;
    private final TellerProfileRepository tellerProfileRepository;
    private final LoanOfficerProfileRepository loanOfficerProfileRepository;
    private final BranchManagerProfileRepository branchManagerProfileRepository;
    private final RiskAnalystProfileRepository riskAnalystProfileRepository;
    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;
    private final SystemAccessService accessService;

    public SystemUserManagementService(UserRepository userRepository,
                                       RoleRepository roleRepository,
                                       BranchRepository branchRepository,
                                       UserMfaSettingsRepository mfaSettingsRepository,
                                       UserSessionRepository sessionRepository,
                                       SecurityEventRepository securityEventRepository,
                                       SystemAdminProfileRepository systemAdminProfileRepository,
                                       TellerProfileRepository tellerProfileRepository,
                                       LoanOfficerProfileRepository loanOfficerProfileRepository,
                                       BranchManagerProfileRepository branchManagerProfileRepository,
                                       RiskAnalystProfileRepository riskAnalystProfileRepository,
                                       CustomerRepository customerRepository,
                                       PasswordEncoder passwordEncoder,
                                       SystemAccessService accessService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.branchRepository = branchRepository;
        this.mfaSettingsRepository = mfaSettingsRepository;
        this.sessionRepository = sessionRepository;
        this.securityEventRepository = securityEventRepository;
        this.systemAdminProfileRepository = systemAdminProfileRepository;
        this.tellerProfileRepository = tellerProfileRepository;
        this.loanOfficerProfileRepository = loanOfficerProfileRepository;
        this.branchManagerProfileRepository = branchManagerProfileRepository;
        this.riskAnalystProfileRepository = riskAnalystProfileRepository;
        this.customerRepository = customerRepository;
        this.passwordEncoder = passwordEncoder;
        this.accessService = accessService;
    }

    @Transactional(readOnly = true)
    public Page<Map<String, Object>> searchUsers(String q, String roleFilter, String statusFilter,
                                                 String verificationFilter, int page, int size) {
        String ql = q != null ? q.trim().toLowerCase() : null;
        Map<Long, Boolean> mfaByUser = mfaSettingsRepository.findAll().stream()
                .collect(Collectors.toMap(s -> s.getUser().getId(), UserMfaSettings::isMfaEnabled, (a, b) -> b));

        List<Map<String, Object>> filtered = userRepository.findAll().stream()
                .sorted(Comparator.comparing(User::getId))
                .map(u -> toSafeUserSummary(u, mfaByUser.getOrDefault(u.getId(), false)))
                .filter(m -> ql == null || ql.isBlank()
                        || String.valueOf(m.get("username")).toLowerCase().contains(ql)
                        || String.valueOf(m.get("email")).toLowerCase().contains(ql)
                        || String.valueOf(m.get("employeeId")).toLowerCase().contains(ql)
                        || String.valueOf(m.get("customerNumber")).toLowerCase().contains(ql))
                .filter(m -> {
                    if (roleFilter == null || roleFilter.isBlank() || "ALL".equalsIgnoreCase(roleFilter)) return true;
                    @SuppressWarnings("unchecked")
                    List<String> roles = (List<String>) m.get("roles");
                    return roles.stream().anyMatch(r -> r.equalsIgnoreCase(roleFilter));
                })
                .filter(m -> statusFilter == null || statusFilter.isBlank() || "ALL".equalsIgnoreCase(statusFilter)
                        || statusFilter.equalsIgnoreCase(String.valueOf(m.get("status"))))
                .filter(m -> verificationFilter == null || verificationFilter.isBlank() || "ALL".equalsIgnoreCase(verificationFilter)
                        || verificationFilter.equalsIgnoreCase(String.valueOf(m.get("verificationStatus"))))
                .collect(Collectors.toList());

        PageRequest pg = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)));
        int start = Math.min((int) pg.getOffset(), filtered.size());
        int end = Math.min(start + pg.getPageSize(), filtered.size());
        return new PageImpl<>(filtered.subList(start, end), pg, filtered.size());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getUserDetail(String username) {
        User u = userRepository.findByUsername(username)
                .orElseThrow(() -> new CustomerNotFoundException("User not found: " + username));
        UserMfaSettings mfa = mfaSettingsRepository.findByUserId(u.getId()).orElse(null);

        Map<String, Object> out = new LinkedHashMap<>(toSafeUserSummary(u, mfa != null && mfa.isMfaEnabled()));
        out.put("suspendedReason", u.getSuspendedReason());
        out.put("suspendedAt", u.getSuspendedAt());
        out.put("createdBy", u.getCreatedBy());
        out.put("updatedBy", u.getUpdatedBy());
        out.put("failedLoginAttempts", mfa != null ? mfa.getFailedLoginAttempts() : 0);
        out.put("lockedUntil", mfa != null ? mfa.getLockedUntil() : null);

        out.put("activeSessions", sessionRepository.findByUserIdAndStatusOrderByIssuedAtDesc(u.getId(), "ACTIVE").stream()
                .map(s -> Map.<String, Object>of(
                        "sessionId", s.getSessionId(),
                        "ipAddress", s.getIpAddress() != null ? s.getIpAddress() : "Unknown",
                        "issuedAt", s.getIssuedAt(),
                        "expiresAt", s.getExpiresAt(),
                        "status", s.getStatus()
                )).collect(Collectors.toList()));

        out.put("recentLoginHistory", securityEventRepository.findByUserIdOrderByCreatedAtDesc(u.getId(), PageRequest.of(0, 15))
                .getContent().stream().map(se -> Map.<String, Object>of(
                        "eventId", se.getEventId(),
                        "eventType", se.getEventType(),
                        "severity", se.getSeverity(),
                        "outcome", se.getOutcome(),
                        "ipAddress", se.getIpAddress() != null ? se.getIpAddress() : "Unknown",
                        "createdAt", se.getCreatedAt()
                )).collect(Collectors.toList()));
        return out;
    }

    @Transactional
    public Map<String, Object> createUser(String actorUsername, CreateUserRequest req) {
        User actor = accessService.getUser(actorUsername);
        String targetRoleName = req.getRoleName().trim().toUpperCase();
        if ("SYSTEM_ADMIN".equals(targetRoleName) || "ADMIN".equals(targetRoleName)) {
            accessService.requirePrivilegedTier(actorUsername, "CREATE_ADMIN_USER");
            accessService.requireReauthentication(actorUsername, req.getReauthPassword(), req.getChallengeId());
        }
        if (userRepository.existsByUsername(req.getUsername().trim())) {
            throw new InvalidTransactionException("Username already exists: " + req.getUsername());
        }
        if (userRepository.existsByEmail(req.getEmail().trim())) {
            throw new InvalidTransactionException("Email already registered: " + req.getEmail());
        }

        Role role = roleRepository.findByName(targetRoleName)
                .orElseThrow(() -> new InvalidTransactionException("Role not found: " + targetRoleName));

        User u = new User(req.getUsername().trim(), req.getEmail().trim(), passwordEncoder.encode(req.getTemporaryPassword()));
        u.setEnabled(true);
        u.setStatus("ACTIVE");
        u.setVerificationStatus("VERIFIED");
        u.setCreatedBy(actorUsername);
        u.setUpdatedBy(actorUsername);
        u.setRoles(new HashSet<>(Set.of(role)));
        User saved = userRepository.save(u);

        if ("SYSTEM_ADMIN".equals(targetRoleName)) {
            SystemAdminProfile sap = new SystemAdminProfile();
            sap.setUser(saved);
            sap.setEmployeeId(req.getEmployeeId() != null && !req.getEmployeeId().isBlank()
                    ? req.getEmployeeId().trim()
                    : "EMP9" + String.format("%03d", saved.getId() % 1000));
            sap.setAdminId("SYSADM" + String.format("%02d", saved.getId() % 100));
            sap.setDepartment(req.getDepartment() != null && !req.getDepartment().isBlank()
                    ? req.getDepartment().trim()
                    : "Enterprise Platform Operations & Security");
            sap.setAdminTier("PRIMARY_SYSTEM_ADMIN".equalsIgnoreCase(req.getAdminTier())
                    ? "PRIMARY_SYSTEM_ADMIN" : "DELEGATED_SYSTEM_ADMIN");
            sap.setPrimaryAdmin("PRIMARY_SYSTEM_ADMIN".equalsIgnoreCase(sap.getAdminTier()));
            sap.setMfaEnforced(true);
            systemAdminProfileRepository.save(sap);
        }

        accessService.recordAudit(actor, "USER_CREATED", "USER_MANAGEMENT", "USER",
                saved.getUsername(), null, "role=" + targetRoleName, "SUCCESS", "HIGH",
                "Created account with role " + targetRoleName);
        return toSafeUserSummary(saved, false);
    }

    @Transactional
    public Map<String, Object> updateUser(String actorUsername, String targetUsername, UpdateUserRequest req) {
        User actor = accessService.getUser(actorUsername);
        User target = userRepository.findByUsername(targetUsername)
                .orElseThrow(() -> new CustomerNotFoundException("User not found: " + targetUsername));
        String prev = "email=" + target.getEmail() + ", verification=" + target.getVerificationStatus();

        if (req.getEmail() != null && !req.getEmail().isBlank() && !req.getEmail().equalsIgnoreCase(target.getEmail())) {
            if (userRepository.existsByEmail(req.getEmail().trim())) {
                throw new InvalidTransactionException("Email already in use");
            }
            target.setEmail(req.getEmail().trim());
        }
        if (req.getVerificationStatus() != null && !req.getVerificationStatus().isBlank()) {
            target.setVerificationStatus(req.getVerificationStatus().trim().toUpperCase());
        }
        target.setUpdatedBy(actorUsername);
        userRepository.save(target);

        accessService.recordAudit(actor, "USER_UPDATED", "USER_MANAGEMENT", "USER",
                targetUsername, prev, "email=" + target.getEmail() + ", verification=" + target.getVerificationStatus(),
                "SUCCESS", "INFO", req.getReason());
        return getUserDetail(targetUsername);
    }

    @Transactional
    public Map<String, Object> changeUserStatus(String actorUsername, String targetUsername, UserStatusChangeRequest req) {
        User actor = accessService.getUser(actorUsername);
        User target = userRepository.findByUsername(targetUsername)
                .orElseThrow(() -> new CustomerNotFoundException("User not found: " + targetUsername));

        String action = req.getAction().trim().toUpperCase();
        String prevStatus = target.getStatus();

        switch (action) {
            case "SUSPEND", "DEACTIVATE" -> {
                accessService.assertNotSelfLockout(actorUsername, targetUsername, action);
                accessService.assertNotLastActiveSystemAdmin(target);
                if (accessService.hasRole(target, RoleName.SYSTEM_ADMIN)) {
                    accessService.requirePrivilegedTier(actorUsername, "SUSPEND_SYSTEM_ADMIN");
                    accessService.requireReauthentication(actorUsername, req.getReauthPassword(), req.getChallengeId());
                }
                target.setEnabled(false);
                target.setStatus("SUSPEND".equals(action) ? "SUSPENDED" : "INACTIVE");
                target.setSuspendedReason(req.getReason().trim());
                target.setSuspendedAt(OffsetDateTime.now(ZoneOffset.UTC));
                // Force revoke active sessions immediately
                OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
                for (UserSession s : sessionRepository.findByUserIdAndStatusOrderByIssuedAtDesc(target.getId(), "ACTIVE")) {
                    s.setStatus("REVOKED");
                    s.setRevokedBy(actorUsername);
                    s.setRevokedAt(now);
                    s.setRevokeReason("User account " + target.getStatus() + ": " + req.getReason());
                    sessionRepository.save(s);
                }
            }
            case "ACTIVATE", "UNLOCK" -> {
                target.setEnabled(true);
                target.setStatus("ACTIVE");
                target.setSuspendedReason(null);
                target.setSuspendedAt(null);
                mfaSettingsRepository.findByUserId(target.getId()).ifPresent(mfa -> {
                    mfa.setFailedLoginAttempts(0);
                    mfa.setLockedUntil(null);
                    mfaSettingsRepository.save(mfa);
                });
            }
            default -> throw new InvalidTransactionException("Unsupported user status action: " + action);
        }

        target.setUpdatedBy(actorUsername);
        userRepository.save(target);

        accessService.recordAudit(actor, "USER_STATUS_" + action, "USER_MANAGEMENT", "USER",
                targetUsername, prevStatus, target.getStatus(), "SUCCESS", "HIGH", req.getReason());
        return getUserDetail(targetUsername);
    }

    private Map<String, Object> toSafeUserSummary(User u, boolean mfaEnabled) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("userId", u.getId());
        m.put("username", u.getUsername());
        boolean isCustomer = u.getRoles().stream().anyMatch(r -> r.hasName(RoleName.CUSTOMER))
                && u.getRoles().size() == 1;
        m.put("email", isCustomer ? maskEmail(u.getEmail()) : u.getEmail());
        m.put("roles", u.getRoles().stream().map(Role::getName).sorted().collect(Collectors.toList()));
        m.put("enabled", u.isEnabled());
        m.put("status", u.getStatus());
        m.put("verificationStatus", u.getVerificationStatus());
        m.put("lastLoginAt", u.getLastLoginAt());
        m.put("mfaEnabled", mfaEnabled);
        m.put("createdAt", u.getCreatedAt());

        String branchCode = null;
        String employeeId = null;
        String customerNumber = null;
        var sysOpt = systemAdminProfileRepository.findByUserId(u.getId());
        if (sysOpt.isPresent()) {
            employeeId = sysOpt.get().getEmployeeId();
        }
        var tpOpt = tellerProfileRepository.findByUsernameWithDetails(u.getUsername());
        if (tpOpt.isPresent()) {
            employeeId = tpOpt.get().getEmployeeId();
            branchCode = tpOpt.get().getBranch().getBranchCode();
        }
        var loOpt = loanOfficerProfileRepository.findByUsernameWithDetails(u.getUsername());
        if (loOpt.isPresent()) {
            employeeId = loOpt.get().getEmployeeId();
            branchCode = loOpt.get().getBranch().getBranchCode();
        }
        var bmOpt = branchManagerProfileRepository.findByUsernameWithDetails(u.getUsername());
        if (bmOpt.isPresent()) {
            employeeId = bmOpt.get().getEmployeeId();
            branchCode = bmOpt.get().getBranch().getBranchCode();
        }
        var raOpt = riskAnalystProfileRepository.findByUsernameWithDetails(u.getUsername());
        if (raOpt.isPresent()) {
            employeeId = raOpt.get().getEmployeeId();
            branchCode = raOpt.get().getBranch().getBranchCode();
        }
        if (isCustomer) {
            customerNumber = customerRepository.findByUserId(u.getId()).map(Customer::getCustomerNumber).orElse(null);
        }

        m.put("branchCode", branchCode);
        m.put("employeeId", employeeId);
        m.put("customerNumber", customerNumber);
        return m;
    }

    private String maskEmail(String email) {
        if (email == null || !email.contains("@")) return "***";
        String[] p = email.split("@", 2);
        String local = p[0];
        String maskedLocal = local.length() <= 2 ? local.charAt(0) + "*" : local.substring(0, 2) + "***";
        return maskedLocal + "@" + p[1];
    }
}
