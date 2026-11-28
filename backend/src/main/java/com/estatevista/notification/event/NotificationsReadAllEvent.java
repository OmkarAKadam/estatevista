package com.estatevista.notification.event;

import java.time.Instant;

/**
 * Bulk-read recovery hint. No notification identifiers are broadcast; each
 * connection refetches authoritative REST state after receiving this event.
 */
public record NotificationsReadAllEvent(
        String eventType,
        int updatedCount,
        Instant readAt) implements NotificationEvent {
}
