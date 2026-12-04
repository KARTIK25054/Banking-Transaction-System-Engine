package com.bank.transaction.controller;

import com.bank.transaction.dto.ApiResponse;
import com.bank.transaction.dto.sysadmin.SystemAdminWorkflowDtos.*;
import com.bank.transaction.model.PrivilegedAccessRequest;
import com.bank.transaction.service.RoleAndPermissionService;
import com.bank.transaction.service.SystemUserManagementService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/system-admin")
public class SystemUserRoleController {

    private final SystemUserManagementService userManagementService;
    private final RoleAndPermissionService rolePermissionService;

    public SystemUserRoleController(SystemUserManagementService userManagementService,
                                    RoleAndPermissionService rolePermissionService) {
        this.userManagementService = userManagementService;
        this.rolePermissionService = rolePermissionService;
    }

    @GetMapping("/users")
    @PreAuthorize("hasAuthority('SYSTEM_USER_VIEW')")
    public ResponseEntity<ApiResponse<Page<Map<String, Object>>>> searchUsers(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String verificationStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok("Users loaded",
                userManagementService.searchUsers(q, role, status, verificationStatus, page, size)));
    }

    @GetMapping("/users/{username}")
    @PreAuthorize("hasAuthority('SYSTEM_USER_VIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getUserDetail(@PathVariable String username) {
        return ResponseEntity.ok(ApiResponse.ok("User detail loaded", userManagementService.getUserDetail(username)));
    }

    @PostMapping("/users")
    @PreAuthorize("hasAuthority('SYSTEM_USER_CREATE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createUser(
            @Valid @RequestBody CreateUserRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("User account created",
                userManagementService.createUser(authentication.getName(), request)));
    }

    @PutMapping("/users/{username}")
    @PreAuthorize("hasAuthority('SYSTEM_USER_UPDATE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateUser(
            @PathVariable String username,
            @Valid @RequestBody UpdateUserRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("User updated",
                userManagementService.updateUser(authentication.getName(), username, request)));
    }

    @PostMapping("/users/{username}/status")
    @PreAuthorize("hasAnyAuthority('SYSTEM_USER_ACTIVATE','SYSTEM_USER_SUSPEND','SYSTEM_USER_UNLOCK')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> changeUserStatus(
            @PathVariable String username,
            @Valid @RequestBody UserStatusChangeRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("User status updated",
                userManagementService.changeUserStatus(authentication.getName(), username, request)));
    }

    @GetMapping("/roles/matrix")
    @PreAuthorize("hasAnyAuthority('SYSTEM_ROLE_VIEW','SYSTEM_PERMISSION_VIEW')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getRolesAndMatrix() {
        return ResponseEntity.ok(ApiResponse.ok("Role & permission matrix loaded",
                rolePermissionService.getRoleAndPermissionMatrix()));
    }

    @PostMapping("/roles")
    @PreAuthorize("hasAuthority('SYSTEM_ROLE_CREATE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createCustomRole(
            @Valid @RequestBody CreateCustomRoleRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Custom role created",
                rolePermissionService.createCustomRole(authentication.getName(), request)));
    }

    @PutMapping("/roles/{roleName}/permissions")
    @PreAuthorize("hasAnyAuthority('SYSTEM_ROLE_UPDATE','SYSTEM_PERMISSION_UPDATE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateRolePermissions(
            @PathVariable String roleName,
            @Valid @RequestBody UpdateRolePermissionsRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Role permissions updated",
                rolePermissionService.updateRolePermissions(authentication.getName(), roleName, request)));
    }

    @PostMapping("/users/{username}/roles")
    @PreAuthorize("hasAnyAuthority('SYSTEM_ROLE_ASSIGN','SYSTEM_ROLE_REVOKE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> assignOrRevokeRole(
            @PathVariable String username,
            @Valid @RequestBody UserRoleAssignmentRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Role assignment updated",
                rolePermissionService.assignOrRevokeRole(authentication.getName(), username, request)));
    }

    @PostMapping("/privileged-requests/{requestRef}/decision")
    @PreAuthorize("hasAuthority('SYSTEM_ROLE_ASSIGN')")
    public ResponseEntity<ApiResponse<PrivilegedAccessRequest>> decidePrivilegedRequest(
            @PathVariable String requestRef,
            @Valid @RequestBody GovernanceDecisionRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.ok("Privileged access decision recorded",
                rolePermissionService.decidePrivilegedRequest(authentication.getName(), requestRef, request)));
    }
}
