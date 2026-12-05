package com.bank.transaction.transaction;

import com.bank.transaction.common.TestDataFactory;
import com.bank.transaction.dto.TransactionResponse;
import com.bank.transaction.idempotency.IdempotencyManager;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.TransactionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("IdempotencyManager Unit Tests")
class IdempotencyManagerTest {

    @Mock
    private TransactionRepository transactionRepository;

    @InjectMocks
    private IdempotencyManager idempotencyManager;

    @Test
    @DisplayName("Should short-circuit and return stored receipt when transactionId already exists")
    void executeIdempotent_ExistingTransaction_SkipsSupplier() {
        Customer cust = TestDataFactory.customer(1L, "CUST1", TestDataFactory.user(1L, "u1", RoleName.CUSTOMER));
        Account source = TestDataFactory.activeAccount(1L, "ACC1", cust, new BigDecimal("850.00"));
        Transaction existing = TestDataFactory.transaction("TXN_DUP_1", TransactionType.WITHDRAWAL, source, null, new BigDecimal("150.00"));
        existing.setId(99L);

        when(transactionRepository.findByTransactionId("TXN_DUP_1")).thenReturn(Optional.of(existing));
        AtomicInteger supplierCalls = new AtomicInteger(0);

        TransactionResponse response = idempotencyManager.executeIdempotent("TXN_DUP_1", () -> {
            supplierCalls.incrementAndGet();
            return new TransactionResponse();
        });

        assertEquals(0, supplierCalls.get());
        assertEquals("TXN_DUP_1", response.getTransactionId());
        assertEquals(new BigDecimal("150.00"), response.getAmount());
        assertEquals("ACC1", response.getSourceAccountNumber());
    }

    @Test
    @DisplayName("Should execute supplier exactly once when transactionId is unseen")
    void executeIdempotent_NewTransaction_ExecutesSupplier() {
        when(transactionRepository.findByTransactionId("TXN_NEW_1")).thenReturn(Optional.empty());
        TransactionResponse expected = new TransactionResponse();
        expected.setTransactionId("TXN_NEW_1");
        expected.setStatus(TransactionStatus.SUCCESS);

        AtomicInteger supplierCalls = new AtomicInteger(0);
        TransactionResponse result = idempotencyManager.executeIdempotent("TXN_NEW_1", () -> {
            supplierCalls.incrementAndGet();
            return expected;
        });

        assertEquals(1, supplierCalls.get());
        assertSame(expected, result);
    }
}
