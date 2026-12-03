package com.bank.transaction.repository;

import com.bank.transaction.model.RiskEvidence;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RiskEvidenceRepository extends JpaRepository<RiskEvidence, Long> {
    Optional<RiskEvidence> findByEvidenceId(String evidenceId);
    List<RiskEvidence> findByInvestigationIdOrderByUploadedAtDesc(Long investigationId);
}
