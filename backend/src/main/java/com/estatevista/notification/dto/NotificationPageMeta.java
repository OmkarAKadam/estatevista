package com.estatevista.notification.dto;

import org.springframework.data.domain.Page;

/** Bounded pagination metadata; a sibling of {@code data}, never nested in it. */
public record NotificationPageMeta(
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext,
        boolean hasPrevious) {

    public static NotificationPageMeta from(Page<?> page) {
        return new NotificationPageMeta(
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.hasNext(),
                page.hasPrevious());
    }
}
