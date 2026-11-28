package com.estatevista.notification.dto;

import com.estatevista.notification.entity.Notification;

/** Maps persistence entities to the fixed REST representation. */
public final class NotificationResponseMapper {

    private NotificationResponseMapper() {
    }

    public static NotificationResponse toResponse(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getTitle(),
                notification.getBody(),
                notification.getResourceType(),
                notification.getResourceId(),
                notification.getIsRead(),
                notification.getReadAt(),
                notification.getCreatedAt());
    }
}
