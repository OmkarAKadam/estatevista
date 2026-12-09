package com.estatevista.security;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Bounded cleanup for expired, inactive rate-limit attempts. */
@Validated
@ConfigurationProperties(prefix = "app.rate-limit.retention")
public class RateLimitRetentionProperties {

    private boolean enabled = true;

    /** Requested retention in seconds; never shorter than the longest active window. */
    @Min(1)
    private long retentionSeconds = 86_400L;

    @Min(1)
    private int batchSize = 1_000;

    @Min(1)
    private int maxBatchesPerRun = 10;

    @Min(1000)
    private long pollMs = 3_600_000L;

    @Min(0)
    private long initialDelayMs = 3_600_000L;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public long getRetentionSeconds() {
        return retentionSeconds;
    }

    public void setRetentionSeconds(long retentionSeconds) {
        this.retentionSeconds = retentionSeconds;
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
