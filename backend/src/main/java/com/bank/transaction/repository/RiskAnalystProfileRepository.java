package com.bank.transaction.repository;

import com.bank.transaction.model.RiskAnalystProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RiskAnalystProfileRepository extends JpaRepository<RiskAnalystProfile, Long> {
    @Query("SELECT p FROM RiskAnalystProfile p JOIN FETCH p.user u JOIN FETCH p.branch b WHERE u.username = :username")
    Optional<RiskAnalystProfile> findByUsernameWithDetails(@Param("username") String username);

    List<RiskAnalystProfile> findByBranchId(Long branchId);
}
