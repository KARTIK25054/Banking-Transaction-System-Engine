package com.bank.transaction;

import com.bank.transaction.dto.AuthResponse;
import com.bank.transaction.dto.LoginRequest;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.*;
import com.bank.transaction.service.AdaptiveMfaService;
import com.bank.transaction.service.AuthService;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * Shared isolated test data factory running exclusively against the dedicated
 * banking_rbac_test PostgreSQL container (`@ActiveProfiles("isolated")`).
 * Uses dynamically generated test credentials (zero hardcoded production passwords).
 */
public class IsolatedRbacFixtureSupport {

    public static final String TEST_PASS = "RbacT3st#" + UUID.randomUUID().toString().substring(0, 8);

    public static final String USER_SYSADMIN = "admin.test@banking.local";
    public static final String USER_HQ_ADMIN = "hq.admin.test@banking.local";
    public static final String USER_MANAGER_A = "manager.test@banking.local";
    public static final String USER_MANAGER_B = "manager.b.test@banking.local";
    public static final String USER_RISK_A = "risk.test@banking.local";
    public static final String USER_LOAN_A = "loan.test@banking.local";
    public static final String USER_TELLER_A = "teller.test@banking.local";
    public static final String USER_AUDITOR = "auditor.test@banking.local";
    public static final String USER_CUST_A = "customer.a@banking.local";
    public static final String USER_CUST_B = "customer.b@banking.local";
    public static final String USER_CUST_BR2 = "customer.br2@banking.local";

    public static final String BR_A = "BRT01";
    public static final String BR_B = "BRT02";

    public static final String ACC_A = "ACCTEST_A";
    public static final String ACC_B = "ACCTEST_B";
    public static final String ACC_FROZEN = "ACCTEST_FRZ";
    public static final String ACC_CLOSED = "ACCTEST_CLS";
    public static final String ACC_BR2 = "ACCTEST_BR2";

    public static final String CUST_NUM_A = "CUST_TA";
    public static final String CUST_NUM_B = "CUST_TB";
    public static final String CUST_NUM_BR2 = "CUST_TBR2";

    public static final String DRAWER_A = "DRW-BRT01-01";
    public static final String LOAN_SEED_ID = "LN_TEST_SEED1";
    public static final String APPROVAL_SEED_REF = "APR-TEST-SEED1";

    public static String seedAll(
            BranchRepository branchRepository,
            RoleRepository roleRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            SystemAdminProfileRepository systemAdminProfileRepository,
            BranchManagerProfileRepository branchManagerProfileRepository,
            RiskAnalystProfileRepository riskAnalystProfileRepository,
            LoanOfficerProfileRepository loanOfficerProfileRepository,
            TellerProfileRepository tellerProfileRepository,
            TellerDrawerRepository tellerDrawerRepository,
            CustomerRepository customerRepository,
            AccountRepository accountRepository,
            AccountTransactionLimitRepository limitRepository,
            LoanRepository loanRepository,
            BranchApprovalRequestRepository branchApprovalRequestRepository,
            RiskAssessmentRepository riskAssessmentRepository,
            FraudAlertRepository fraudAlertRepository
    ) {
        Branch branchA = ensureBranch(branchRepository, BR_A, "Isolated Test Branch Alpha", "Hyderabad", "APXT0001001");
        Branch branchB = ensureBranch(branchRepository, BR_B, "Isolated Test Branch Beta", "Bengaluru", "APXT0002001");

        User sysAdminUser = ensureUser(userRepository, roleRepository, passwordEncoder, USER_SYSADMIN, RoleName.SYSTEM_ADMIN);
        if (systemAdminProfileRepository.findByUserId(sysAdminUser.getId()).isEmpty()) {
            SystemAdminProfile sap = new SystemAdminProfile();
            sap.setUser(sysAdminUser);
            sap.setEmployeeId("EMP_T_SA1");
            sap.setAdminId("SYSADM_T1");
            sap.setAdminTier("PRIMARY_SYSTEM_ADMIN");
            sap.setPrimaryAdmin(true);
            sap.setDepartment("Isolated Tech Security");
            systemAdminProfileRepository.save(sap);
        }

        ensureUser(userRepository, roleRepository, passwordEncoder, USER_HQ_ADMIN, RoleName.ADMIN);
        ensureUser(userRepository, roleRepository, passwordEncoder, USER_AUDITOR, RoleName.AUDITOR);

        User mgrAUser = ensureUser(userRepository, roleRepository, passwordEncoder, USER_MANAGER_A, RoleName.BRANCH_MANAGER);
        if (branchManagerProfileRepository.findByUsernameWithDetails(USER_MANAGER_A).isEmpty()) {
            BranchManagerProfile bmp = new BranchManagerProfile();
            bmp.setUser(mgrAUser);
            bmp.setEmployeeId("EMP_T_BM1");
            bmp.setManagerId("BM_T_01");
            bmp.setBranch(branchA);
            bmp.setDelegatedTxnLimit(new BigDecimal("500000.00"));
            bmp.setDelegatedLoanLimit(new BigDecimal("500000.00"));
            branchManagerProfileRepository.save(bmp);
        }

        User mgrBUser = ensureUser(userRepository, roleRepository, passwordEncoder, USER_MANAGER_B, RoleName.BRANCH_MANAGER);
        if (branchManagerProfileRepository.findByUsernameWithDetails(USER_MANAGER_B).isEmpty()) {
            BranchManagerProfile bmp = new BranchManagerProfile();
            bmp.setUser(mgrBUser);
            bmp.setEmployeeId("EMP_T_BM2");
            bmp.setManagerId("BM_T_02");
            bmp.setBranch(branchB);
            bmp.setDelegatedTxnLimit(new BigDecimal("500000.00"));
            bmp.setDelegatedLoanLimit(new BigDecimal("500000.00"));
            branchManagerProfileRepository.save(bmp);
        }

        User riskAUser = ensureUser(userRepository, roleRepository, passwordEncoder, USER_RISK_A, RoleName.RISK_ANALYST);
        if (riskAnalystProfileRepository.findByUsernameWithDetails(USER_RISK_A).isEmpty()) {
            RiskAnalystProfile rap = new RiskAnalystProfile();
            rap.setUser(riskAUser);
            rap.setEmployeeId("EMP_T_RA1");
            rap.setAnalystId("RA_T_01");
            rap.setBranch(branchA);
            rap.setCrossBranchScope(false);
            riskAnalystProfileRepository.save(rap);
        }

        User loanAUser = ensureUser(userRepository, roleRepository, passwordEncoder, USER_LOAN_A, RoleName.LOAN_OFFICER);
        if (loanOfficerProfileRepository.findByUsernameWithDetails(USER_LOAN_A).isEmpty()) {
            LoanOfficerProfile lop = new LoanOfficerProfile();
            lop.setUser(loanAUser);
            lop.setEmployeeId("EMP_T_LO1");
            lop.setOfficerId("LO_T_01");
            lop.setBranch(branchA);
            lop.setDelegatedApprovalLimit(new BigDecimal("500000.00"));
            loanOfficerProfileRepository.save(lop);
        }

        User tellerAUser = ensureUser(userRepository, roleRepository, passwordEncoder, USER_TELLER_A, RoleName.TELLER);
        TellerProfile tpA = tellerProfileRepository.findByUserId(tellerAUser.getId()).orElseGet(() -> {
            TellerProfile tp = new TellerProfile();
            tp.setUser(tellerAUser);
            tp.setEmployeeId("EMP_T_TL1");
            tp.setTellerId("TL_T_01");
            tp.setBranch(branchA);
            tp.setDrawerCode(DRAWER_A);
            tp.setMaxCashLimit(new BigDecimal("200000.00"));
            return tellerProfileRepository.save(tp);
        });
        if (tellerDrawerRepository.findByTellerProfileIdAndBusinessDate(tpA.getId(), LocalDate.now()).isEmpty()) {
            TellerDrawer drw = new TellerDrawer();
            drw.setTellerProfile(tpA);
            drw.setBranch(branchA);
            drw.setDrawerCode(DRAWER_A);
            drw.setBusinessDate(LocalDate.now());
            drw.setOpeningBalance(new BigDecimal("50000.00"));
            drw.setCurrentBalance(new BigDecimal("50000.00"));
            drw.setStatus("OPEN");
            tellerDrawerRepository.save(drw);
        }

        User custAUser = ensureUser(userRepository, roleRepository, passwordEncoder, USER_CUST_A, RoleName.CUSTOMER);
        User custBUser = ensureUser(userRepository, roleRepository, passwordEncoder, USER_CUST_B, RoleName.CUSTOMER);
        User custBr2User = ensureUser(userRepository, roleRepository, passwordEncoder, USER_CUST_BR2, RoleName.CUSTOMER);

        Customer custA = ensureCustomer(customerRepository, custAUser, CUST_NUM_A, "Test", "CustomerA", USER_CUST_A, "+91 9000000001", branchA);
        Customer custB = ensureCustomer(customerRepository, custBUser, CUST_NUM_B, "Test", "CustomerB", USER_CUST_B, "+91 9000000002", branchA);
        Customer custBr2 = ensureCustomer(customerRepository, custBr2User, CUST_NUM_BR2, "Test", "CustomerBr2", USER_CUST_BR2, "+91 9000000003", branchB);

        Account accA = ensureAccount(accountRepository, limitRepository, ACC_A, custA, branchA, new BigDecimal("50000.00"), AccountStatus.ACTIVE);
        ensureAccount(accountRepository, limitRepository, ACC_B, custB, branchA, new BigDecimal("20000.00"), AccountStatus.ACTIVE);
        ensureAccount(accountRepository, limitRepository, ACC_FROZEN, custA, branchA, new BigDecimal("10000.00"), AccountStatus.FROZEN);
        ensureAccount(accountRepository, limitRepository, ACC_CLOSED, custA, branchA, new BigDecimal("10000.00"), AccountStatus.CLOSED);
        ensureAccount(accountRepository, limitRepository, ACC_BR2, custBr2, branchB, new BigDecimal("30000.00"), AccountStatus.ACTIVE);

        if (loanRepository.findByLoanId(LOAN_SEED_ID).isEmpty()) {
            Loan seedLoan = new Loan();
            seedLoan.setLoanId(LOAN_SEED_ID);
            seedLoan.setCustomer(custA);
            seedLoan.setAccount(accA);
            seedLoan.setBranch(branchA);
            seedLoan.setLoanCategory("PERSONAL");
            seedLoan.setAmount(new BigDecimal("100000.00"));
            seedLoan.setInterestRate(new BigDecimal("10.50"));
            seedLoan.setTermMonths(12);
            seedLoan.setStatus(LoanStatus.PENDING);
            seedLoan.setPurpose("Isolated Test Personal Loan Fixture");
            seedLoan.setMonthlyIncome(new BigDecimal("85000.00"));
            seedLoan.setExistingMonthlyDebt(new BigDecimal("5000.00"));
            seedLoan.setCreditScore(760);
            seedLoan.setDtiRatio(new BigDecimal("16.00"));
            seedLoan.setEmiAmount(new BigDecimal("8814.86"));
            seedLoan.setTotalPayable(new BigDecimal("105778.32"));
            seedLoan.setOutstandingBalance(new BigDecimal("105778.32"));
            loanRepository.save(seedLoan);
        }

        if (branchApprovalRequestRepository.findByApprovalRef(APPROVAL_SEED_REF).isEmpty()) {
            BranchApprovalRequest apr = new BranchApprovalRequest();
            apr.setApprovalRef(APPROVAL_SEED_REF);
            apr.setBranch(branchA);
            apr.setRequestType("KYC_VERIFICATION");
            apr.setTargetEntityType("CUSTOMER");
            apr.setTargetEntityRef(CUST_NUM_B);
            apr.setCustomerNumber(CUST_NUM_B);
            apr.setAccountNumber(ACC_B);
            apr.setRiskLevel("LOW");
            apr.setStatus("PENDING");
            apr.setInitiatedBy(USER_TELLER_A);
            apr.setSubmittedNotes("Initial isolated KYC approval queue item");
            branchApprovalRequestRepository.save(apr);
        }

        if (fraudAlertRepository.findByTransactionId("TXN_TEST_ALERT_SEED").isEmpty()) {
            RiskAssessment ra = riskAssessmentRepository.save(new RiskAssessment(
                    "TXN_TEST_ALERT_SEED", accA.getId(), 82, RiskLevel.HIGH,
                    "SPIKE_THRESHOLD", "Isolated test fraud alert fixture"
            ));
            FraudAlert fa = new FraudAlert(ra, "TXN_TEST_ALERT_SEED", accA.getId());
            fa.setAlertCategory("HIGH_VALUE_ANOMALY");
            fa.setRecommendedAction("INVESTIGATE");
            fraudAlertRepository.save(fa);
        }

        return TEST_PASS;
    }

    public static String loginJwt(AuthService authService, String username) {
        AuthResponse res = authService.login(
                new LoginRequest(username, TEST_PASS),
                new AdaptiveMfaService.ClientContext("127.0.0.1", "Isolated-Test", "fp-" + username,
                        "TestSuite", "JUnit", "Linux", "Local")
        );
        return res.getAccessToken();
    }

    private static Branch ensureBranch(BranchRepository repo, String code, String name, String city, String ifsc) {
        return repo.findByBranchCode(code).orElseGet(() -> {
            Branch b = new Branch();
            b.setBranchCode(code);
            b.setBranchName(name);
            b.setCity(city);
            b.setIfscCode(ifsc);
            b.setStatus("ACTIVE");
            b.setOperationalStatus("OPEN");
            b.setOperatingHours("Mon-Fri 09:30 - 16:30");
            b.setVaultCashBalance(new BigDecimal("2500000.00"));
            b.setDailyCashLimit(new BigDecimal("500000.00"));
            b.setDelegatedLoanApprovalLimit(new BigDecimal("500000.00"));
            return repo.save(b);
        });
    }

    private static User ensureUser(UserRepository userRepo, RoleRepository roleRepo, PasswordEncoder encoder, String username, RoleName roleName) {
        return userRepo.findByUsername(username).map(existing -> {
            existing.setPasswordHash(encoder.encode(TEST_PASS));
            existing.setEnabled(true);
            existing.setStatus("ACTIVE");
            return userRepo.save(existing);
        }).orElseGet(() -> {
            Role role = roleRepo.findByName(roleName).orElseThrow();
            User u = new User(username, username, encoder.encode(TEST_PASS));
            u.setEnabled(true);
            u.setStatus("ACTIVE");
            u.setVerificationStatus("VERIFIED");
            u.setCreatedBy("ISOLATED_TEST_FIXTURE");
            u.setRoles(new HashSet<>(Set.of(role)));
            return userRepo.save(u);
        });
    }

    private static Customer ensureCustomer(CustomerRepository repo, User user, String custNum, String first, String last,
                                           String email, String phone, Branch branch) {
        return repo.findByCustomerNumber(custNum).orElseGet(() -> {
            Customer c = new Customer(custNum, first, last, email, phone, "100 Isolated QA Street");
            c.setUser(user);
            c.setBranch(branch);
            c.setKycStatus("VERIFIED");
            return repo.save(c);
        });
    }

    private static Account ensureAccount(AccountRepository accRepo, AccountTransactionLimitRepository limitRepo,
                                         String accNum, Customer customer, Branch branch, BigDecimal balance, AccountStatus status) {
        return accRepo.findByAccountNumber(accNum).orElseGet(() -> {
            Account a = new Account(accNum, customer, balance, "INR");
            a.setBranch(branch);
            a.setStatus(status);
            Account saved = accRepo.save(a);
            limitRepo.save(new AccountTransactionLimit(saved, new BigDecimal("250000.00"), new BigDecimal("150000.00")));
            return saved;
        });
    }
}
