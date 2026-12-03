package com.bank.transaction.repository;

import com.bank.transaction.model.RiskRuleChangeRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RiskRuleChangeRequestRepository extends JpaRepository<RiskRuleChangeRequest, Long> {
    Optional<RiskRuleChangeRequest> findByRequestRef(String requestRef);
    List<RiskRuleChangeRequest> findByBranchIdOrderByCreatedAtDesc(Long branchId);
    List<RiskRuleChangeRequest> findAllByOrderByCreatedAtDesc();
}
