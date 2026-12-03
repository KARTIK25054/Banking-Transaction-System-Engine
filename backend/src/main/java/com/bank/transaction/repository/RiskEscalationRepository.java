package com.bank.transaction.repository;

import com.bank.transaction.model.RiskEscalation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RiskEscalationRepository extends JpaRepository<RiskEscalation, Long> {
    List<RiskEscalation> findByBranchIdOrderByCreatedAtDesc(Long branchId);
}
