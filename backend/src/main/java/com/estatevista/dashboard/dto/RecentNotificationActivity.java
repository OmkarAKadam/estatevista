package com.estatevista.dashboard.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Generic notification metadata used by buyer and agent dashboard activity.
 *
 * <p>The notification body is deliberately excluded. Dashboard responses never
 * return private message content or a conversation transcript.</p>
 */
public record RecentNotificationActivity(
        UUID id,
        String type,
        String title,
        String resourceType,
        UUID resourceId,
        Instant occurredAt,
        Boolean isRead) {
}
