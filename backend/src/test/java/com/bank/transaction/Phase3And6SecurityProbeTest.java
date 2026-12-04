package com.bank.transaction;

import com.bank.transaction.dto.LoginRequest;
import com.bank.transaction.repository.*;
import com.bank.transaction.service.AuthService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Phases 3 & 6: Isolated RBAC Verification & Security Vulnerability Probes.
 * Uses dedicated banking_rbac_test PostgreSQL instance via `@ActiveProfiles("isolated")`.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("isolated")
class Phase3And6SecurityProbeTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AuthService authService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private BranchRepository branchRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private SystemAdminProfileRepository systemAdminProfileRepository;
    @Autowired private BranchManagerProfileRepository branchManagerProfileRepository;
    @Autowired private RiskAnalystProfileRepository riskAnalystProfileRepository;
    @Autowired private LoanOfficerProfileRepository loanOfficerProfileRepository;
    @Autowired private TellerProfileRepository tellerProfileRepository;
    @Autowired private TellerDrawerRepository tellerDrawerRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private AccountRepository accountRepository;
    @Autowired private AccountTransactionLimitRepository limitRepository;
    @Autowired private LoanRepository loanRepository;
    @Autowired private BranchApprovalRequestRepository branchApprovalRequestRepository;
    @Autowired private RiskAssessmentRepository riskAssessmentRepository;
    @Autowired private FraudAlertRepository fraudAlertRepository;

    @BeforeEach
    void initIsolatedData() {
        IsolatedRbacFixtureSupport.seedAll(
                branchRepository, roleRepository, userRepository, passwordEncoder,
                systemAdminProfileRepository, branchManagerProfileRepository, riskAnalystProfileRepository,
                loanOfficerProfileRepository, tellerProfileRepository, tellerDrawerRepository,
                customerRepository, accountRepository, limitRepository, loanRepository,
                branchApprovalRequestRepository, riskAssessmentRepository, fraudAlertRepository
        );
    }

    @Test
    @DisplayName("Phase 3: Verify login for all implemented roles, FRAUD_ANALYST absence, and strict vertical endpoint isolation")
    void testAllRolesLoginAndVerticalIsolation() throws Exception {
        // FRAUD_ANALYST is NOT IMPLEMENTED as a separate role
        assertTrue(roleRepository.findByName("FRAUD_ANALYST").isEmpty());

        String sysAdminJwt = IsolatedRbacFixtureSupport.loginJwt(authService, IsolatedRbacFixtureSupport.USER_SYSADMIN);
        String managerAJwt = IsolatedRbacFixtureSupport.loginJwt(authService, IsolatedRbacFixtureSupport.USER_MANAGER_A);
        String riskAJwt = IsolatedRbacFixtureSupport.loginJwt(authService, IsolatedRbacFixtureSupport.USER_RISK_A);
        String loanAJwt = IsolatedRbacFixtureSupport.loginJwt(authService, IsolatedRbacFixtureSupport.USER_LOAN_A);
        String tellerAJwt = IsolatedRbacFixtureSupport.loginJwt(authService, IsolatedRbacFixtureSupport.USER_TELLER_A);
        String auditorJwt = IsolatedRbacFixtureSupport.loginJwt(authService, IsolatedRbacFixtureSupport.USER_AUDITOR);
        String custAJwt = IsolatedRbacFixtureSupport.loginJwt(authService, IsolatedRbacFixtureSupport.USER_CUST_A);

        // Correct dashboards respond 200 for authorized roles
        mockMvc.perform(get("/api/system-admin/dashboard").header("Authorization", "Bearer " + sysAdminJwt)).andExpect(status().isOk());
        mockMvc.perform(get("/api/branch-manager/dashboard").header("Authorization", "Bearer " + managerAJwt)).andExpect(status().isOk());
        mockMvc.perform(get("/api/risk-analyst/dashboard").header("Authorization", "Bearer " + riskAJwt)).andExpect(status().isOk());
        mockMvc.perform(get("/api/loan-officer/dashboard").header("Authorization", "Bearer " + loanAJwt)).andExpect(status().isOk());
        mockMvc.perform(get("/api/teller/dashboard").header("Authorization", "Bearer " + tellerAJwt)).andExpect(status().isOk());
        mockMvc.perform(get("/api/loans/my").header("Authorization", "Bearer " + custAJwt)).andExpect(status().isOk());

        // Vertical separation checks
        mockMvc.perform(get("/api/system-admin/dashboard").header("Authorization", "Bearer " + managerAJwt)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/system-admin/dashboard").header("Authorization", "Bearer " + auditorJwt)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/system-admin/dashboard").header("Authorization", "Bearer " + tellerAJwt)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/system-admin/dashboard").header("Authorization", "Bearer " + custAJwt)).andExpect(status().isForbidden());

        // SYSTEM_ADMIN denied on financial/operational endpoints
        mockMvc.perform(post("/api/transactions/deposit")
                        .header("Authorization", "Bearer " + sysAdminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountNumber\":\"ACCTEST_A\",\"amount\":500}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/accounts/ACCTEST_A/freeze")
                        .header("Authorization", "Bearer " + sysAdminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Tech admin freeze test\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/teller/dashboard").header("Authorization", "Bearer " + sysAdminJwt)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/branch-manager/dashboard").header("Authorization", "Bearer " + sysAdminJwt)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/loans").header("Authorization", "Bearer " + sysAdminJwt)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/fraud/alerts").header("Authorization", "Bearer " + sysAdminJwt)).andExpect(status().isForbidden());

        // Branch isolation: Branch A manager, risk analyst, loan officer, teller CANNOT touch Branch B resources
        mockMvc.perform(get("/api/branch-manager/accounts/ACCTEST_BR2").header("Authorization", "Bearer " + managerAJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/teller/accounts/ACCTEST_BR2").header("Authorization", "Bearer " + tellerAJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/loan-officer/customers/CUST_TBR2").header("Authorization", "Bearer " + loanAJwt))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Phase 6: Security & IDOR Probes — Customer A MUST NOT access or transact on Customer B's data or accounts")
    void testCustomerIsolationAndIdorProbes() throws Exception {
        String custAJwt = IsolatedRbacFixtureSupport.loginJwt(authService, IsolatedRbacFixtureSupport.USER_CUST_A);

        // Probe 1: Reading Customer B's account balance & limits via /api/accounts/{acc}
        mockMvc.perform(get("/api/accounts/" + IsolatedRbacFixtureSupport.ACC_B)
                        .header("Authorization", "Bearer " + custAJwt))
                .andExpect(status().isForbidden());

        // Probe 2: Reading Customer B's profile & account list via /api/customers/{custNum}
        mockMvc.perform(get("/api/customers/" + IsolatedRbacFixtureSupport.CUST_NUM_B)
                        .header("Authorization", "Bearer " + custAJwt))
                .andExpect(status().isForbidden());

        // Probe 3: Reading Customer B's transaction ledger via /api/transactions/account/{acc}
        mockMvc.perform(get("/api/transactions/account/" + IsolatedRbacFixtureSupport.ACC_B)
                        .header("Authorization", "Bearer " + custAJwt))
                .andExpect(status().isForbidden());

        // Probe 4: Transferring money OUT OF Customer B's account while authenticated as Customer A
        mockMvc.perform(post("/api/transactions/transfer")
                        .header("Authorization", "Bearer " + custAJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionId\":\"IDOR_XFER_PROBE\",\"sourceAccountNumber\":\""
                                + IsolatedRbacFixtureSupport.ACC_B + "\",\"destinationAccountNumber\":\""
                                + IsolatedRbacFixtureSupport.ACC_A + "\",\"amount\":100.00,\"initiatedBy\":\"customer.a@banking.local\"}"))
                .andExpect(status().isForbidden());

        // Probe 5: Viewing Customer A's own loan as Customer B
        String custBJwt = IsolatedRbacFixtureSupport.loginJwt(authService, IsolatedRbacFixtureSupport.USER_CUST_B);
        mockMvc.perform(get("/api/loans/" + IsolatedRbacFixtureSupport.LOAN_SEED_ID)
                        .header("Authorization", "Bearer " + custBJwt))
                .andExpect(status().isForbidden());
    }
}
