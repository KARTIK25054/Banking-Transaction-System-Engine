package com.bank.transaction.repository;

import com.bank.transaction.model.SecurityIncident;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SecurityIncidentRepository extends JpaRepository<SecurityIncident, Long> {
    Optional<SecurityIncident> findByIncidentId(String incidentId);
    List<SecurityIncident> findAllByOrderByCreatedAtDesc();
    long countByStatusIn(List<String> statuses);
}
