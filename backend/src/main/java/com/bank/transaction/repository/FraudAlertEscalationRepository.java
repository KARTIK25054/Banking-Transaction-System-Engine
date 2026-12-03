package com.bank.transaction.repository;

import com.bank.transaction.model.FraudAlertEscalation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FraudAlertEscalationRepository extends JpaRepository<FraudAlertEscalation, Long> {

    List<FraudAlertEscalation> findByBranchIdOrderByCreatedAtDesc(Long branchId);

    List<FraudAlertEscalation> findByFraudAlertIdOrderByCreatedAtDesc(Long fraudAlertId);
}
