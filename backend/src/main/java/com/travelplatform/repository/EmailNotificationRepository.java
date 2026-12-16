package com.travelplatform.repository;

import com.travelplatform.entity.EmailNotification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EmailNotificationRepository extends JpaRepository<EmailNotification, Long> {

    /** A user's emails, newest first (for the admin dashboard and for checks in tests). */
    List<EmailNotification> findByUserIdOrderByCreatedAtDescIdDesc(Long userId);
}
