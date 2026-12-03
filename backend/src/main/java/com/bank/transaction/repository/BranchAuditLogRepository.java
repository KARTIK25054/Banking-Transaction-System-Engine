package com.bank.transaction.repository;

import com.bank.transaction.model.BranchAuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface BranchAuditLogRepository extends JpaRepository<BranchAuditLog, Long>, JpaSpecificationExecutor<BranchAuditLog> {

    Page<BranchAuditLog> findByBranchIdOrderByCreatedAtDesc(Long branchId, Pageable pageable);
}
