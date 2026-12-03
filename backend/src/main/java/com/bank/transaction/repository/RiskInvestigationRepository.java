package com.bank.transaction.repository;

import com.bank.transaction.model.RiskInvestigation;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public interface RiskInvestigationRepository extends JpaRepository<RiskInvestigation, Long>, JpaSpecificationExecutor<RiskInvestigation> {
    Optional<RiskInvestigation> findByCaseId(String caseId);

    default Page<RiskInvestigation> searchCases(Long branchId, String assignedAnalyst, String status, String severity, String q, Pageable pageable) {
        Specification<RiskInvestigation> spec = (root, cq, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (branchId != null) {
                p.add(cb.equal(root.get("branch").get("id"), branchId));
            }
            if (assignedAnalyst != null && !assignedAnalyst.isBlank()) {
                p.add(cb.equal(root.get("assignedAnalyst"), assignedAnalyst.trim()));
            }
            if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
                p.add(cb.equal(root.get("status"), status.trim().toUpperCase()));
            }
            if (severity != null && !severity.isBlank() && !"ALL".equalsIgnoreCase(severity)) {
                p.add(cb.equal(cb.upper(root.get("severity").as(String.class)), severity.trim().toUpperCase()));
            }
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.trim().toLowerCase() + "%";
                p.add(cb.or(
                        cb.like(cb.lower(root.get("caseId")), pattern),
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("linkedTransactionId"), "")), pattern)
                ));
            }
            return cb.and(p.toArray(new Predicate[0]));
        };
        Pageable sorted = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "createdAt"));
        return findAll(spec, sorted);
    }
}
