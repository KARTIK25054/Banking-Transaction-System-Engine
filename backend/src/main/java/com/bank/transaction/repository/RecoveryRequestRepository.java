package com.bank.transaction.repository;

import com.bank.transaction.model.RecoveryRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RecoveryRequestRepository extends JpaRepository<RecoveryRequest, Long> {
    Optional<RecoveryRequest> findByRequestRef(String requestRef);
    List<RecoveryRequest> findAllByOrderByCreatedAtDesc();
    long countByStatus(String status);
}
