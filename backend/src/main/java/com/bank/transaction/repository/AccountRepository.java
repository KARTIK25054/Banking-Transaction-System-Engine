package com.bank.transaction.repository;

import com.bank.transaction.model.Account;
import com.bank.transaction.model.AccountStatus;
import jakarta.persistence.LockModeType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface AccountRepository extends JpaRepository<Account, Long>, JpaSpecificationExecutor<Account> {

    Optional<Account> findByAccountNumber(String accountNumber);

    List<Account> findByBranchId(Long branchId);

    default Page<Account> searchBranchAccounts(Long branchId, AccountStatus status, String q, Pageable pageable) {
        Specification<Account> spec = (root, cq, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (branchId != null) {
                p.add(cb.equal(root.get("branch").get("id"), branchId));
            }
            if (status != null) {
                p.add(cb.equal(root.get("status"), status));
            }
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.trim().toLowerCase() + "%";
                p.add(cb.or(
                        cb.like(cb.lower(root.get("accountNumber")), pattern),
                        cb.like(cb.lower(root.get("customer").get("customerNumber")), pattern),
                        cb.like(cb.lower(cb.concat(cb.concat(root.get("customer").get("firstName"), " "),
                                root.get("customer").get("lastName"))), pattern)
                ));
            }
            return cb.and(p.toArray(new Predicate[0]));
        };
        return findAll(spec, pageable);
    }

    @Query("SELECT a.id FROM Account a WHERE a.accountNumber = :accountNumber")
    Optional<Long> findIdByAccountNumber(@Param("accountNumber") String accountNumber);

    List<Account> findByCustomerId(Long customerId);

    List<Account> findByStatus(AccountStatus status);

    boolean existsByAccountNumber(String accountNumber);

    /**
     * Acquires an explicit pessimistic write lock (SELECT ... FOR UPDATE) on a single account.
     * Guarantees atomic reads and mutations during concurrent transaction execution.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a WHERE a.accountNumber = :accountNumber")
    Optional<Account> findByAccountNumberWithPessimisticLock(@Param("accountNumber") String accountNumber);

    /**
     * Acquires an explicit pessimistic write lock (SELECT ... FOR UPDATE) by Account ID.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a WHERE a.id = :id")
    Optional<Account> findByIdWithPessimisticLock(@Param("id") Long id);

    /**
     * Acquires pessimistic locks on accounts in deterministic ascending ID order to prevent deadlocks.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a WHERE a.id IN (:ids) ORDER BY a.id ASC")
    List<Account> findByIdsWithPessimisticLockSorted(@Param("ids") Collection<Long> ids);
}
