package com.estatevista.notification.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.estatevista.dashboard.dto.RecentNotificationActivity;
import com.estatevista.notification.entity.Notification;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Persistence access for user notifications.
 */
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    /**
     * Bounded recipient-scoped activity projection. The generic notification body
     * is never selected because dashboard activity must not carry message content.
     */
    @Query("""
            select new com.estatevista.dashboard.dto.RecentNotificationActivity(
                n.id, n.type, n.title, n.resourceType, n.resourceId, n.createdAt, n.isRead)
            from Notification n
            where n.recipient.id = :userId
              and n.createdAt >= :since
            order by n.createdAt desc, n.id desc
            """)
    List<RecentNotificationActivity> findRecentActivity(
            @Param("userId") UUID userId,
            @Param("since") Instant since,
            Pageable pageable);
}
