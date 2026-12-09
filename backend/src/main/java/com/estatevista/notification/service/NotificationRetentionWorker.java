package com.estatevista.notification.service;

import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Bounded scheduled pruning for old read notifications.
 *
 * <p>Failures are logged without user, recipient, resource or content details
 * and never propagated to unrelated application work. Each batch is committed
 * independently; already completed batches remain safe if a later batch fails.
 * Repeated runs are idempotent. Disabled runs do nothing. Unread notifications
 * and read notifications without a read timestamp are never eligible.</p>
 */
@Component
public class NotificationRetentionWorker {

    private static final Logger log = LoggerFactory.getLogger(NotificationRetentionWorker.class);
    private static final String OPERATION = "notification_retention";

    private final NotificationRetentionService retention;
    private final NotificationRetentionProperties properties;

    public NotificationRetentionWorker(
            NotificationRetentionService retention,
            NotificationRetentionProperties properties) {
        this.retention = retention;
        this.properties = properties;
    }

    @Scheduled(
            fixedDelayString = "${app.notification-retention.poll-ms:3600000}",
            initialDelayString = "${app.notification-retention.initial-delay-ms:3600000}")
    public void scheduledPrune() {
        runOnce();
    }

    /** Runs one bounded cleanup pass; exposed for deterministic verification. */
    public int runOnce() {
        if (!properties.isEnabled()) {
            log.debug("event={} outcome=disabled", OPERATION);
            return 0;
        }

        int removedTotal = 0;
        int batchSize = Math.max(1, properties.getBatchSize());
        int maxBatches = Math.max(1, properties.getMaxBatchesPerRun());
        int retentionDays = Math.max(1, properties.getRetentionDays());
        Instant cutoff = Instant.now().minus(Duration.ofDays(retentionDays));
        try {
            for (int batch = 0; batch < maxBatches; batch++) {
                int removed = retention.pruneBatch(cutoff, batchSize);
                removedTotal += removed;
                if (removed < batchSize) {
                    break;
                }
            }
            if (removedTotal > 0) {
                log.info("event={} outcome=success removedCount={} retentionDays={} batchSize={} maxBatchesPerRun={}",
                        OPERATION, removedTotal, retentionDays, batchSize, maxBatches);
            } else {
                log.debug("event={} outcome=no_eligible_rows retentionDays={}",
                        OPERATION, retentionDays);
            }
        } catch (RuntimeException exception) {
            log.warn("event={} outcome=failed removedBeforeFailure={} error={}",
                    OPERATION, removedTotal, exception.getClass().getSimpleName());
        }
        return removedTotal;
    }
}
