package com.bank.transaction.repository;

import com.bank.transaction.model.BranchManagerProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BranchManagerProfileRepository extends JpaRepository<BranchManagerProfile, Long> {

    @Query("SELECT p FROM BranchManagerProfile p JOIN FETCH p.user u JOIN FETCH p.branch b WHERE u.username = :username")
    Optional<BranchManagerProfile> findByUsernameWithDetails(@Param("username") String username);

    @Query("SELECT p FROM BranchManagerProfile p JOIN FETCH p.user u JOIN FETCH p.branch b WHERE b.id = :branchId")
    List<BranchManagerProfile> findByBranchIdWithDetails(@Param("branchId") Long branchId);
}
