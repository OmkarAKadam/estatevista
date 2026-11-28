package com.estatevista.notification.dto;

import java.util.List;

import com.estatevista.notification.entity.Notification;

import org.springframework.data.domain.Page;

/** Fixed collection envelope for recipient-owned notifications. */
public record NotificationPageResponse(
        boolean success,
        List<NotificationResponse> data,
        NotificationPageMeta meta) {

    public static NotificationPageResponse of(Page<Notification> page) {
        List<NotificationResponse> data = page.getContent().stream()
                .map(NotificationResponseMapper::toResponse)
                .toList();
        return new NotificationPageResponse(true, data, NotificationPageMeta.from(page));
    }
}
