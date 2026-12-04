package com.bank.transaction.repository;

import com.bank.transaction.model.SystemAuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SystemAuditLogRepository extends JpaRepository<SystemAuditLog, Long> {
    Page<SystemAuditLog> findAllByOrderByCreatedAtDesc(Pageable pageable);
    List<SystemAuditLog> findAllByOrderByCreatedAtDesc();
}
