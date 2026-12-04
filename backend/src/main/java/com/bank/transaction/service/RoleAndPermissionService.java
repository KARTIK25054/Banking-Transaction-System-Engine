package com.bank.transaction.service;

import com.bank.transaction.dto.sysadmin.SystemAdminWorkflowDtos.*;
import com.bank.transaction.exception.CustomerNotFoundException;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class RoleAndPermissionService {

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final UserRepository userRepository;
    private final PrivilegedAccessRequestRepository privilegedRequestRepository;
    private final SystemAccessService accessService;

    public RoleAndPermissionService(RoleRepository roleRepository,
                                    PermissionRepository permissionRepository,
                                    UserRepository userRepository,
                                    PrivilegedAccessRequestRepository privilegedRequestRepository,
                                    SystemAccessService accessService) {
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
        this.userRepository = userRepository;
        this.privilegedRequestRepository = privilegedRequestRepository;
        this.accessService = accessService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getRoleAndPermissionMatrix() {
        List<User> allUsers = userRepository.findAll();
        List<Role> roles = roleRepository.findAllByOrderByHierarchyLevelDescNameAsc();
        List<Permission> perms = permissionRepository.findAllByOrderByNameAsc();

        List<Map<String, Object>> roleDtos = roles.stream().map(r -> {
            long userCount = allUsers.stream().filter(u -> u.getRoles().stream().anyMatch(ur -> ur.getName().equals(r.getName()))).count();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("name", r.getName());
            m.put("description", r.getDescription());
            m.put("systemRole", r.isSystemRole());
            m.put("hierarchyLevel", r.getHierarchyLevel());
            m.put("userCount", userCount);
            m.put("permissions", r.getPermissions().stream().map(Permission::getName).sorted().collect(Collectors.toList()));
            return m;
        }).collect(Collectors.toList());

        List<Map<String, Object>> permDtos = perms.stream().map(p -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.getId());
            m.put("name", p.getName());
            m.put("description", p.getDescription());
            m.put("module", inferModule(p.getName()));
            m.put("financialControl", SystemAccessService.RESTRICTED_FINANCIAL_PERMISSIONS.contains(p.getName().toUpperCase()));
            return m;
        }).collect(Collectors.toList());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("roles", roleDtos);
        out.put("permissions", permDtos);
        out.put("privilegedRequests", privilegedRequestRepository.findAllByOrderByCreatedAtDesc());
        return out;
    }

    @Transactional
    public Map<String, Object> createCustomRole(String actorUsername, CreateCustomRoleRequest req) {
        User actor = accessService.getUser(actorUsername);
        accessService.requirePrivilegedTier(actorUsername, "SYSTEM_ROLE_CREATE");
        accessService.requireReauthentication(actorUsername, req.getReauthPassword(), req.getChallengeId());

        String normalizedName = req.getName().trim().toUpperCase().replaceAll("[^A-Z0-9_]", "_");
        if (roleRepository.findByName(normalizedName).isPresent()) {
            throw new InvalidTransactionException("Role already exists: " + normalizedName);
        }
        accessService.assertNonFinancialPermissionsOnly(req.getPermissionNames());

        Set<Permission> permSet = new HashSet<>();
        if (req.getPermissionNames() != null) {
            for (String pName : req.getPermissionNames()) {
                Permission p = permissionRepository.findByName(pName.trim().toUpperCase())
                        .orElseThrow(() -> new InvalidTransactionException("Unknown permission: " + pName));
                permSet.add(p);
            }
        }

        Role role = new Role(normalizedName, req.getDescription().trim(), false, Math.min(85, Math.max(10, req.getHierarchyLevel())));
        role.setPermissions(permSet);
        Role saved = roleRepository.save(role);

        accessService.recordAudit(actor, "CUSTOM_ROLE_CREATED", "ROLE_MANAGEMENT", "ROLE",
                saved.getName(), null, "perms=" + permSet.size(), "SUCCESS", "HIGH",
                "Created custom role " + saved.getName());
        return Map.of("name", saved.getName(), "systemRole", saved.isSystemRole(), "permissionCount", permSet.size());
    }

    @Transactional
    public Map<String, Object> updateRolePermissions(String actorUsername, String roleName, UpdateRolePermissionsRequest req) {
        User actor = accessService.getUser(actorUsername);
        accessService.requirePrivilegedTier(actorUsername, "SYSTEM_PERMISSION_UPDATE");
        accessService.requireReauthentication(actorUsername, req.getReauthPassword(), req.getChallengeId());

        Role role = roleRepository.findByName(roleName.trim().toUpperCase())
                .orElseThrow(() -> new InvalidTransactionException("Role not found: " + roleName));
        if (role.isSystemRole() && ("ADMIN".equalsIgnoreCase(role.getName()) || "SYSTEM_ADMIN".equalsIgnoreCase(role.getName()))) {
            throw new InvalidTransactionException("Protected built-in administrator role permissions cannot be directly modified");
        }
        accessService.assertNonFinancialPermissionsOnly(req.getPermissionNames());

        String prevPerms = role.getPermissions().stream().map(Permission::getName).sorted().collect(Collectors.joining(","));
        Set<Permission> nextPerms = new HashSet<>();
        if (req.getPermissionNames() != null) {
            for (String pName : req.getPermissionNames()) {
                Permission p = permissionRepository.findByName(pName.trim().toUpperCase())
                        .orElseThrow(() -> new InvalidTransactionException("Unknown permission: " + pName));
                nextPerms.add(p);
            }
        }
        if (req.getDescription() != null && !req.getDescription().isBlank()) {
            role.setDescription(req.getDescription().trim());
        }
        role.setPermissions(nextPerms);
        roleRepository.save(role);

        String newPerms = nextPerms.stream().map(Permission::getName).sorted().collect(Collectors.joining(","));
        accessService.recordAudit(actor, "ROLE_PERMISSIONS_UPDATED", "ROLE_MANAGEMENT", "ROLE",
                role.getName(), prevPerms, newPerms, "SUCCESS", "HIGH", req.getReason());
        return Map.of("roleName", role.getName(), "permissions", nextPerms.stream().map(Permission::getName).sorted().toList());
    }

    @Transactional
    public Map<String, Object> assignOrRevokeRole(String actorUsername, String targetUsername, UserRoleAssignmentRequest req) {
        User actor = accessService.getUser(actorUsername);
        User target = userRepository.findByUsername(targetUsername)
                .orElseThrow(() -> new CustomerNotFoundException("User not found: " + targetUsername));
        String targetRoleName = req.getRoleName().trim().toUpperCase();
        String action = req.getAction().trim().toUpperCase();

        Role role = roleRepository.findByName(targetRoleName)
                .orElseThrow(() -> new InvalidTransactionException("Role not found: " + targetRoleName));

        if ("SYSTEM_ADMIN".equals(targetRoleName) || "ADMIN".equals(targetRoleName)
                || "BRANCH_MANAGER".equals(targetRoleName)) {
            if ("ASSIGN".equals(action) && !accessService.isPrimarySystemAdmin(actorUsername)) {
                PrivilegedAccessRequest par = new PrivilegedAccessRequest();
                par.setRequestRef("PAR-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
                par.setRequestType("PRIVILEGED_ROLE_ASSIGN");
                par.setTargetUsername(targetUsername);
                par.setTargetRoleName(targetRoleName);
                par.setReason(req.getReason().trim());
                par.setRequestedBy(actorUsername);
                par.setStatus("PENDING_APPROVAL");
                privilegedRequestRepository.save(par);

                accessService.recordAudit(actor, "PRIVILEGED_ACCESS_REQUESTED", "ROLE_MANAGEMENT", "PRIVILEGED_REQUEST",
                        par.getRequestRef(), null, targetUsername + ":" + targetRoleName, "PENDING_APPROVAL", "HIGH", req.getReason());
                return Map.of("status", "PENDING_APPROVAL", "requestRef", par.getRequestRef());
            }
            accessService.requirePrivilegedTier(actorUsername, "SYSTEM_ROLE_" + action);
            accessService.requireReauthentication(actorUsername, req.getReauthPassword(), req.getChallengeId());
        }

        String prevRoles = target.getRoles().stream().map(Role::getName).sorted().collect(Collectors.joining(","));
        if ("ASSIGN".equals(action)) {
            target.getRoles().add(role);
        } else if ("REVOKE".equals(action)) {
            accessService.assertNotSelfLockout(actorUsername, targetUsername, "REVOKE_ROLE_" + targetRoleName);
            if ("SYSTEM_ADMIN".equals(targetRoleName)) {
                accessService.assertNotLastActiveSystemAdmin(target);
            }
            if (target.getRoles().size() <= 1 && target.getRoles().contains(role)) {
                throw new InvalidTransactionException("Cannot revoke the user's sole remaining role");
            }
            target.getRoles().remove(role);
        } else {
            throw new InvalidTransactionException("Unsupported role action: " + action);
        }
        target.setUpdatedBy(actorUsername);
        userRepository.save(target);

        String nextRoles = target.getRoles().stream().map(Role::getName).sorted().collect(Collectors.joining(","));
        accessService.recordAudit(actor, "USER_ROLE_" + action, "ROLE_MANAGEMENT", "USER",
                targetUsername, prevRoles, nextRoles, "SUCCESS", "HIGH", req.getReason());
        return Map.of("username", targetUsername, "roles", nextRoles.isEmpty() ? List.of() : Arrays.asList(nextRoles.split(",")));
    }

    @Transactional
    public PrivilegedAccessRequest decidePrivilegedRequest(String actorUsername, String requestRef, GovernanceDecisionRequest req) {
        User actor = accessService.getUser(actorUsername);
        accessService.requirePrivilegedTier(actorUsername, "PRIVILEGED_ACCESS_DECIDE");
        accessService.requireReauthentication(actorUsername, req.getReauthPassword(), req.getChallengeId());

        PrivilegedAccessRequest par = privilegedRequestRepository.findByRequestRef(requestRef)
                .orElseThrow(() -> new InvalidTransactionException("Privileged request not found: " + requestRef));
        if (!"PENDING_APPROVAL".equalsIgnoreCase(par.getStatus())) {
            throw new InvalidTransactionException("Request already decided: " + par.getStatus());
        }
        if (par.getRequestedBy().equalsIgnoreCase(actorUsername)) {
            throw new InvalidTransactionException("Maker-Checker violation: requester cannot self-approve privileged access");
        }

        String dec = req.getDecision().trim().toUpperCase();
        par.setStatus("APPROVED".equals(dec) ? "APPROVED" : "REJECTED");
        par.setApprovedBy(actorUsername);
        par.setReviewNotes(req.getReviewNotes().trim());
        par.setReviewedAt(OffsetDateTime.now(ZoneOffset.UTC));
        privilegedRequestRepository.save(par);

        if ("APPROVED".equals(par.getStatus())) {
            User target = accessService.getUser(par.getTargetUsername());
            Role role = roleRepository.findByName(par.getTargetRoleName())
                    .orElseThrow(() -> new InvalidTransactionException("Role not found: " + par.getTargetRoleName()));
            target.getRoles().add(role);
            target.setUpdatedBy(actorUsername);
            userRepository.save(target);
        }

        accessService.recordAudit(actor, "PRIVILEGED_REQUEST_" + par.getStatus(), "ROLE_MANAGEMENT",
                "PRIVILEGED_REQUEST", requestRef, "PENDING_APPROVAL", par.getStatus(), "SUCCESS", "HIGH", req.getReviewNotes());
        return par;
    }

    private String inferModule(String permissionName) {
        if (permissionName.startsWith("SYSTEM_")) return "SYSTEM_ADMIN";
        if (permissionName.startsWith("BRANCH_")) return "BRANCH_MANAGER";
        if (permissionName.startsWith("RISK_")) return "RISK_ANALYST";
        if (permissionName.startsWith("LOAN_")) return "LOAN_OFFICER";
        return "TELLER_AND_CORE";
    }
}
