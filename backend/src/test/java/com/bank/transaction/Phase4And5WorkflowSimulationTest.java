package com.bank.transaction;

import com.bank.transaction.dto.loan.*;
import com.bank.transaction.dto.teller.*;
import com.bank.transaction.model.*;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.*;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Phases 4, 5 & 7: End-to-End Customer Transactions, Multi-Role Banking Workflows,
 * and PostgreSQL Database + Audit + Notification Outbox Verification inside `banking_rbac_test`.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("isolated")
class Phase4And5WorkflowSimulationTest {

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
    @Autowired private AuthenticationChallengeRepository challengeRepository;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private TransactionAuditRepository transactionAuditRepository;
    @Autowired private FailedTransactionRepository failedTransactionRepository;
    @Autowired private NotificationOutboxRepository outboxRepository;
    @Autowired private LoanRepository loanRepository;
    @Autowired private LoanRepaymentScheduleRepository scheduleRepository;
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
        // Reset exact deterministic starting balances for C2C simulation before each test run
        Account a = accountRepository.findByAccountNumber(IsolatedRbacFixtureSupport.ACC_A).orElseThrow();
        a.setBalance(new BigDecimal("50000.00"));
        a.setStatus(AccountStatus.ACTIVE);
        accountRepository.save(a);

        Account b = accountRepository.findByAccountNumber(IsolatedRbacFixtureSupport.ACC_B).orElseThrow();
        b.setBalance(new BigDecimal("20000.00"));
        b.setStatus(AccountStatus.ACTIVE);
        accountRepository.save(b);

        branchApprovalRequestRepository.findByApprovalRef(IsolatedRbacFixtureSupport.APPROVAL_SEED_REF).ifPresent(apr -> {
            apr.setStatus("PENDING");
            apr.setReviewedBy(null);
            apr.setDecisionReason(null);
            branchApprovalRequestRepository.save(apr);
        });
    }

    private MvcResult postTransferHandlingMfa(String jwt, String transactionId, String src, String dst, String amount) throws Exception {
        String basePayload = "{\"transactionId\":\"" + transactionId + "\",\"sourceAccountNumber\":\"" + src
                + "\",\"destinationAccountNumber\":\"" + dst + "\",\"amount\":" + amount + ",\"initiatedBy\":\"customer.a@banking.local\"}";
        MvcResult res = mockMvc.perform(post("/api/transactions/transfer")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(basePayload))
                .andReturn();
        if (res.getResponse().getStatus() == 428) {
            String challengeId = objectMapper.readTree(res.getResponse().getContentAsString()).at("/data/challengeId").asText();
            AuthenticationChallenge ch = challengeRepository.findByChallengeId(challengeId).orElseThrow();
            ch.setStatus(ChallengeStatus.VERIFIED);
            challengeRepository.save(ch);
            String verifiedPayload = "{\"transactionId\":\"" + transactionId + "\",\"sourceAccountNumber\":\"" + src
                    + "\",\"destinationAccountNumber\":\"" + dst + "\",\"amount\":" + amount
                    + ",\"initiatedBy\":\"customer.a@banking.local\",\"challengeId\":\"" + challengeId + "\"}";
            return mockMvc.perform(post("/api/transactions/transfer")
                            .header("Authorization", "Bearer " + jwt)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(verifiedPayload))
                    .andReturn();
        }
        return res;
    }

    @Test
    @DisplayName("Phase 4 & 7: Customer-to-Customer 7-Scenario Transaction Simulation + DB/Outbox/Audit Check")
    void testCustomerToCustomerTransactionSimulation() throws Exception {
        String custAJwt = IsolatedRbacFixtureSupport.loginJwt(authService, IsolatedRbacFixtureSupport.USER_CUST_A);
        long outboxBefore = outboxRepository.count();

        // 1. Transfer ₹5,000 from Customer A (₹50,000) -> Customer B (₹20,000)
        String txn1 = "SIM-C2C-1-" + System.currentTimeMillis();
        MvcResult res1 = postTransferHandlingMfa(custAJwt, txn1, "ACCTEST_A", "ACCTEST_B", "5000.00");
        assertEquals(201, res1.getResponse().getStatus());
        JsonNode d1 = objectMapper.readTree(res1.getResponse().getContentAsString()).path("data");
        assertEquals("SUCCESS", d1.path("status").asText());
        assertEquals(0, new BigDecimal("45000.00").compareTo(d1.path("sourceNewBalance").decimalValue()));
        assertEquals(0, new BigDecimal("25000.00").compareTo(d1.path("destinationNewBalance").decimalValue()));

        assertEquals(0, new BigDecimal("45000.00").compareTo(
                accountRepository.findByAccountNumber("ACCTEST_A").orElseThrow().getBalance()));
        assertEquals(0, new BigDecimal("25000.00").compareTo(
                accountRepository.findByAccountNumber("ACCTEST_B").orElseThrow().getBalance()));
        assertFalse(transactionAuditRepository.findByTransactionIdOrderByCreatedAtDesc(txn1).isEmpty());
        assertTrue(outboxRepository.count() >= outboxBefore + 2);

        // 2. Insufficient Balance: Transfer ₹100,000 -> exceeds AMFA high-value threshold (428) -> after verification, rejected (400 Insufficient Balance)
        String txn2 = "SIM-C2C-2-" + System.currentTimeMillis();
        MvcResult stepUpRes = mockMvc.perform(post("/api/transactions/transfer")
                        .header("Authorization", "Bearer " + custAJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionId\":\"" + txn2 + "\",\"sourceAccountNumber\":\"ACCTEST_A\","
                                + "\"destinationAccountNumber\":\"ACCTEST_B\",\"amount\":100000.00,\"initiatedBy\":\"customer.a@banking.local\"}"))
                .andExpect(status().isPreconditionRequired())
                .andReturn();
        String challengeId = objectMapper.readTree(stepUpRes.getResponse().getContentAsString())
                .at("/data/challengeId").asText();
        AuthenticationChallenge ch = challengeRepository.findByChallengeId(challengeId).orElseThrow();
        ch.setStatus(ChallengeStatus.VERIFIED);
        challengeRepository.save(ch);

        mockMvc.perform(post("/api/transactions/transfer")
                        .header("Authorization", "Bearer " + custAJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionId\":\"" + txn2 + "\",\"sourceAccountNumber\":\"ACCTEST_A\","
                                + "\"destinationAccountNumber\":\"ACCTEST_B\",\"amount\":100000.00,"
                                + "\"initiatedBy\":\"customer.a@banking.local\",\"challengeId\":\"" + challengeId + "\"}"))
                .andExpect(status().isBadRequest());

        assertEquals(0, new BigDecimal("45000.00").compareTo(
                accountRepository.findByAccountNumber("ACCTEST_A").orElseThrow().getBalance()));
        assertTrue(failedTransactionRepository.findByTransactionId(txn2).isPresent());

        // 3. Duplicate Idempotent Transaction: same transactionId submitted twice
        String txn3 = "SIM-C2C-IDEMP-" + System.currentTimeMillis();
        MvcResult r3a = postTransferHandlingMfa(custAJwt, txn3, "ACCTEST_A", "ACCTEST_B", "1000.00");
        assertEquals(201, r3a.getResponse().getStatus());
        MvcResult r3b = postTransferHandlingMfa(custAJwt, txn3, "ACCTEST_A", "ACCTEST_B", "1000.00");
        assertEquals(201, r3b.getResponse().getStatus());
        assertEquals(txn3, objectMapper.readTree(r3b.getResponse().getContentAsString()).at("/data/transactionId").asText());

        assertEquals(0, new BigDecimal("44000.00").compareTo(
                accountRepository.findByAccountNumber("ACCTEST_A").orElseThrow().getBalance()));
        assertEquals(0, new BigDecimal("26000.00").compareTo(
                accountRepository.findByAccountNumber("ACCTEST_B").orElseThrow().getBalance()));

        // 4. Invalid Beneficiary Account
        MvcResult res4 = postTransferHandlingMfa(custAJwt, "SIM-C2C-4-" + System.currentTimeMillis(), "ACCTEST_A", "ACC_INVALID_999", "500.00");
        assertEquals(404, res4.getResponse().getStatus());

        // 5. Frozen Account transfer attempt
        MvcResult res5 = postTransferHandlingMfa(custAJwt, "SIM-C2C-5-" + System.currentTimeMillis(), "ACCTEST_FRZ", "ACCTEST_B", "500.00");
        assertTrue(res5.getResponse().getStatus() >= 400 && res5.getResponse().getStatus() < 500);
        assertEquals(0, new BigDecimal("10000.00").compareTo(
                accountRepository.findByAccountNumber("ACCTEST_FRZ").orElseThrow().getBalance()));

        // 6. Closed / Inactive Account transfer attempt
        MvcResult res6 = postTransferHandlingMfa(custAJwt, "SIM-C2C-6-" + System.currentTimeMillis(), "ACCTEST_CLS", "ACCTEST_B", "500.00");
        assertTrue(res6.getResponse().getStatus() >= 400 && res6.getResponse().getStatus() < 500);
        assertEquals(0, new BigDecimal("10000.00").compareTo(
                accountRepository.findByAccountNumber("ACCTEST_CLS").orElseThrow().getBalance()));

        // 7. Concurrent Transfers: 8 parallel threads each transferring ₹500 (total ₹4,000)
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch latch = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        long baseTs = System.currentTimeMillis();
        for (int i = 0; i < 8; i++) {
            final int idx = i;
            futures.add(pool.submit(() -> {
                latch.await();
                return postTransferHandlingMfa(custAJwt, "SIM-CONC-" + baseTs + "-" + idx, "ACCTEST_A", "ACCTEST_B", "500.00")
                        .getResponse().getStatus();
            }));
        }
        latch.countDown();
        int successCount = 0;
        for (Future<Integer> f : futures) {
            if (f.get() == 201) successCount++;
        }
        pool.shutdown();
        assertEquals(8, successCount);
        assertEquals(0, new BigDecimal("40000.00").compareTo(
                accountRepository.findByAccountNumber("ACCTEST_A").orElseThrow().getBalance()));
        assertEquals(0, new BigDecimal("30000.00").compareTo(
                accountRepository.findByAccountNumber("ACCTEST_B").orElseThrow().getBalance()));
    }

    @Test
    @DisplayName("Phase 5 & 7: Teller Cash Ops, Loan Officer Lifecycle, Branch Manager Approvals, Risk Analyst Case, & SysAdmin")
    void testStaffRoleEndToEndWorkflowsAndDbVerification() throws Exception {
        String tellerJwt = IsolatedRbacFixtureSupport.loginJwt(authService, IsolatedRbacFixtureSupport.USER_TELLER_A);
        String loanJwt = IsolatedRbacFixtureSupport.loginJwt(authService, IsolatedRbacFixtureSupport.USER_LOAN_A);
        String managerAJwt = IsolatedRbacFixtureSupport.loginJwt(authService, IsolatedRbacFixtureSupport.USER_MANAGER_A);
        String riskAJwt = IsolatedRbacFixtureSupport.loginJwt(authService, IsolatedRbacFixtureSupport.USER_RISK_A);
        String hqAdminJwt = IsolatedRbacFixtureSupport.loginJwt(authService, IsolatedRbacFixtureSupport.USER_HQ_ADMIN);

        // --- A. Bank Teller: Cash Deposit ₹2,000 + Cash Withdrawal ₹1,000 + Drawer + Cheque + Complaint ---
        TellerCashOperationRequest dep = new TellerCashOperationRequest();
        dep.setAccountNumber("ACCTEST_A");
        dep.setAmount(new BigDecimal("2000.00"));
        dep.setDepositType("CASH_COUNTER");
        dep.setDepositorName("Test CustomerA");
        dep.setRemarks("Phase 5 cash deposit");
        mockMvc.perform(post("/api/teller/cash/deposit")
                        .header("Authorization", "Bearer " + tellerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dep)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("SUCCESS"));

        TellerCashOperationRequest wdr = new TellerCashOperationRequest();
        wdr.setAccountNumber("ACCTEST_A");
        wdr.setAmount(new BigDecimal("1000.00"));
        wdr.setCustomerVerified(true);
        wdr.setRemarks("Phase 5 cash withdrawal");
        mockMvc.perform(post("/api/teller/cash/withdrawal")
                        .header("Authorization", "Bearer " + tellerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(wdr)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("SUCCESS"));

        assertEquals(0, new BigDecimal("51000.00").compareTo(
                accountRepository.findByAccountNumber("ACCTEST_A").orElseThrow().getBalance()));

        // Teller registers real cheque -> Teller blocked from clearing (403) -> Manager clears cleanly
        ChequeRequest chqReq = new ChequeRequest();
        chqReq.setChequeNumber("CHQ-SIM-" + (System.currentTimeMillis() % 100000));
        chqReq.setAccountNumber("ACCTEST_A");
        chqReq.setIssuingBankName("HDFC Bank");
        chqReq.setChequeDate(LocalDate.now());
        chqReq.setAmount(new BigDecimal("1500.00"));
        MvcResult chqCreate = mockMvc.perform(post("/api/teller/cheques")
                        .header("Authorization", "Bearer " + tellerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(chqReq)))
                .andExpect(status().isCreated())
                .andReturn();
        String chequeRef = objectMapper.readTree(chqCreate.getResponse().getContentAsString()).at("/data/chequeRef").asText();

        mockMvc.perform(post("/api/teller/cheques/" + chequeRef + "/status")
                        .header("Authorization", "Bearer " + tellerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CLEARED\",\"remarks\":\"Attempt by teller\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/teller/cheques/" + chequeRef + "/status")
                        .header("Authorization", "Bearer " + managerAJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CLEARED\",\"remarks\":\"Manager cleared\"}"))
                .andExpect(status().isOk());

        // Teller logs complaint & service request
        ComplaintCreateRequest cmpDto = new ComplaintCreateRequest();
        cmpDto.setCustomerNumber(IsolatedRbacFixtureSupport.CUST_NUM_A);
        cmpDto.setAccountNumber("ACCTEST_A");
        cmpDto.setCategory("FAILED_TRANSFER");
        cmpDto.setSubject("ATM Receipt Dispute");
        cmpDto.setDescription("Phase 5 ATM receipt issue");
        cmpDto.setPriority("MEDIUM");
        mockMvc.perform(post("/api/teller/complaints")
                        .header("Authorization", "Bearer " + tellerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cmpDto)))
                .andExpect(status().isCreated());

        ServiceRequestCreateDto srDto = new ServiceRequestCreateDto();
        srDto.setCustomerNumber(IsolatedRbacFixtureSupport.CUST_NUM_A);
        srDto.setAccountNumber("ACCTEST_A");
        srDto.setRequestType("NOMINEE_UPDATE");
        srDto.setDescription("Phase 5 statement and nominee update request");
        mockMvc.perform(post("/api/teller/service-requests")
                        .header("Authorization", "Bearer " + tellerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(srDto)))
                .andExpect(status().isCreated());

        // Account A now at 51000 + 1500 cheque cleared = 52500
        assertEquals(0, new BigDecimal("52500.00").compareTo(
                accountRepository.findByAccountNumber("ACCTEST_A").orElseThrow().getBalance()));

        // --- B. Loan Officer + Manager Maker-Checker Lifecycle ---
        LoanApplicationSummaryDto.CreateRequest loanReq = new LoanApplicationSummaryDto.CreateRequest();
        loanReq.setCustomerNumber(IsolatedRbacFixtureSupport.CUST_NUM_A);
        loanReq.setAccountNumber("ACCTEST_A");
        loanReq.setLoanCategory("PERSONAL");
        loanReq.setRequestedAmount(new BigDecimal("100000.00"));
        loanReq.setTenureMonths(12);
        loanReq.setEmploymentType("SALARIED");
        loanReq.setMonthlyIncome(new BigDecimal("85000.00"));
        loanReq.setLoanPurpose("Phase 5 Personal Loan Simulation");

        MvcResult loanCreateRes = mockMvc.perform(post("/api/loan-officer/applications")
                        .header("Authorization", "Bearer " + loanJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loanReq)))
                .andExpect(status().isCreated())
                .andReturn();
        String newLoanId = objectMapper.readTree(loanCreateRes.getResponse().getContentAsString())
                .at("/data/loanId").asText();

        // Upload & verify doc
        MockMultipartFile docFile = new MockMultipartFile("file", "income.pdf", "application/pdf", "Salary Slip".getBytes());
        MvcResult docRes = mockMvc.perform(multipart("/api/loan-officer/applications/" + newLoanId + "/documents")
                        .file(docFile)
                        .param("documentType", "INCOME_PROOF")
                        .header("Authorization", "Bearer " + loanJwt))
                .andExpect(status().isCreated())
                .andReturn();
        String docId = objectMapper.readTree(docRes.getResponse().getContentAsString()).at("/data/documentId").asText();

        LoanDocumentDto.VerifyDecisionRequest docVer = new LoanDocumentDto.VerifyDecisionRequest();
        docVer.setStatus("VERIFIED");
        docVer.setRemarks("Verified Phase 5 doc");
        mockMvc.perform(post("/api/loan-officer/documents/" + docId + "/verify")
                        .header("Authorization", "Bearer " + loanJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(docVer)))
                .andExpect(status().isOk());

        // Recommend approval -> Loan Officer blocked from final decision (403) -> Manager approves -> Disbursement
        LoanApprovalDto.RecommendRequest rec = new LoanApprovalDto.RecommendRequest();
        rec.setRecommendedAction("APPROVE");
        rec.setRecommendedAmount(new BigDecimal("100000.00"));
        rec.setRecommendedInterestRate(new BigDecimal("10.50"));
        rec.setRecommendedTermMonths(12);
        rec.setOfficerRemarks("Eligible borrower");

        MvcResult recRes = mockMvc.perform(post("/api/loan-officer/applications/" + newLoanId + "/recommend")
                        .header("Authorization", "Bearer " + loanJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rec)))
                .andExpect(status().isCreated())
                .andReturn();
        String loanApprovalId = objectMapper.readTree(recRes.getResponse().getContentAsString()).at("/data/approvalId").asText();

        LoanApprovalDto.DecisionRequest dec = new LoanApprovalDto.DecisionRequest();
        dec.setDecision("APPROVED");
        dec.setDecisionRemarks("Approved within branch authority");
        mockMvc.perform(post("/api/loan-officer/approvals/" + loanApprovalId + "/decision")
                        .header("Authorization", "Bearer " + loanJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dec)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/loan-officer/approvals/" + loanApprovalId + "/decision")
                        .header("Authorization", "Bearer " + managerAJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dec)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        LoanDisbursementDto.InitiateRequest initDisb = new LoanDisbursementDto.InitiateRequest();
        initDisb.setConditionsVerified(true);
        initDisb.setBeneficiaryVerified(true);
        initDisb.setRemarks("All terms met");
        MvcResult disbInit = mockMvc.perform(post("/api/loan-officer/applications/" + newLoanId + "/disbursement-initiate")
                        .header("Authorization", "Bearer " + loanJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(initDisb)))
                .andExpect(status().isCreated())
                .andReturn();
        String disbId = objectMapper.readTree(disbInit.getResponse().getContentAsString()).at("/data/disbursementId").asText();

        mockMvc.perform(post("/api/loan-officer/disbursements/" + disbId + "/authorize")
                        .header("Authorization", "Bearer " + hqAdminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approved\":true,\"remarks\":\"Authorized disbursement\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISBURSED"));

        assertEquals(0, new BigDecimal("152500.00").compareTo(
                accountRepository.findByAccountNumber("ACCTEST_A").orElseThrow().getBalance()));

        Loan disbursedLoan = loanRepository.findByLoanId(newLoanId).orElseThrow();
        assertEquals(12, scheduleRepository.findByLoanIdOrderByInstallmentNumberAsc(disbursedLoan.getId()).size());

        // Repay 1st EMI installment via Customer A and verify account balance & loan outstanding decrease
        String custAJwt = IsolatedRbacFixtureSupport.loginJwt(authService, IsolatedRbacFixtureSupport.USER_CUST_A);
        mockMvc.perform(post("/api/loans/" + newLoanId + "/repay")
                        .header("Authorization", "Bearer " + custAJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":9000.00,\"sourceAccountNumber\":\"ACCTEST_A\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISBURSED"));
        assertEquals(0, new BigDecimal("143500.00").compareTo(
                accountRepository.findByAccountNumber("ACCTEST_A").orElseThrow().getBalance()));

        // --- C. Branch Manager Approval + Duplicate Approval Prevention ---
        mockMvc.perform(post("/api/branch-manager/approvals/BRANCH/" + IsolatedRbacFixtureSupport.APPROVAL_SEED_REF + "/decision")
                        .header("Authorization", "Bearer " + managerAJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVED\",\"reason\":\"Verified KYC checklist\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/branch-manager/approvals/BRANCH/" + IsolatedRbacFixtureSupport.APPROVAL_SEED_REF + "/decision")
                        .header("Authorization", "Bearer " + managerAJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVED\",\"reason\":\"Duplicate attempt\"}"))
                .andExpect(status().isBadRequest());

        // --- D. Risk Analyst Case + Restriction Proposal + Denied Direct Freeze ---
        mockMvc.perform(post("/api/accounts/ACCTEST_A/freeze")
                        .header("Authorization", "Bearer " + riskAJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Direct bypass attempt\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/risk-analyst/customers/" + IsolatedRbacFixtureSupport.CUST_NUM_A + "/assess")
                        .header("Authorization", "Bearer " + riskAJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Routine Phase 5 risk check\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.customerNumber").value(IsolatedRbacFixtureSupport.CUST_NUM_A));

        mockMvc.perform(post("/api/risk-analyst/cases")
                        .header("Authorization", "Bearer " + riskAJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Phase 5 Case\",\"category\":\"VELOCITY\",\"severity\":\"HIGH\",\"customerNumber\":\""
                                + IsolatedRbacFixtureSupport.CUST_NUM_A + "\",\"accountNumber\":\"ACCTEST_A\",\"summary\":\"Velocity spike check\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("NEW"));

        // --- E. System Administrator Tech Operations + Immutable Audit Export ---
        String sysAdminJwt = IsolatedRbacFixtureSupport.loginJwt(authService, IsolatedRbacFixtureSupport.USER_SYSADMIN);
        mockMvc.perform(get("/api/system-admin/dashboard").header("Authorization", "Bearer " + sysAdminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.healthOverview.backendApi").value("Operational"));
        mockMvc.perform(get("/api/system-admin/roles/matrix").header("Authorization", "Bearer " + sysAdminJwt))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/system-admin/audit-logs/export").header("Authorization", "Bearer " + sysAdminJwt))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"));
    }
}
