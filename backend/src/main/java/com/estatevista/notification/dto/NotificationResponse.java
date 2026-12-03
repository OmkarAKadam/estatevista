package com.estatevista.notification.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Fixed recipient-visible notification representation.
 *
 * <p>The generic body is intentionally included here because this is the
 * owner-scoped REST contract. It is excluded from dashboard activity and from
 * every realtime event.</p>
 */
public record NotificationResponse(
        UUID id,
        String type,
        String title,
        String body,
        String resourceType,
        UUID resourceId,
        Boolean isRead,
        Instant readAt,
        Instant createdAt) {
}
