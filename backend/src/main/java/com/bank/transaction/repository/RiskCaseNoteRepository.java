package com.bank.transaction.repository;

import com.bank.transaction.model.RiskCaseNote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RiskCaseNoteRepository extends JpaRepository<RiskCaseNote, Long> {
    List<RiskCaseNote> findByInvestigationIdOrderByCreatedAtDesc(Long investigationId);
}
