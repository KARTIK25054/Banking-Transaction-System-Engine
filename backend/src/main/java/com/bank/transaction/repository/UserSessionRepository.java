package com.bank.transaction.repository;

import com.bank.transaction.model.UserSession;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserSessionRepository extends JpaRepository<UserSession, Long> {
    Optional<UserSession> findBySessionId(String sessionId);
    List<UserSession> findByUserIdAndStatusOrderByIssuedAtDesc(Long userId, String status);
    List<UserSession> findByStatusAndExpiresAtAfterOrderByIssuedAtDesc(String status, OffsetDateTime now);
    Page<UserSession> findAllByOrderByIssuedAtDesc(Pageable pageable);
    long countByStatusAndExpiresAtAfter(String status, OffsetDateTime now);
}
