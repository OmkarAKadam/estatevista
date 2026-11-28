package com.estatevista.notification.event;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Generic creation hint; private notification body text is deliberately absent. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record NotificationCreatedEvent(
        String eventType,
        UUID id,
        String notificationType,
        String title,
        String resourceType,
        UUID resourceId,
        boolean isRead,
        Instant createdAt) implements NotificationEvent {
}
