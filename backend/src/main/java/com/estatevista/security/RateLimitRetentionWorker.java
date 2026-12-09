package com.estatevista.security;

import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Bounded global cleanup for stale rate-limit attempts.
 *
 * <p>Only {@code auth_rate_limit_events} rows are eligible. Retention is at
 * least the longest configured active window, so removing an expired row cannot
 * weaken a currently possible rejection. Pending security audit records,
 * replay-prevention records, tokens and all other tables are untouched.</p>
 */
@Component
public class RateLimitRetentionWorker {

    private static final Logger log = LoggerFactory.getLogger(RateLimitRetentionWorker.class);
    private static final String OPERATION = "rate_limit_retention";

    private static final String DELETE_EXPIRED_BATCH = """
            with doomed as (
                select id
                from auth_rate_limit_events
                where occurred_at < ?
                order by occurred_at asc, id asc
                limit ?
                for update skip locked
            )
            delete from auth_rate_limit_events event
            using doomed
            where event.id = doomed.id
            """;

    private final JdbcTemplate jdbcTemplate;
    private final RateLimitProperties rateLimitProperties;
    private final RateLimitRetentionProperties retentionProperties;

    public RateLimitRetentionWorker(
            JdbcTemplate jdbcTemplate,
            RateLimitProperties rateLimitProperties,
            RateLimitRetentionProperties retentionProperties) {
        this.jdbcTemplate = jdbcTemplate;
        this.rateLimitProperties = rateLimitProperties;
        this.retentionProperties = retentionProperties;
    }

    @Scheduled(
            fixedDelayString = "${app.rate-limit.retention.poll-ms:3600000}",
            initialDelayString = "${app.rate-limit.retention.initial-delay-ms:3600000}")
    public void scheduledPrune() {
        runOnce();
    }

    /** Runs one bounded cleanup pass. */
    public int runOnce() {
        if (!retentionProperties.isEnabled() || !rateLimitProperties.isEnabled()) {
            log.debug("event={} outcome=disabled", OPERATION);
            return 0;
        }
        int removedTotal = 0;
        int batchSize = Math.max(1, retentionProperties.getBatchSize());
        int maxBatches = Math.max(1, retentionProperties.getMaxBatchesPerRun());
        long retentionSeconds = effectiveRetentionSeconds();
        Instant cutoff = Instant.now().minusSeconds(retentionSeconds);
        try {
            for (int batch = 0; batch < maxBatches; batch++) {
                int removed = pruneBatch(cutoff, batchSize);
                removedTotal += removed;
                if (removed < batchSize) {
                    break;
                }
            }
            if (removedTotal > 0) {
                log.info("event={} outcome=success removedCount={} retentionSeconds={} batchSize={} maxBatchesPerRun={}",
                        OPERATION, removedTotal, retentionSeconds, batchSize, maxBatches);
            } else {
                log.debug("event={} outcome=no_eligible_rows retentionSeconds={}",
                        OPERATION, retentionSeconds);
            }
        } catch (RuntimeException exception) {
            log.warn("event={} outcome=failed removedBeforeFailure={} error={}",
                    OPERATION, removedTotal, exception.getClass().getSimpleName());
        }
        return removedTotal;
    }

    public int pruneBatch(Instant cutoff, int batchSize) {
        if (cutoff == null || batchSize < 1) {
            throw new IllegalArgumentException("cutoff and positive batchSize are required");
        }
        return jdbcTemplate.update(DELETE_EXPIRED_BATCH, java.sql.Timestamp.from(cutoff), batchSize);
    }

    private long effectiveRetentionSeconds() {
        return Math.max(
                Math.max(1L, retentionProperties.getRetentionSeconds()),
                longestActiveWindowSeconds());
    }

    private long longestActiveWindowSeconds() {
        List<Integer> windows = List.of(
                rateLimitProperties.getLogin().getWindowSeconds(),
                rateLimitProperties.getRegistration().getWindowSeconds(),
                rateLimitProperties.getImageUpload().getWindowSeconds(),
                rateLimitProperties.getPublicSearch().getWindowSeconds(),
                rateLimitProperties.getPropertyDetail().getWindowSeconds(),
                rateLimitProperties.getAuthenticatedApi().getWindowSeconds(),
                rateLimitProperties.getAdminMutation().getWindowSeconds(),
                rateLimitProperties.getAccountActivation().getWindowSeconds(),
                rateLimitProperties.getFavoriteMutation().getWindowSeconds(),
                rateLimitProperties.getInquirySubmissionBurst().getWindowSeconds(),
                rateLimitProperties.getInquirySubmissionSustained().getWindowSeconds(),
                rateLimitProperties.getWsConnectionAttempt().getWindowSeconds(),
                rateLimitProperties.getWsMessageUser().getWindowSeconds(),
                rateLimitProperties.getWsMessageConversation().getWindowSeconds());
        return windows.stream().mapToInt(value -> Math.max(1, value)).max().orElse(1);
    }
}
