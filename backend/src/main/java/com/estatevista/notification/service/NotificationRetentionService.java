package com.estatevista.notification.service;

import java.time.Instant;

import com.estatevista.notification.repository.NotificationRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** One bounded, recipient-agnostic but notification-only retention transaction. */
@Service
public class NotificationRetentionService {

    private final NotificationRepository notifications;

    public NotificationRetentionService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    /**
     * Removes at most {@code batchSize} eligible read notifications. Eligibility
     * is intentionally rechecked in PostgreSQL; no other entity is loaded or
     * changed and no read state or recipient isolation field is modified.
     */
    @Transactional
    public int pruneBatch(Instant cutoff, int batchSize) {
        if (cutoff == null) {
            throw new IllegalArgumentException("cutoff is required");
        }
        if (batchSize < 1) {
            throw new IllegalArgumentException("batchSize must be positive");
        }
        return notifications.deleteExpiredReadBatch(cutoff, batchSize);
    }
}
