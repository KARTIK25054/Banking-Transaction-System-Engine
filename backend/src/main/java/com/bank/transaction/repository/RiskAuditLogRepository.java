package com.bank.transaction.repository;

import com.bank.transaction.model.RiskAuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RiskAuditLogRepository extends JpaRepository<RiskAuditLog, Long> {
    Page<RiskAuditLog> findByBranchIdOrderByCreatedAtDesc(Long branchId, Pageable pageable);
}
