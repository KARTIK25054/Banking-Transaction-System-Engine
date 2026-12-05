package com.bank.transaction.integration;

import com.bank.transaction.common.AbstractPostgresIntegrationTest;
import com.bank.transaction.dto.*;
import com.bank.transaction.model.Account;
import com.bank.transaction.model.AccountStatus;
import com.bank.transaction.model.Role;
import com.bank.transaction.model.RoleName;
import com.bank.transaction.model.User;
import com.bank.transaction.repository.*;
import com.bank.transaction.service.TransactionService;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@DisplayName("Self-Contained Testcontainers PostgreSQL E2E Banking Tests")
class EndToEndBankingIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private AccountRepository accountRepository;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private TransactionAuditRepository auditRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionService transactionService;

    private String tellerUsername;
    private String branchMgrUsername;
    private String rawPass;

    @BeforeEach
    void setupUsers() {
        String sfx = UUID.randomUUID().toString().substring(0, 6);
        rawPass = "E2ePass#123";
        tellerUsername = "e2e_teller_" + sfx;
        branchMgrUsername = "e2e_bm_" + sfx;

        Role tellerRole = roleRepository.findByName(RoleName.TELLER)
                .orElseGet(() -> roleRepository.save(new Role(RoleName.TELLER, "Teller")));
        Role bmRole = roleRepository.findByName(RoleName.BRANCH_MANAGER)
                .orElseGet(() -> roleRepository.save(new Role(RoleName.BRANCH_MANAGER, "Branch Manager")));

        User teller = new User(tellerUsername, tellerUsername + "@test.local", passwordEncoder.encode(rawPass));
        teller.setRoles(Set.of(tellerRole));
        userRepository.save(teller);

        User bm = new User(branchMgrUsername, branchMgrUsername + "@test.local", passwordEncoder.encode(rawPass));
        bm.setRoles(Set.of(bmRole));
        userRepository.save(bm);
    }

    private String loginAndGetJwt(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(username, password))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.path("data").path("accessToken").asText();
    }

    private String registerCustomerAndGetJwt(String username) throws Exception {
        RegisterRequest req = new RegisterRequest(username, username + "@test.local", rawPass, "CUSTOMER");
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.path("data").path("accessToken").asText();
    }

    private String createCustomerAndAccount(String tellerJwt, String customerUsername) throws Exception {
        MvcResult custRes = mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + loginAndGetJwt(customerUsername, rawPass)))
                .andExpect(status().isOk())
                .andReturn();
        String custNum = objectMapper.readTree(custRes.getResponse().getContentAsString())
                .path("data").path("customerNumber").asText();

        AccountCreateRequest accReq = new AccountCreateRequest(custNum, new BigDecimal("5000.00"), "INR");
        MvcResult accRes = mockMvc.perform(post("/api/accounts")
                        .header("Authorization", "Bearer " + tellerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(accReq)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(accRes.getResponse().getContentAsString())
                .path("data").path("accountNumber").asText();
    }

    @Test
    @DisplayName("E2E Lifecycle: Register -> Account Creation -> Deposit -> Transfer -> Audit -> Account Freeze Block")
    void endToEndBankingWorkflow_VerifiesDatabaseStateAndSecurity() throws Exception {
        String sfx = UUID.randomUUID().toString().substring(0, 6);
        String cust1User = "e2e_c1_" + sfx;
        String cust2User = "e2e_c2_" + sfx;

        String cust1Jwt = registerCustomerAndGetJwt(cust1User);
        registerCustomerAndGetJwt(cust2User);
        String tellerJwt = loginAndGetJwt(tellerUsername, rawPass);
        String bmJwt = loginAndGetJwt(branchMgrUsername, rawPass);

        String acc1 = createCustomerAndAccount(tellerJwt, cust1User);
        String acc2 = createCustomerAndAccount(tellerJwt, cust2User);

        // Unauthorized role check: CUSTOMER cannot access /api/audit/all -> 403
        mockMvc.perform(get("/api/audit/all")
                        .header("Authorization", "Bearer " + cust1Jwt))
                .andExpect(status().isForbidden());

        // Deposit 2000.00 into acc1
        String depTxnId = "TXN_E2E_DEP_" + sfx;
        mockMvc.perform(post("/api/transactions/deposit")
                        .header("Authorization", "Bearer " + tellerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new DepositRequest(depTxnId, acc1, new BigDecimal("2000.00"), tellerUsername))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.destinationNewBalance").value(7000.00));

        // Transfer 1500.00 from acc1 -> acc2 (below MFA threshold)
        String xferTxnId = "TXN_E2E_XFER_" + sfx;
        mockMvc.perform(post("/api/transactions/transfer")
                        .header("Authorization", "Bearer " + cust1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new TransferRequest(xferTxnId, acc1, acc2, new BigDecimal("1500.00"), cust1User))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.sourceNewBalance").value(5500.00))
                .andExpect(jsonPath("$.data.destinationNewBalance").value(6500.00));

        // Idempotent replay via service layer must not double-debit
        TransactionResponse replay = transactionService.processTransfer(
                new TransferRequest(xferTxnId, acc1, acc2, new BigDecimal("1500.00"), cust1User));
        assertEquals(0, new BigDecimal("5500.00").compareTo(replay.getSourceNewBalance()));

        // Verify persisted DB state & audit trail
        Account persisted1 = accountRepository.findByAccountNumber(acc1).orElseThrow();
        Account persisted2 = accountRepository.findByAccountNumber(acc2).orElseThrow();
        assertEquals(0, new BigDecimal("5500.00").compareTo(persisted1.getBalance()));
        assertEquals(0, new BigDecimal("6500.00").compareTo(persisted2.getBalance()));
        assertTrue(transactionRepository.findByTransactionId(xferTxnId).isPresent());
        assertFalse(auditRepository.findByTransactionIdOrderByCreatedAtDesc(xferTxnId).isEmpty());

        // Freeze acc1 as Branch Manager, then verify subsequent withdrawal fails with 403 ACCOUNT_FROZEN
        mockMvc.perform(put("/api/accounts/" + acc1 + "/status")
                        .header("Authorization", "Bearer " + bmJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AccountStatusUpdateRequest(AccountStatus.FROZEN, "E2E compliance check", branchMgrUsername))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("FROZEN"));

        mockMvc.perform(post("/api/transactions/withdrawal")
                        .header("Authorization", "Bearer " + tellerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new WithdrawalRequest("TXN_FRZ_" + sfx, acc1, new BigDecimal("100.00"), tellerUsername))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_FROZEN"));
    }

    @Test
    @DisplayName("Concurrency: Parallel withdrawals on same account never overdraw and maintain exact balance invariant")
    void concurrentWithdrawals_NeverOverdrawBalance() throws Exception {
        String sfx = UUID.randomUUID().toString().substring(0, 6);
        String custUser = "e2e_conc_" + sfx;
        registerCustomerAndGetJwt(custUser);
        String tellerJwt = loginAndGetJwt(tellerUsername, rawPass);
        String accNum = createCustomerAndAccount(tellerJwt, custUser); // 5000.00 initial balance

        int threads = 8;
        BigDecimal withdrawAmt = new BigDecimal("1000.00"); // Max 5 can succeed out of 8
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(1);
        List<Future<Boolean>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final int idx = i;
            futures.add(pool.submit(() -> {
                ready.await();
                try {
                    transactionService.processWithdrawal(
                            new WithdrawalRequest("TXN_CONC_" + sfx + "_" + idx, accNum, withdrawAmt, "conc_test"));
                    return true;
                } catch (Exception ex) {
                    return false;
                }
            }));
        }

        ready.countDown();
        int successes = 0;
        for (Future<Boolean> f : futures) {
            if (f.get(15, TimeUnit.SECONDS)) {
                successes++;
            }
        }
        pool.shutdownNow();

        Account finalAcc = accountRepository.findByAccountNumber(accNum).orElseThrow();
        assertEquals(5, successes);
        assertEquals(0, BigDecimal.ZERO.setScale(2).compareTo(finalAcc.getBalance()));
    }
}
