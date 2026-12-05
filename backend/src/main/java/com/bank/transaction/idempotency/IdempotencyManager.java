package com.bank.transaction.idempotency;

import com.bank.transaction.dto.TransactionResponse;
import com.bank.transaction.exception.DuplicateTransactionException;
import com.bank.transaction.model.Transaction;
import com.bank.transaction.repository.TransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Robust Multi-Layer Idempotency Manager.
 * 1. Application-level in-flight synchronization per transaction ID.
 * 2. Database-level transaction lookup to return cached outcomes without re-processing.
 * 3. Backed by PostgreSQL UNIQUE (transaction_id) constraint for absolute ACID guarantee.
 */
@Component
public class IdempotencyManager {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyManager.class);

    private final TransactionRepository transactionRepository;
    private final ConcurrentHashMap<String, ReentrantLock> inFlightLocks = new ConcurrentHashMap<>();
    private TransactionTemplate readOnlyTemplate;

    public IdempotencyManager(TransactionRepository transactionRepository) {
        this.transactionRepository = transactionRepository;
    }

    @Autowired(required = false)
    public void setTransactionManager(PlatformTransactionManager transactionManager) {
        if (transactionManager != null) {
            TransactionTemplate tpl = new TransactionTemplate(transactionManager);
            tpl.setReadOnly(true);
            this.readOnlyTemplate = tpl;
        }
    }

    /**
     * Executes the banking operation with strict idempotency guarantees.
     * If transactionId already exists, returns the original result without executing the supplier.
     */
    public TransactionResponse executeIdempotent(String transactionId, Supplier<TransactionResponse> transactionSupplier) {
        // Fast-path: Check database if already processed (hydrating lazy account refs inside read-only session)
        Optional<TransactionResponse> existing = findExisting(transactionId);
        if (existing.isPresent()) {
            log.info("Idempotency HIT: Transaction '{}' already processed. Returning original receipt.", transactionId);
            return existing.get();
        }

        // Synchronize in-flight concurrent requests with the identical transactionId
        ReentrantLock lock = inFlightLocks.computeIfAbsent(transactionId, k -> new ReentrantLock());
        lock.lock();
        try {
            // Re-check after acquiring lock in case a concurrent thread just committed it
            existing = findExisting(transactionId);
            if (existing.isPresent()) {
                log.info("Idempotency HIT (post-lock): Transaction '{}' was just committed by another thread.", transactionId);
                return existing.get();
            }

            // Execute transaction (commits inside supplier before lock is released)
            try {
                return transactionSupplier.get();
            } catch (DataIntegrityViolationException ex) {
                log.warn("Concurrent duplicate commit race handled safely for transactionId={}", transactionId);
                return findExisting(transactionId)
                        .orElseThrow(() -> new DuplicateTransactionException("Duplicate transaction request for ID: " + transactionId));
            }
        } finally {
            lock.unlock();
            inFlightLocks.remove(transactionId, lock);
        }
    }

    public Optional<TransactionResponse> findExisting(String transactionId) {
        if (readOnlyTemplate == null) {
            return transactionRepository.findByTransactionId(transactionId)
                    .map(tx -> mapExistingToResponse(tx, true));
        }
        return readOnlyTemplate.execute(status ->
                transactionRepository.findByTransactionId(transactionId)
                        .map(tx -> mapExistingToResponse(tx, true)));
    }

    private TransactionResponse mapExistingToResponse(Transaction tx, boolean duplicate) {
        TransactionResponse response = new TransactionResponse();
        response.setId(tx.getId());
        response.setTransactionId(tx.getTransactionId());
        response.setType(tx.getType());
        if (tx.getSourceAccount() != null) {
            response.setSourceAccountNumber(tx.getSourceAccount().getAccountNumber());
            response.setSourceNewBalance(tx.getSourceAccount().getBalance());
        }
        if (tx.getDestinationAccount() != null) {
            response.setDestinationAccountNumber(tx.getDestinationAccount().getAccountNumber());
            response.setDestinationNewBalance(tx.getDestinationAccount().getBalance());
        }
        response.setAmount(tx.getAmount());
        response.setStatus(tx.getStatus());
        response.setFailureReason(tx.getFailureReason());
        response.setInitiatedBy(tx.getInitiatedBy());
        response.setCreatedAt(tx.getCreatedAt());
        return response;
    }
}
