package com.bank.transaction.repository;

import com.bank.transaction.model.PrivilegedAccessRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PrivilegedAccessRequestRepository extends JpaRepository<PrivilegedAccessRequest, Long> {
    Optional<PrivilegedAccessRequest> findByRequestRef(String requestRef);
    List<PrivilegedAccessRequest> findAllByOrderByCreatedAtDesc();
    long countByStatus(String status);
}
