package com.bank.transaction.repository;

import com.bank.transaction.model.SystemAdminProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SystemAdminProfileRepository extends JpaRepository<SystemAdminProfile, Long> {
    @Query("SELECT s FROM SystemAdminProfile s JOIN FETCH s.user u WHERE u.username = :username")
    Optional<SystemAdminProfile> findByUsernameWithUser(@Param("username") String username);

    Optional<SystemAdminProfile> findByUserId(Long userId);
    List<SystemAdminProfile> findAllByOrderByAdminIdAsc();
}
