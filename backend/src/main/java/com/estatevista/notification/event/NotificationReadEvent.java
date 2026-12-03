package com.estatevista.notification.event;

import java.time.Instant;
import java.util.UUID;

/** Generic single-notification read-state hint. */
public record NotificationReadEvent(
        String eventType,
        UUID id,
        boolean isRead,
        Instant readAt) implements NotificationEvent {
}
