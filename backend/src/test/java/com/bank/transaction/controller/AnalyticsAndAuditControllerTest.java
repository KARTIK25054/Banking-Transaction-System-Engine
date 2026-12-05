package com.bank.transaction.controller;

import com.bank.transaction.common.TestDataFactory;
import com.bank.transaction.config.SecurityConfig;
import com.bank.transaction.dto.FraudSummaryResponse;
import com.bank.transaction.dto.analytics.SystemOverviewAnalytics;
import com.bank.transaction.model.RoleName;
import com.bank.transaction.model.User;
import com.bank.transaction.repository.UserRepository;
import com.bank.transaction.security.CustomUserDetailsService;
import com.bank.transaction.security.JwtAuthenticationEntryPoint;
import com.bank.transaction.security.JwtTokenProvider;
import com.bank.transaction.service.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({AnalyticsController.class, AuditController.class, FraudController.class, NotificationController.class})
@Import({SecurityConfig.class, JwtAuthenticationEntryPoint.class})
@DisplayName("Analytics, Audit, Fraud & Notification Controllers WebMvcTest Suite")
class AnalyticsAndAuditControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private AnalyticsService analyticsService;
    @MockBean private TransactionAuditService auditService;
    @MockBean private FraudService fraudService;
    @MockBean private NotificationService notificationService;
    @MockBean private UserRepository userRepository;
    @MockBean private JwtTokenProvider tokenProvider;
    @MockBean private CustomUserDetailsService userDetailsService;
    @MockBean private SecurityEventService securityEventService;
    @MockBean private SystemSessionService systemSessionService;

    @Test
    @WithMockUser(username = "risk1", roles = "RISK_ANALYST")
    @DisplayName("Should grant RISK_ANALYST access to analytics overview, audit logs, and fraud summary")
    void riskAnalyst_AuthorizedModules_Return200() throws Exception {
        when(analyticsService.getSystemOverview()).thenReturn(new SystemOverviewAnalytics());
        when(auditService.getAllAudits(any())).thenReturn(new PageImpl<>(List.of()));
        when(fraudService.getFraudSummary()).thenReturn(new FraudSummaryResponse());

        mockMvc.perform(get("/api/analytics/overview")).andExpect(status().isOk());
        mockMvc.perform(get("/api/audit/all")).andExpect(status().isOk());
        mockMvc.perform(get("/api/fraud/summary")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "teller1", roles = "TELLER")
    @DisplayName("Should forbid TELLER from accessing audit trails or fraud summary")
    void teller_RestrictedModules_Return403() throws Exception {
        mockMvc.perform(get("/api/audit/all")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/fraud/summary")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "cust1", roles = "CUSTOMER")
    @DisplayName("Should allow any authenticated user to query own unread notification count")
    void notifications_AuthenticatedCustomer_ReturnsUnreadCount() throws Exception {
        User user = TestDataFactory.user(7L, "cust1", RoleName.CUSTOMER);
        when(userRepository.findByUsername("cust1")).thenReturn(Optional.of(user));
        when(notificationService.getUnreadCount(7L)).thenReturn(3L);

        mockMvc.perform(get("/api/notifications/unread-count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(3));
    }
}
