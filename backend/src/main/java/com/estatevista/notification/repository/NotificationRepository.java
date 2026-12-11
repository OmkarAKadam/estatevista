package com.estatevista.notification.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.estatevista.dashboard.dto.RecentNotificationActivity;
import com.estatevista.notification.entity.Notification;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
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

    /** Bounded recipient-owned page with deterministic ordering supplied by the caller. */
    Page<Notification> findByRecipient_Id(UUID recipientId, Pageable pageable);

    /** Recipient-owned page filtered by read state. */
    Page<Notification> findByRecipient_IdAndIsRead(
            UUID recipientId, boolean isRead, Pageable pageable);

    /** Authoritative recipient-owned unread count. */
    long countByRecipient_IdAndIsRead(UUID recipientId, boolean isRead);

    /** Loads a notification only when it belongs to the supplied recipient. */
    Optional<Notification> findByIdAndRecipient_Id(UUID id, UUID recipientId);

    /**
     * Concurrency-safe creation for one logical event and recipient. Conflicts
     * only inspect the unique key and never reveal or overwrite another event.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            insert into notifications (
                id, recipient_id, type, title, body, resource_type, resource_id,
                is_read, read_at, created_at, event_key)
            values (
                :id, :recipientId, :type, :title, :body, :resourceType, :resourceId,
                false, null, current_timestamp, :eventKey)
            on conflict (recipient_id, event_key) do nothing
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("id") UUID id,
            @Param("recipientId") UUID recipientId,
            @Param("type") String type,
            @Param("title") String title,
            @Param("body") String body,
            @Param("resourceType") String resourceType,
            @Param("resourceId") UUID resourceId,
            @Param("eventKey") String eventKey);

    /**
     * Deletes at most {@code batchSize} expired read notifications. Unread
     * and protected rows are never eligible. FOR UPDATE SKIP LOCKED plus
     * repeated selection keeps concurrent pruning and read operations safe;
     * no other table is touched.
     */
    @Modifying
    @Query(value = """
            with doomed as (
                select id
                from notifications
                where is_read = true
                  and read_at is not null
                  and read_at < :cutoff
                order by read_at asc, id asc
                limit :batchSize
                for update skip locked
            )
            delete from notifications n
            using doomed d
            where n.id = d.id
            """, nativeQuery = true)
    int deleteExpiredReadBatch(
            @Param("cutoff") Instant cutoff,
            @Param("batchSize") int batchSize);

    boolean existsByIdAndRecipient_Id(UUID id, UUID recipientId);

    boolean existsByIdAndRecipient_IdAndResourceId(UUID id, UUID recipientId, UUID resourceId);

    boolean existsByIdAndRecipient_IdAndResourceIdAndTypeAndResourceType(
            UUID id, UUID recipientId, UUID resourceId, String type, String resourceType);

    /**
     * Idempotent individual read transition. The first committed timestamp wins
     * because already-read rows are excluded and existing timestamps are retained.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            update notifications
               set is_read = true, read_at = coalesce(read_at, :now)
             where id = :id
               and recipient_id = :recipientId
               and is_read = false
            """, nativeQuery = true)
    int markOneReadIfUnread(
            @Param("id") UUID id,
            @Param("recipientId") UUID recipientId,
            @Param("now") Instant now);

    /**
     * Atomic bulk transition over unread rows visible when the statement starts.
     * Notifications committed later remain unread and are recovered through REST.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            update notifications
               set is_read = true, read_at = coalesce(read_at, :now)
             where recipient_id = :recipientId
               and is_read = false
            """, nativeQuery = true)
    int markAllUnreadRead(
            @Param("recipientId") UUID recipientId,
            @Param("now") Instant now);
}
