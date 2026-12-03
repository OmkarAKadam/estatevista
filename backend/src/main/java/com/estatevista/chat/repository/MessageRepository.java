package com.estatevista.chat.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.estatevista.chat.entity.Message;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Persistence access for conversation messages.
 *
 * <p>Cursor predicates use the approved {@code (sent_at, id)} tie-breaker so
 * page boundaries remain stable when several commits share one timestamp.</p>
 */
public interface MessageRepository extends JpaRepository<Message, UUID> {

    /** The V19 uniqueness authority for explicit client retries. */
    Optional<Message> findByConversationIdAndSenderIdAndIdempotencyKey(
            UUID conversationId, UUID senderId, UUID idempotencyKey);

    /** Cursor validation requires the encoded identity to exist in this conversation. */
    Optional<Message> findByConversationIdAndId(UUID conversationId, UUID messageId);

    /** Most recent visible message for conversation summaries. */
    Optional<Message> findFirstByConversationIdAndDeletedAtIsNullOrderBySentAtDescIdDesc(
            UUID conversationId);

    /** Latest persisted ordering position, read by the serialized send transaction. */
    @Query("""
            select max(m.sentAt) from Message m
            where m.conversation.id = :conversationId
            """)
    Optional<Instant> findLatestSentAt(@Param("conversationId") UUID conversationId);

    /** Newest page or an older page relative to an opaque cursor. */
    @Query("""
            select m from Message m
            where m.conversation.id = :conversationId
              and m.deletedAt is null
              and (
                :before = false
                or m.sentAt < :sentAt
                or (m.sentAt = :sentAt and m.id < :messageId)
              )
            order by m.sentAt desc, m.id desc
            """)
    List<Message> findLatestPage(
            @Param("conversationId") UUID conversationId,
            @Param("before") boolean before,
            @Param("sentAt") Instant sentAt,
            @Param("messageId") UUID messageId,
            Pageable pageable);

    /** Reconnection recovery page: messages newer than an opaque cursor. */
    @Query("""
            select m from Message m
            where m.conversation.id = :conversationId
              and m.deletedAt is null
              and (m.sentAt > :sentAt or (m.sentAt = :sentAt and m.id > :messageId))
            order by m.sentAt desc, m.id desc
            """)
    List<Message> findAfterPage(
            @Param("conversationId") UUID conversationId,
            @Param("sentAt") Instant sentAt,
            @Param("messageId") UUID messageId,
            Pageable pageable);

    /** Unread messages after a known viewed position, excluding the viewer's own. */
    @Query("""
            select count(m) from Message m
            where m.conversation.id = :conversationId
              and m.deletedAt is null
              and m.sender.id <> :userId
              and (
                m.sentAt > :sentAt
                or (m.sentAt = :sentAt and m.id > :messageId)
              )
            """)
    long countUnreadAfter(
            @Param("conversationId") UUID conversationId,
            @Param("userId") UUID userId,
            @Param("sentAt") Instant sentAt,
            @Param("messageId") UUID messageId);

    /** Unread messages when the participant has not advanced a read state. */
    @Query("""
            select count(m) from Message m
            where m.conversation.id = :conversationId
              and m.deletedAt is null
              and m.sender.id <> :userId
            """)
    long countUnread(@Param("conversationId") UUID conversationId, @Param("userId") UUID userId);

    /**
     * Set-based dashboard aggregate over all buyer conversations. A conversation
     * without a read-state row contributes zero. An initialized row without a
     * position counts every visible incoming message.
     */
    @Query(value = """
            select count(*)
            from messages m
            join conversations c on c.id = m.conversation_id
            join conversation_read_states s
              on s.conversation_id = c.id and s.user_id = :userId
            left join messages lr
              on lr.id = s.last_read_message_id and lr.conversation_id = c.id
            where c.buyer_id = :userId
              and m.deleted_at is null
              and m.sender_id <> :userId
              and (s.last_read_message_id is null or m.sent_at > lr.sent_at
                   or (m.sent_at = lr.sent_at and m.id > lr.id))
            """, nativeQuery = true)
    long countUnreadForBuyerConversations(@Param("userId") UUID userId);

    /** Agent-side counterpart scoped by immutable conversation assignment. */
    @Query(value = """
            select count(*)
            from messages m
            join conversations c on c.id = m.conversation_id
            join conversation_read_states s
              on s.conversation_id = c.id and s.user_id = :userId
            left join messages lr
              on lr.id = s.last_read_message_id and lr.conversation_id = c.id
            where c.assigned_agent_id = :userId
              and m.deleted_at is null
              and m.sender_id <> :userId
              and (s.last_read_message_id is null or m.sent_at > lr.sent_at
                   or (m.sent_at = lr.sent_at and m.id > lr.id))
            """, nativeQuery = true)
    long countUnreadForAgentConversations(@Param("userId") UUID userId);
}
