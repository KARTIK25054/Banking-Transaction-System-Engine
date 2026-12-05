package com.bank.transaction.service;

import com.bank.transaction.common.TestDataFactory;
import com.bank.transaction.dto.AuthResponse;
import com.bank.transaction.dto.LoginRequest;
import com.bank.transaction.dto.RegisterRequest;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.model.Role;
import com.bank.transaction.model.RoleName;
import com.bank.transaction.model.User;
import com.bank.transaction.repository.*;
import com.bank.transaction.security.JwtTokenProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuthenticationService Unit Tests")
class AuthenticationServiceTest {

    @Mock private AuthenticationManager authenticationManager;
    @Mock private UserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtTokenProvider tokenProvider;
    @Mock private AdaptiveMfaService adaptiveMfaService;
    @Mock private SecurityEventService securityEventService;
    @Mock private TellerProfileRepository tellerProfileRepository;
    @Mock private LoanOfficerProfileRepository loanOfficerProfileRepository;
    @Mock private BranchManagerProfileRepository branchManagerProfileRepository;
    @Mock private RiskAnalystProfileRepository riskAnalystProfileRepository;
    @Mock private SystemAdminProfileRepository systemAdminProfileRepository;
    @Mock private SystemSessionService systemSessionService;

    @InjectMocks
    private AuthServiceImpl authService;

    private User customerUser;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        customerUser = TestDataFactory.user(1L, "aarav_sharma", RoleName.CUSTOMER);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Should authenticate valid user, register active session, and return JWT tokens")
    void login_ValidCredentials_ReturnsTokensAndRegistersSession() {
        LoginRequest request = new LoginRequest("aarav_sharma", "Secret123!");
        Authentication auth = new UsernamePasswordAuthenticationToken(
                "aarav_sharma",
                "Secret123!",
                List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER"), new SimpleGrantedAuthority("ACCOUNT_READ"))
        );

        AuthResponse mfaClearResponse = new AuthResponse();
        mfaClearResponse.setMfaRequired(false);
        mfaClearResponse.setAccessToken("jwt-access-token");
        mfaClearResponse.setRefreshToken("jwt-refresh-token");
        mfaClearResponse.setDeviceId("DEV-1");
        mfaClearResponse.setExpiresInMs(900000L);

        when(userRepository.findByUsername("aarav_sharma")).thenReturn(Optional.of(customerUser));
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(adaptiveMfaService.evaluateLogin(eq(customerUser), anyList(), any())).thenReturn(mfaClearResponse);
        when(tokenProvider.getSessionIdFromToken("jwt-access-token")).thenReturn("SID-123");

        AuthResponse result = authService.login(request);

        assertFalse(result.isMfaRequired());
        assertEquals("jwt-access-token", result.getAccessToken());
        assertEquals(List.of("ACCOUNT_READ"), result.getPermissions());
        verify(systemSessionService).registerSession(eq("SID-123"), eq(customerUser), anyString(), anyString(), eq("DEV-1"), eq(900000L));
    }

    @Test
    @DisplayName("Should record failed login attempt when AuthenticationManager throws BadCredentialsException")
    void login_InvalidPassword_RecordsFailureAndRethrows() {
        LoginRequest request = new LoginRequest("aarav_sharma", "WrongPassword");
        when(userRepository.findByUsername("aarav_sharma")).thenReturn(Optional.of(customerUser));
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("Bad credentials"));

        assertThrows(BadCredentialsException.class, () -> authService.login(request));
        verify(adaptiveMfaService).recordFailedLogin(eq("aarav_sharma"), any());
        verifyNoInteractions(systemSessionService);
    }

    @Test
    @DisplayName("Should abort before password check when account is locked")
    void login_LockedAccount_DoesNotInvokeAuthenticationManager() {
        LoginRequest request = new LoginRequest("aarav_sharma", "Secret123!");
        when(userRepository.findByUsername("aarav_sharma")).thenReturn(Optional.of(customerUser));
        doThrow(new LockedException("Account locked")).when(adaptiveMfaService).assertNotLocked(customerUser);

        assertThrows(LockedException.class, () -> authService.login(request));
        verifyNoInteractions(authenticationManager, systemSessionService);
    }

    @Test
    @DisplayName("Should reject registration when username already exists")
    void register_DuplicateUsername_ThrowsInvalidTransactionException() {
        RegisterRequest request = new RegisterRequest("existing_user", "new@bank.test", "StrongPass123", "CUSTOMER");
        when(userRepository.existsByUsername("existing_user")).thenReturn(true);

        assertThrows(InvalidTransactionException.class, () -> authService.register(request));
        verify(userRepository, never()).save(any());
        verifyNoInteractions(customerRepository);
    }

    @Test
    @DisplayName("Should register CUSTOMER user with encoded password and auto-created Customer profile")
    void register_NewCustomer_CreatesUserAndCustomerRecord() {
        RegisterRequest request = new RegisterRequest("new_cust", "new_cust@bank.test", "StrongPass123", "CUSTOMER");
        Role customerRole = TestDataFactory.role(RoleName.CUSTOMER);

        when(userRepository.existsByUsername("new_cust")).thenReturn(false);
        when(userRepository.existsByEmail("new_cust@bank.test")).thenReturn(false);
        when(roleRepository.findByName(RoleName.CUSTOMER)).thenReturn(Optional.of(customerRole));
        when(passwordEncoder.encode("StrongPass123")).thenReturn("$2a$10$encoded");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(42L);
            return u;
        });
        when(customerRepository.existsByCustomerNumber(anyString())).thenReturn(false);
        when(tokenProvider.generateAccessToken(anyString(), anyList())).thenReturn("reg-access");
        when(tokenProvider.generateRefreshToken("new_cust")).thenReturn("reg-refresh");
        when(tokenProvider.getExpirationMs()).thenReturn(900000L);

        AuthResponse response = authService.register(request);

        assertEquals("new_cust", response.getUsername());
        assertEquals("reg-access", response.getAccessToken());
        verify(customerRepository).save(any());
    }
}
