package com.bank.transaction.service;

import com.bank.transaction.dto.DepositRequest;
import com.bank.transaction.dto.NotificationEvent;
import com.bank.transaction.dto.TransactionResponse;
import com.bank.transaction.dto.TransferRequest;
import com.bank.transaction.dto.WithdrawalRequest;
import com.bank.transaction.exception.*;
import com.bank.transaction.idempotency.IdempotencyManager;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.AccountRepository;
import com.bank.transaction.repository.AccountTransactionLimitRepository;
import com.bank.transaction.repository.TransactionRepository;
import com.bank.transaction.security.CustomerOwnershipGuard;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.function.Supplier;

@Service
public class TransactionServiceImpl implements TransactionService {

    private static final Logger log = LoggerFactory.getLogger(TransactionServiceImpl.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final AccountTransactionLimitRepository limitRepository;
    private final TransactionAuditService auditService;
    private final IdempotencyManager idempotencyManager;
    private final com.bank.transaction.fraud.FraudDetectionEngine fraudDetectionEngine;
    private final OutboxService outboxService;
    private final CustomerOwnershipGuard ownershipGuard = new CustomerOwnershipGuard();
    private TransactionLoggingService loggingService = new TransactionLoggingService();
    private TransactionTemplate transactionTemplate;

    public TransactionServiceImpl(AccountRepository accountRepository,
                                  TransactionRepository transactionRepository,
                                  AccountTransactionLimitRepository limitRepository,
                                  TransactionAuditService auditService,
                                  IdempotencyManager idempotencyManager,
                                  com.bank.transaction.fraud.FraudDetectionEngine fraudDetectionEngine,
                                  OutboxService outboxService) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.limitRepository = limitRepository;
        this.auditService = auditService;
        this.idempotencyManager = idempotencyManager;
        this.fraudDetectionEngine = fraudDetectionEngine;
        this.outboxService = outboxService;
    }

    @Autowired(required = false)
    public void setLoggingService(TransactionLoggingService loggingService) {
        if (loggingService != null) {
            this.loggingService = loggingService;
        }
    }

    @Autowired(required = false)
    public void setTransactionManager(PlatformTransactionManager transactionManager) {
        if (transactionManager != null) {
            TransactionTemplate tpl = new TransactionTemplate(transactionManager);
            tpl.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
            this.transactionTemplate = tpl;
        }
    }

    private TransactionResponse runInReadCommittedTransaction(Supplier<TransactionResponse> body) {
        if (transactionTemplate == null) {
            return body.get();
        }
        return transactionTemplate.execute(status -> body.get());
    }

    @Override
    public TransactionResponse processDeposit(DepositRequest request) {
        String txnId = resolveTransactionId(request.getTransactionId());
        return idempotencyManager.executeIdempotent(txnId, () -> runInReadCommittedTransaction(() -> executeDepositInternal(txnId, request)));
    }

    private TransactionResponse executeDepositInternal(String txnId, DepositRequest request) {
        long startTime = System.currentTimeMillis();
        try (AutoCloseable ignored = loggingService.bindTransactionContext(txnId, TransactionType.DEPOSIT.name(), null)) {
            loggingService.logRequestReceived(txnId, TransactionType.DEPOSIT.name(), null, request.getAccountNumber(), request.getAmount());

            // Acquire exclusive pessimistic write lock (SELECT ... FOR UPDATE) on the account row
            Account account = accountRepository.findByAccountNumberWithPessimisticLock(request.getAccountNumber())
                    .orElseThrow(() -> {
                        auditService.recordFailure(txnId, null, "ACCOUNT_NOT_FOUND", "Account not found: " + TransactionLoggingService.maskAccountIdentifier(request.getAccountNumber()), null);
                        loggingService.logTransactionFailure(txnId, TransactionType.DEPOSIT.name(), null, request.getAccountNumber(),
                                request.getAmount(), System.currentTimeMillis() - startTime, "ACCOUNT_NOT_FOUND", "Target account not found", false);
                        return new AccountNotFoundException("Account not found with number: " + request.getAccountNumber());
                    });

            ownershipGuard.assertAccountOwnership(account);
            validateAccountActive(account, txnId, TransactionType.DEPOSIT.name(), startTime, request.getAmount());
            validateAmountPositive(request.getAmount(), txnId, account.getId(), TransactionType.DEPOSIT.name(), startTime);
            loggingService.logValidationResult(txnId, TransactionType.DEPOSIT.name(), true, "Request and account validated");
            loggingService.logProcessingStarted(txnId, TransactionType.DEPOSIT.name(), null, account.getAccountNumber(), request.getAmount());

            // Atomically credit balance
            BigDecimal newBalance = account.getBalance().add(request.getAmount());
            account.setBalance(newBalance);
            accountRepository.save(account);
            loggingService.logLedgerUpdateOutcome(txnId, TransactionType.DEPOSIT.name(), null, account.getAccountNumber(), request.getAmount());

            // Record successful transaction
            Transaction transaction = new Transaction(
                    txnId,
                    TransactionType.DEPOSIT,
                    null,
                    account,
                    request.getAmount(),
                    request.getInitiatedBy()
            );
            try {
                transaction = transactionRepository.save(transaction);
                loggingService.logDatabaseOperationOutcome(txnId, TransactionType.DEPOSIT.name(), "TRANSACTION_SAVE", true);
            } catch (DataIntegrityViolationException ex) {
                log.warn("Database unique constraint triggered for duplicate transactionId: {}", txnId);
                return idempotencyManager.findExisting(txnId)
                        .orElseThrow(() -> new DuplicateTransactionException("Duplicate transaction request for ID: " + txnId));
            }

            long duration = System.currentTimeMillis() - startTime;
            auditService.recordAudit(txnId, account.getId(), "DEPOSIT", "SUCCESS", duration);
            RiskAssessment assessment = fraudDetectionEngine.evaluateTransaction(
                    new com.bank.transaction.fraud.FraudEvaluationContext(txnId, null, account, TransactionType.DEPOSIT, request.getAmount(), request.getInitiatedBy())
            );

            Long customerUserId = (account.getCustomer() != null && account.getCustomer().getUser() != null)
                    ? account.getCustomer().getUser().getId() : null;
            String customerUsername = (account.getCustomer() != null && account.getCustomer().getUser() != null)
                    ? account.getCustomer().getUser().getUsername() : null;

            outboxService.publishNotificationEvent(new NotificationEvent(
                    "TRANSACTION_DEPOSIT",
                    txnId,
                    account.getAccountNumber(),
                    customerUserId,
                    customerUsername,
                    request.getAmount(),
                    "Deposit Successful",
                    String.format("₹%s deposited to account %s. New balance: ₹%s",
                            request.getAmount().toPlainString(), account.getAccountNumber(), newBalance.toPlainString()),
                    "SUCCESS"
            ));

            if (assessment != null && (assessment.getRiskLevel() == RiskLevel.HIGH || assessment.getRiskLevel() == RiskLevel.CRITICAL)) {
                outboxService.publishNotificationEvent(new NotificationEvent(
                        "FRAUD_ALERT_RAISED",
                        txnId,
                        account.getAccountNumber(),
                        customerUserId,
                        customerUsername,
                        request.getAmount(),
                        "High Risk Deposit Flagged",
                        String.format("Deposit %s on account %s flagged as %s risk (Score: %d)",
                                txnId, TransactionLoggingService.maskAccountIdentifier(account.getAccountNumber()),
                                assessment.getRiskLevel(), assessment.getRiskScore()),
                        "CRITICAL"
                ));
            }

            loggingService.scheduleCommitAwareOutcomeLog(txnId, TransactionType.DEPOSIT.name(), null,
                    account.getAccountNumber(), request.getAmount(), duration);

            return mapToResponse(transaction, null, newBalance);
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Unexpected error logging transaction context", ex);
        }
    }

    @Override
    public TransactionResponse processWithdrawal(WithdrawalRequest request) {
        String txnId = resolveTransactionId(request.getTransactionId());
        return idempotencyManager.executeIdempotent(txnId, () -> runInReadCommittedTransaction(() -> executeWithdrawalInternal(txnId, request)));
    }

    private TransactionResponse executeWithdrawalInternal(String txnId, WithdrawalRequest request) {
        long startTime = System.currentTimeMillis();
        try (AutoCloseable ignored = loggingService.bindTransactionContext(txnId, TransactionType.WITHDRAWAL.name(), null)) {
            loggingService.logRequestReceived(txnId, TransactionType.WITHDRAWAL.name(), request.getAccountNumber(), null, request.getAmount());

            // Acquire exclusive pessimistic write lock (SELECT ... FOR UPDATE) on the account row
            Account account = accountRepository.findByAccountNumberWithPessimisticLock(request.getAccountNumber())
                    .orElseThrow(() -> {
                        auditService.recordFailure(txnId, null, "ACCOUNT_NOT_FOUND", "Account not found: " + TransactionLoggingService.maskAccountIdentifier(request.getAccountNumber()), null);
                        loggingService.logTransactionFailure(txnId, TransactionType.WITHDRAWAL.name(), request.getAccountNumber(), null,
                                request.getAmount(), System.currentTimeMillis() - startTime, "ACCOUNT_NOT_FOUND", "Source account not found", false);
                        return new AccountNotFoundException("Account not found with number: " + request.getAccountNumber());
                    });

            ownershipGuard.assertAccountOwnership(account);
            validateAccountActive(account, txnId, TransactionType.WITHDRAWAL.name(), startTime, request.getAmount());
            validateAmountPositive(request.getAmount(), txnId, account.getId(), TransactionType.WITHDRAWAL.name(), startTime);
            validateTransactionLimits(account, request.getAmount(), txnId, TransactionType.WITHDRAWAL.name(), startTime);
            loggingService.logValidationResult(txnId, TransactionType.WITHDRAWAL.name(), true, "Request, account, and limits validated");

            // Verify sufficient balance under row-level lock
            if (account.getBalance().compareTo(request.getAmount()) < 0) {
                String failureReason = String.format("Insufficient funds. Available: ₹%s, Requested: ₹%s",
                        account.getBalance().toPlainString(), request.getAmount().toPlainString());
                long failDuration = System.currentTimeMillis() - startTime;
                auditService.recordFailure(txnId, account.getId(), "INSUFFICIENT_BALANCE", failureReason, null);
                auditService.recordAudit(txnId, account.getId(), "WITHDRAWAL", "FAILED", failDuration);
                loggingService.logTransactionFailure(txnId, TransactionType.WITHDRAWAL.name(), account.getAccountNumber(), null,
                        request.getAmount(), failDuration, "INSUFFICIENT_BALANCE", failureReason, false);
                throw new InsufficientBalanceException(failureReason);
            }

            loggingService.logProcessingStarted(txnId, TransactionType.WITHDRAWAL.name(), account.getAccountNumber(), null, request.getAmount());

            // Atomically debit balance
            BigDecimal newBalance = account.getBalance().subtract(request.getAmount());
            account.setBalance(newBalance);
            accountRepository.save(account);
            loggingService.logLedgerUpdateOutcome(txnId, TransactionType.WITHDRAWAL.name(), account.getAccountNumber(), null, request.getAmount());

            // Record successful transaction
            Transaction transaction = new Transaction(
                    txnId,
                    TransactionType.WITHDRAWAL,
                    account,
                    null,
                    request.getAmount(),
                    request.getInitiatedBy()
            );
            try {
                transaction = transactionRepository.save(transaction);
                loggingService.logDatabaseOperationOutcome(txnId, TransactionType.WITHDRAWAL.name(), "TRANSACTION_SAVE", true);
            } catch (DataIntegrityViolationException ex) {
                log.warn("Database unique constraint triggered for duplicate transactionId: {}", txnId);
                return idempotencyManager.findExisting(txnId)
                        .orElseThrow(() -> new DuplicateTransactionException("Duplicate transaction request for ID: " + txnId));
            }

            long duration = System.currentTimeMillis() - startTime;
            auditService.recordAudit(txnId, account.getId(), "WITHDRAWAL", "SUCCESS", duration);
            RiskAssessment assessment = fraudDetectionEngine.evaluateTransaction(
                    new com.bank.transaction.fraud.FraudEvaluationContext(txnId, account, null, TransactionType.WITHDRAWAL, request.getAmount(), request.getInitiatedBy())
            );

            Long customerUserId = (account.getCustomer() != null && account.getCustomer().getUser() != null)
                    ? account.getCustomer().getUser().getId() : null;
            String customerUsername = (account.getCustomer() != null && account.getCustomer().getUser() != null)
                    ? account.getCustomer().getUser().getUsername() : null;

            outboxService.publishNotificationEvent(new NotificationEvent(
                    "TRANSACTION_WITHDRAWAL",
                    txnId,
                    account.getAccountNumber(),
                    customerUserId,
                    customerUsername,
                    request.getAmount(),
                    "Withdrawal Debited",
                    String.format("₹%s withdrawn from account %s. New balance: ₹%s",
                            request.getAmount().toPlainString(), account.getAccountNumber(), newBalance.toPlainString()),
                    "INFO"
            ));

            if (assessment != null && (assessment.getRiskLevel() == RiskLevel.HIGH || assessment.getRiskLevel() == RiskLevel.CRITICAL)) {
                outboxService.publishNotificationEvent(new NotificationEvent(
                        "FRAUD_ALERT_RAISED",
                        txnId,
                        account.getAccountNumber(),
                        customerUserId,
                        customerUsername,
                        request.getAmount(),
                        "High Risk Withdrawal Flagged",
                        String.format("Withdrawal %s on account %s flagged as %s risk (Score: %d)",
                                txnId, TransactionLoggingService.maskAccountIdentifier(account.getAccountNumber()),
                                assessment.getRiskLevel(), assessment.getRiskScore()),
                        "CRITICAL"
                ));
            }

            loggingService.scheduleCommitAwareOutcomeLog(txnId, TransactionType.WITHDRAWAL.name(), account.getAccountNumber(),
                    null, request.getAmount(), duration);

            return mapToResponse(transaction, newBalance, null);
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Unexpected error logging transaction context", ex);
        }
    }

    @Override
    public TransactionResponse processTransfer(TransferRequest request) {
        String txnId = resolveTransactionId(request.getTransactionId());
        return idempotencyManager.executeIdempotent(txnId, () -> runInReadCommittedTransaction(() -> executeTransferInternal(txnId, request)));
    }

    private TransactionResponse executeTransferInternal(String txnId, TransferRequest request) {
        long startTime = System.currentTimeMillis();
        try (AutoCloseable ignored = loggingService.bindTransactionContext(txnId, "FUND_TRANSFER", null)) {
            loggingService.logRequestReceived(txnId, "FUND_TRANSFER", request.getSourceAccountNumber(), request.getDestinationAccountNumber(), request.getAmount());

            if (request.getSourceAccountNumber().equals(request.getDestinationAccountNumber())) {
                auditService.recordFailure(txnId, null, "INVALID_TRANSACTION", "Source and destination accounts must be different", null);
                loggingService.logTransactionFailure(txnId, "FUND_TRANSFER", request.getSourceAccountNumber(), request.getDestinationAccountNumber(),
                        request.getAmount(), System.currentTimeMillis() - startTime, "INVALID_TRANSACTION", "Source and destination accounts must be different", false);
                throw new InvalidTransactionException("Cannot transfer money to the same account");
            }

            // Preliminary existence check to fetch IDs without loading entities into JPA persistence context
            Long sourceId = accountRepository.findIdByAccountNumber(request.getSourceAccountNumber())
                    .orElseThrow(() -> {
                        auditService.recordFailure(txnId, null, "ACCOUNT_NOT_FOUND", "Source account not found: " + TransactionLoggingService.maskAccountIdentifier(request.getSourceAccountNumber()), null);
                        loggingService.logTransactionFailure(txnId, "FUND_TRANSFER", request.getSourceAccountNumber(), request.getDestinationAccountNumber(),
                                request.getAmount(), System.currentTimeMillis() - startTime, "ACCOUNT_NOT_FOUND", "Source account not found", false);
                        return new AccountNotFoundException("Source account not found: " + request.getSourceAccountNumber());
                    });

            Long destId = accountRepository.findIdByAccountNumber(request.getDestinationAccountNumber())
                    .orElseThrow(() -> {
                        auditService.recordFailure(txnId, null, "ACCOUNT_NOT_FOUND", "Destination account not found: " + TransactionLoggingService.maskAccountIdentifier(request.getDestinationAccountNumber()), null);
                        loggingService.logTransactionFailure(txnId, "FUND_TRANSFER", request.getSourceAccountNumber(), request.getDestinationAccountNumber(),
                                request.getAmount(), System.currentTimeMillis() - startTime, "ACCOUNT_NOT_FOUND", "Destination account not found", false);
                        return new AccountNotFoundException("Destination account not found: " + request.getDestinationAccountNumber());
                    });

            // ==============================================================================
            // DETERMINISTIC LOCKING STRATEGY TO PREVENT DEADLOCKS
            // Always acquire locks in ascending order of Account ID: lower ID first, higher ID second.
            // Guarantees no circular wait condition can ever occur between concurrent transfers.
            // ==============================================================================
            Long lowerId = Math.min(sourceId, destId);
            Long higherId = Math.max(sourceId, destId);

            Account firstLocked = accountRepository.findByIdWithPessimisticLock(lowerId)
                    .orElseThrow(() -> new AccountNotFoundException("Account locked not found: ID " + lowerId));
            Account secondLocked = accountRepository.findByIdWithPessimisticLock(higherId)
                    .orElseThrow(() -> new AccountNotFoundException("Account locked not found: ID " + higherId));

            Account sourceAccount = sourceId.equals(lowerId) ? firstLocked : secondLocked;
            Account destinationAccount = destId.equals(lowerId) ? firstLocked : secondLocked;

            ownershipGuard.assertAccountOwnership(sourceAccount);
            validateAccountActive(sourceAccount, txnId, "FUND_TRANSFER", startTime, request.getAmount());
            validateAccountActive(destinationAccount, txnId, "FUND_TRANSFER", startTime, request.getAmount());
            validateAmountPositive(request.getAmount(), txnId, sourceAccount.getId(), "FUND_TRANSFER", startTime);
            validateTransactionLimits(sourceAccount, request.getAmount(), txnId, "FUND_TRANSFER", startTime);
            loggingService.logValidationResult(txnId, "FUND_TRANSFER", true, "Transfer accounts, ownership, and limits validated");

            // Verify sufficient balance under row-level lock
            if (sourceAccount.getBalance().compareTo(request.getAmount()) < 0) {
                String failureReason = String.format("Insufficient funds for transfer. Available: ₹%s, Requested: ₹%s",
                        sourceAccount.getBalance().toPlainString(), request.getAmount().toPlainString());
                long failDuration = System.currentTimeMillis() - startTime;
                auditService.recordFailure(txnId, sourceAccount.getId(), "INSUFFICIENT_BALANCE", failureReason, null);
                auditService.recordAudit(txnId, sourceAccount.getId(), "TRANSFER", "FAILED", failDuration);
                loggingService.logTransactionFailure(txnId, "FUND_TRANSFER", sourceAccount.getAccountNumber(), destinationAccount.getAccountNumber(),
                        request.getAmount(), failDuration, "INSUFFICIENT_BALANCE", failureReason, false);
                throw new InsufficientBalanceException(failureReason);
            }

            loggingService.logProcessingStarted(txnId, "FUND_TRANSFER", sourceAccount.getAccountNumber(), destinationAccount.getAccountNumber(), request.getAmount());

            // Atomically update balances
            BigDecimal sourceNewBalance = sourceAccount.getBalance().subtract(request.getAmount());
            BigDecimal destNewBalance = destinationAccount.getBalance().add(request.getAmount());

            sourceAccount.setBalance(sourceNewBalance);
            destinationAccount.setBalance(destNewBalance);

            accountRepository.save(sourceAccount);
            accountRepository.save(destinationAccount);
            loggingService.logLedgerUpdateOutcome(txnId, "FUND_TRANSFER", sourceAccount.getAccountNumber(), destinationAccount.getAccountNumber(), request.getAmount());

            // Record successful transfer transaction
            Transaction transaction = new Transaction(
                    txnId,
                    TransactionType.TRANSFER,
                    sourceAccount,
                    destinationAccount,
                    request.getAmount(),
                    request.getInitiatedBy()
            );
            try {
                transaction = transactionRepository.save(transaction);
                loggingService.logDatabaseOperationOutcome(txnId, "FUND_TRANSFER", "TRANSACTION_SAVE", true);
            } catch (DataIntegrityViolationException ex) {
                log.warn("Database unique constraint triggered for duplicate transactionId: {}", txnId);
                return idempotencyManager.findExisting(txnId)
                        .orElseThrow(() -> new DuplicateTransactionException("Duplicate transaction request for ID: " + txnId));
            }

            long duration = System.currentTimeMillis() - startTime;
            auditService.recordAudit(txnId, sourceAccount.getId(), "TRANSFER", "SUCCESS", duration);
            RiskAssessment assessment = fraudDetectionEngine.evaluateTransaction(
                    new com.bank.transaction.fraud.FraudEvaluationContext(txnId, sourceAccount, destinationAccount, TransactionType.TRANSFER, request.getAmount(), request.getInitiatedBy())
            );

            Long srcUserId = (sourceAccount.getCustomer() != null && sourceAccount.getCustomer().getUser() != null)
                    ? sourceAccount.getCustomer().getUser().getId() : null;
            String srcUsername = (sourceAccount.getCustomer() != null && sourceAccount.getCustomer().getUser() != null)
                    ? sourceAccount.getCustomer().getUser().getUsername() : null;

            Long destUserId = (destinationAccount.getCustomer() != null && destinationAccount.getCustomer().getUser() != null)
                    ? destinationAccount.getCustomer().getUser().getId() : null;
            String destUsername = (destinationAccount.getCustomer() != null && destinationAccount.getCustomer().getUser() != null)
                    ? destinationAccount.getCustomer().getUser().getUsername() : null;

            // Debit event for sender account
            outboxService.publishNotificationEvent(new NotificationEvent(
                    "TRANSACTION_TRANSFER_DEBIT",
                    txnId,
                    sourceAccount.getAccountNumber(),
                    srcUserId,
                    srcUsername,
                    request.getAmount(),
                    "Fund Transfer Sent",
                    String.format("Transferred ₹%s to account %s. Remaining balance: ₹%s",
                            request.getAmount().toPlainString(), destinationAccount.getAccountNumber(), sourceNewBalance.toPlainString()),
                    "INFO"
            ));

            // Credit event for recipient account
            outboxService.publishNotificationEvent(new NotificationEvent(
                    "TRANSACTION_TRANSFER_CREDIT",
                    txnId,
                    destinationAccount.getAccountNumber(),
                    destUserId,
                    destUsername,
                    request.getAmount(),
                    "Fund Transfer Received",
                    String.format("Received ₹%s from account %s. New balance: ₹%s",
                            request.getAmount().toPlainString(), sourceAccount.getAccountNumber(), destNewBalance.toPlainString()),
                    "SUCCESS"
            ));

            if (assessment != null && (assessment.getRiskLevel() == RiskLevel.HIGH || assessment.getRiskLevel() == RiskLevel.CRITICAL)) {
                outboxService.publishNotificationEvent(new NotificationEvent(
                        "FRAUD_ALERT_RAISED",
                        txnId,
                        sourceAccount.getAccountNumber(),
                        srcUserId,
                        srcUsername,
                        request.getAmount(),
                        "High Risk Transfer Flagged",
                        String.format("Transfer %s from account %s flagged as %s risk (Score: %d)",
                                txnId, TransactionLoggingService.maskAccountIdentifier(sourceAccount.getAccountNumber()),
                                assessment.getRiskLevel(), assessment.getRiskScore()),
                        "CRITICAL"
                ));
            }

            loggingService.scheduleCommitAwareOutcomeLog(txnId, "FUND_TRANSFER", sourceAccount.getAccountNumber(),
                    destinationAccount.getAccountNumber(), request.getAmount(), duration);

            return mapToResponse(transaction, sourceNewBalance, destNewBalance);
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Unexpected error logging transaction context", ex);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public TransactionResponse getTransactionById(String transactionId) {
        Transaction transaction = transactionRepository.findByTransactionId(transactionId)
                .orElseThrow(() -> new InvalidTransactionException("Transaction not found: " + transactionId));
        ownershipGuard.assertTransactionVisibility(transaction);
        return mapToResponse(transaction, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<TransactionResponse> getAccountTransactions(String accountNumber, Pageable pageable) {
        Account account = accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new AccountNotFoundException("Account not found: " + accountNumber));
        ownershipGuard.assertAccountOwnership(account);

        return transactionRepository.findBySourceAccountIdOrDestinationAccountIdOrderByCreatedAtDesc(
                account.getId(), account.getId(), pageable
        ).map(tx -> mapToResponse(tx, null, null));
    }

    private void validateAccountActive(Account account, String txnId, String txnType, long startTime, BigDecimal amount) {
        if (account.getStatus() == AccountStatus.FROZEN) {
            String reason = "Account " + TransactionLoggingService.maskAccountIdentifier(account.getAccountNumber()) + " is FROZEN. Prohibited from executing transactions.";
            auditService.recordFailure(txnId, account.getId(), "ACCOUNT_FROZEN", reason, null);
            loggingService.logAccountValidation(txnId, txnType, account.getAccountNumber(), false, "ACCOUNT_FROZEN", reason);
            throw new AccountFrozenException(reason);
        }
        if (account.getStatus() != AccountStatus.ACTIVE) {
            String reason = "Account " + TransactionLoggingService.maskAccountIdentifier(account.getAccountNumber()) + " is " + account.getStatus() + ". Must be ACTIVE.";
            auditService.recordFailure(txnId, account.getId(), "INVALID_ACCOUNT_STATUS", reason, null);
            loggingService.logAccountValidation(txnId, txnType, account.getAccountNumber(), false, "INVALID_ACCOUNT_STATUS", reason);
            throw new InvalidAccountException(reason);
        }
        loggingService.logAccountValidation(txnId, txnType, account.getAccountNumber(), true, null, "Account active");
    }

    private void validateAmountPositive(BigDecimal amount, String txnId, Long accountId, String txnType, long startTime) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            String reason = "Transaction amount must be strictly greater than zero";
            auditService.recordFailure(txnId, accountId, "INVALID_AMOUNT", reason, null);
            loggingService.logTransactionFailure(txnId, txnType, null, null, amount,
                    System.currentTimeMillis() - startTime, "INVALID_AMOUNT", reason, false);
            throw new InvalidTransactionException(reason);
        }
    }

    private void validateTransactionLimits(Account account, BigDecimal amount, String txnId, String txnType, long startTime) {
        limitRepository.findByAccountId(account.getId()).ifPresent(limits -> {
            if (limits.getPerTransactionLimit() != null && amount.compareTo(limits.getPerTransactionLimit()) > 0) {
                String reason = String.format("Transaction amount ₹%s exceeds per-transaction limit of ₹%s",
                        amount.toPlainString(), limits.getPerTransactionLimit().toPlainString());
                auditService.recordFailure(txnId, account.getId(), "LIMIT_EXCEEDED", reason, null);
                loggingService.logTransactionFailure(txnId, txnType, account.getAccountNumber(), null, amount,
                        System.currentTimeMillis() - startTime, "TRANSACTION_LIMIT_EXCEEDED", reason, false);
                throw new TransactionLimitExceededException(reason);
            }
        });
    }

    private String resolveTransactionId(String providedTxnId) {
        if (providedTxnId != null && !providedTxnId.trim().isEmpty()) {
            return providedTxnId.trim();
        }
        return "TXN" + System.currentTimeMillis() + (1000 + RANDOM.nextInt(9000));
    }

    private TransactionResponse mapToResponse(Transaction transaction, BigDecimal sourceNewBalance, BigDecimal destinationNewBalance) {
        TransactionResponse response = new TransactionResponse();
        response.setId(transaction.getId());
        response.setTransactionId(transaction.getTransactionId());
        response.setType(transaction.getType());
        if (transaction.getSourceAccount() != null) {
            response.setSourceAccountNumber(transaction.getSourceAccount().getAccountNumber());
        }
        if (transaction.getDestinationAccount() != null) {
            response.setDestinationAccountNumber(transaction.getDestinationAccount().getAccountNumber());
        }
        response.setAmount(transaction.getAmount());
        response.setStatus(transaction.getStatus());
        response.setFailureReason(transaction.getFailureReason());
        response.setSourceNewBalance(sourceNewBalance);
        response.setDestinationNewBalance(destinationNewBalance);
        response.setInitiatedBy(transaction.getInitiatedBy());
        response.setCreatedAt(transaction.getCreatedAt());
        return response;
    }
}
