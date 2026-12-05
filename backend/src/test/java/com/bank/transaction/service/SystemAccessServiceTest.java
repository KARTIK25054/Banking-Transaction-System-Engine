package com.bank.transaction.service;

import com.bank.transaction.common.TestDataFactory;
import com.bank.transaction.model.RoleName;
import com.bank.transaction.model.SystemAdminProfile;
import com.bank.transaction.model.User;
import com.bank.transaction.repository.AuthenticationChallengeRepository;
import com.bank.transaction.repository.SystemAdminProfileRepository;
import com.bank.transaction.repository.SystemAuditLogRepository;
import com.bank.transaction.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("SystemAccessService & Separation of Duties Unit Tests")
class SystemAccessServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private SystemAdminProfileRepository profileRepository;
    @Mock private SystemAuditLogRepository auditLogRepository;
    @Mock private AuthenticationChallengeRepository challengeRepository;
    @Mock private PasswordEncoder passwordEncoder;

    @InjectMocks
    private SystemAccessService systemAccessService;

    @Test
    @DisplayName("Should deny non-admin users lacking a SystemAdminProfile")
    void requireAdminProfile_NonAdminWithoutProfile_ThrowsAccessDenied() {
        User customer = TestDataFactory.user(10L, "cust_1", RoleName.CUSTOMER);
        when(userRepository.findByUsername("cust_1")).thenReturn(Optional.of(customer));
        when(profileRepository.findByUsernameWithUser("cust_1")).thenReturn(Optional.empty());

        assertThrows(AccessDeniedException.class, () -> systemAccessService.requireAdminProfile("cust_1"));
    }

    @Test
    @DisplayName("Should synthesize primary profile fallback for ADMIN role without explicit SystemAdminProfile")
    void requireAdminProfile_AdminFallback_SucceedsAsPrimary() {
        User hqAdmin = TestDataFactory.user(1L, "hq_admin", RoleName.ADMIN);
        when(userRepository.findByUsername("hq_admin")).thenReturn(Optional.of(hqAdmin));
        when(profileRepository.findByUsernameWithUser("hq_admin")).thenReturn(Optional.empty());

        SystemAdminProfile profile = systemAccessService.requireAdminProfile("hq_admin");

        assertTrue(profile.isPrimaryAdmin());
        assertEquals("PRIMARY_SYSTEM_ADMIN", profile.getAdminTier());
    }

    @Test
    @DisplayName("Should reject secondary system admin attempting primary-only privileged operation")
    void requirePrivilegedTier_SecondaryAdmin_ThrowsAccessDenied() {
        User sysAdmin = TestDataFactory.adminUser(2L, "secondary_admin");
        SystemAdminProfile secondaryProfile = new SystemAdminProfile();
        secondaryProfile.setUser(sysAdmin);
        secondaryProfile.setPrimaryAdmin(false);
        secondaryProfile.setAdminTier("OPERATIONS_ADMIN");

        when(userRepository.findByUsername("secondary_admin")).thenReturn(Optional.of(sysAdmin));
        when(profileRepository.findByUsernameWithUser("secondary_admin")).thenReturn(Optional.of(secondaryProfile));

        assertThrows(AccessDeniedException.class,
                () -> systemAccessService.requirePrivilegedTier("secondary_admin", "SYSTEM_SECURITY_CONFIG_UPDATE"));
    }

    @Test
    @DisplayName("Should keep all restricted financial execution permissions segregated from System Admin")
    void restrictedFinancialPermissions_EnforcesSeparationOfDuties() {
        assertTrue(SystemAccessService.RESTRICTED_FINANCIAL_PERMISSIONS.contains("CASH_DEPOSIT"));
        assertTrue(SystemAccessService.RESTRICTED_FINANCIAL_PERMISSIONS.contains("CASH_WITHDRAWAL"));
        assertTrue(SystemAccessService.RESTRICTED_FINANCIAL_PERMISSIONS.contains("FUND_TRANSFER_INITIATE"));
        assertTrue(SystemAccessService.RESTRICTED_FINANCIAL_PERMISSIONS.contains("LOAN_FINAL_APPROVE"));
        assertTrue(SystemAccessService.RESTRICTED_FINANCIAL_PERMISSIONS.contains("BRANCH_TRANSACTION_REVERSE"));
    }
}
