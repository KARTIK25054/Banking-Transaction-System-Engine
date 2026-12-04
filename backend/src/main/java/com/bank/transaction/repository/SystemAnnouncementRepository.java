package com.bank.transaction.repository;

import com.bank.transaction.model.SystemAnnouncement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SystemAnnouncementRepository extends JpaRepository<SystemAnnouncement, Long> {
    Optional<SystemAnnouncement> findByAnnouncementId(String announcementId);
    List<SystemAnnouncement> findAllByOrderByCreatedAtDesc();
    List<SystemAnnouncement> findByActiveTrueOrderByStartsAtDesc();
}
