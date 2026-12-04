package com.bank.transaction.repository;

import com.bank.transaction.model.ConfigurationChangeRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ConfigurationChangeRequestRepository extends JpaRepository<ConfigurationChangeRequest, Long> {
    Optional<ConfigurationChangeRequest> findByRequestRef(String requestRef);
    List<ConfigurationChangeRequest> findAllByOrderByCreatedAtDesc();
    long countByStatus(String status);
}
