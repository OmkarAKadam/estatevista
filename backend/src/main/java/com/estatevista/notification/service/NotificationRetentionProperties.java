package com.estatevista.notification.service;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Conservative bounded retention controls for read notifications. */
@Validated
@ConfigurationProperties(prefix = "app.notification-retention")
public class NotificationRetentionProperties {

    /** Retention can be disabled; no rows are removed while disabled. */
    private boolean enabled = true;

    /** Days after a notification was read that it may be pruned. */
    @Min(1)
    private int retentionDays = 365;

    /** Maximum rows removed by one database transaction. */
    @Min(1)
    private int batchSize = 500;

    /** Maximum batches claimed by one scheduled run. */
    @Min(1)
    private int maxBatchesPerRun = 10;

    /** Fixed delay between scheduled runs, in milliseconds. */
    @Min(1000)
    private long pollMs = 3_600_000L;

    /** Initial delay after application startup, in milliseconds. */
    @Min(0)
    private long initialDelayMs = 3_600_000L;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getRetentionDays() {
        return retentionDays;
    }

    public void setRetentionDays(int retentionDays) {
        this.retentionDays = retentionDays;
    }

    public int getBatchSize() {
        return batchSize;
    }

    public void setBatchSize(int batchSize) {
        this.batchSize = batchSize;
    }

    public int getMaxBatchesPerRun() {
        return maxBatchesPerRun;
    }

    public void setMaxBatchesPerRun(int maxBatchesPerRun) {
        this.maxBatchesPerRun = maxBatchesPerRun;
    }

    public long getPollMs() {
        return pollMs;
    }

    public void setPollMs(long pollMs) {
        this.pollMs = pollMs;
    }

    public long getInitialDelayMs() {
        return initialDelayMs;
    }

    public void setInitialDelayMs(long initialDelayMs) {
        this.initialDelayMs = initialDelayMs;
    }
}
