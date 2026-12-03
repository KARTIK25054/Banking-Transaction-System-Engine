package com.bank.transaction.repository;

import com.bank.transaction.model.CustomerRiskProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CustomerRiskProfileRepository extends JpaRepository<CustomerRiskProfile, Long>, JpaSpecificationExecutor<CustomerRiskProfile> {
    Optional<CustomerRiskProfile> findByCustomerId(Long customerId);
    List<CustomerRiskProfile> findByBranchId(Long branchId);
}
