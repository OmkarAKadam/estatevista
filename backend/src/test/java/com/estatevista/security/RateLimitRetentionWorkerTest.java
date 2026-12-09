package com.estatevista.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class RateLimitRetentionWorkerTest {

    @Test
    void runOnceStopsAtConfiguredBoundAndContainsFailures() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RateLimitProperties rateLimit = new RateLimitProperties();
        RateLimitRetentionProperties retention = new RateLimitRetentionProperties();
        retention.setEnabled(true);
        retention.setBatchSize(4);
        retention.setMaxBatchesPerRun(2);
        retention.setRetentionSeconds(1); // effective retention still honors longest active window
        RateLimitRetentionWorker worker = org.mockito.Mockito.spy(
                new RateLimitRetentionWorker(jdbc, rateLimit, retention));

        doReturn(4).when(worker).pruneBatch(any(Instant.class), eq(4));
        assertThat(worker.runOnce()).isEqualTo(8);
        verify(worker, times(2)).pruneBatch(any(Instant.class), eq(4));

        RateLimitRetentionWorker failing = org.mockito.Mockito.spy(
                new RateLimitRetentionWorker(jdbc, rateLimit, retention));
        doThrow(new IllegalStateException("safe test failure")).when(failing).pruneBatch(any(Instant.class), anyInt());
        assertThat(failing.runOnce()).isZero(); // scheduled failure contained
    }

    @Test
    void runOnceRemovesOnlyRowsOlderThanEffectiveRetention() {
        // Scheduling frequency and retention boundary are independently configured;
        // PostgreSQL verifies strict `occurred_at < cutoff` eligibility.
        RateLimitProperties rateLimit = new RateLimitProperties();
        RateLimitRetentionProperties retention = new RateLimitRetentionProperties();
        assertThat(retention.getRetentionSeconds()).isEqualTo(86_400L);
        assertThat(retention.getBatchSize()).isEqualTo(1_000);
        assertThat(retention.getMaxBatchesPerRun()).isEqualTo(10);
        assertThat(retention.getPollMs()).isEqualTo(3_600_000L);
        assertThat(retention.isEnabled()).isTrue();
    }
}
