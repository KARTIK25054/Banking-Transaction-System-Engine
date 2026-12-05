package com.bank.transaction.security;

import com.bank.transaction.service.SecurityEventService;
import com.bank.transaction.service.SystemSessionService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@DisplayName("JwtAuthenticationFilter Security Enforcement Tests")
class SecurityAuthorizationTest {

    private static final String BASE64_SECRET = Base64.getEncoder()
            .encodeToString("security-filter-test-secret-key-at-least-32-bytes".getBytes());

    private JwtTokenProvider tokenProvider;
    private CustomUserDetailsService userDetailsService;
    private SecurityEventService securityEventService;
    private SystemSessionService systemSessionService;
    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        tokenProvider = new JwtTokenProvider(BASE64_SECRET, 600_000L, 1_800_000L, 300_000L);
        userDetailsService = mock(CustomUserDetailsService.class);
        securityEventService = mock(SecurityEventService.class);
        systemSessionService = mock(SystemSessionService.class);
        filter = new JwtAuthenticationFilter(tokenProvider, userDetailsService, securityEventService, systemSessionService);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Should block MFA_PENDING token from accessing protected banking APIs and audit bypass attempt")
    void doFilter_MfaPendingTokenOnProtectedEndpoint_LeavesUnauthenticated() throws Exception {
        String pendingToken = tokenProvider.generateMfaPendingToken("cust_1", "CH-100");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/accounts");
        request.addHeader("Authorization", "Bearer " + pendingToken);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(securityEventService).recordEvent(
                isNull(), eq("cust_1"), eq("MFA_BYPASS_ATTEMPT"),
                eq("HIGH"), eq(75), any(), anyString(), any(), isNull(), eq("BLOCKED"), anyString()
        );
        verify(chain).doFilter(any(HttpServletRequest.class), any(HttpServletResponse.class));
    }

    @Test
    @DisplayName("Should allow MFA_PENDING token ONLY on MFA verification endpoint with ROLE_MFA_PENDING")
    void doFilter_MfaPendingTokenOnVerifyOtp_GrantsMfaPendingAuthority() throws Exception {
        String pendingToken = tokenProvider.generateMfaPendingToken("cust_1", "CH-100");
        UserDetails userDetails = User.withUsername("cust_1").password("pw").roles("CUSTOMER").build();
        when(userDetailsService.loadUserByUsername("cust_1")).thenReturn(userDetails);

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/mfa/verify-otp");
        request.addHeader("Authorization", "Bearer " + pendingToken);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        assertTrue(SecurityContextHolder.getContext().getAuthentication().getAuthorities()
                .stream().anyMatch(a -> "ROLE_MFA_PENDING".equals(a.getAuthority())));
    }

    @Test
    @DisplayName("Should deny FULL_ACCESS token if server-side session has been revoked")
    void doFilter_RevokedSessionToken_RejectsAuthentication() throws Exception {
        String fullToken = tokenProvider.generateAccessToken("teller_1", List.of("ROLE_TELLER"));
        String sid = tokenProvider.getSessionIdFromToken(fullToken);
        when(systemSessionService.isSessionRevoked(sid)).thenReturn(true);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/accounts");
        request.addHeader("Authorization", "Bearer " + fullToken);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }
}
