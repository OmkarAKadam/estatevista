package com.estatevista.notification.event;

import java.time.Instant;
import java.util.UUID;

import com.estatevista.notification.entity.Notification;

/**
 * Minimal realtime notification event family.
 *
 * <p>No event carries a notification body, message content, sender identity,
 * recipient identity, credential, cookie, or token. REST remains authoritative.</p>
 */
public sealed interface NotificationEvent
        permits NotificationCreatedEvent, NotificationReadEvent, NotificationsReadAllEvent {

    String eventType();

    static NotificationCreatedEvent created(Notification notification) {
        return new NotificationCreatedEvent(
                NotificationContract.EVENT_CREATED,
                notification.getId(),
                notification.getType(),
                notification.getTitle(),
                notification.getResourceType(),
                notification.getResourceId(),
                Boolean.TRUE.equals(notification.getIsRead()),
                notification.getCreatedAt());
    }

    static NotificationReadEvent read(UUID notificationId, Instant readAt) {
        return new NotificationReadEvent(
                NotificationContract.EVENT_READ, notificationId, true, readAt);
    }

    static NotificationsReadAllEvent readAll(int updatedCount, Instant readAt) {
        return new NotificationsReadAllEvent(
                NotificationContract.EVENT_READ_ALL, updatedCount, readAt);
    }
}
