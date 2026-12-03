package com.bank.transaction.repository;

import com.bank.transaction.model.BranchApprovalRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BranchApprovalRequestRepository extends JpaRepository<BranchApprovalRequest, Long>, JpaSpecificationExecutor<BranchApprovalRequest> {

    Optional<BranchApprovalRequest> findByApprovalRef(String approvalRef);

    List<BranchApprovalRequest> findByBranchIdOrderByCreatedAtDesc(Long branchId);

    long countByBranchIdAndStatusIn(Long branchId, List<String> statuses);
}
