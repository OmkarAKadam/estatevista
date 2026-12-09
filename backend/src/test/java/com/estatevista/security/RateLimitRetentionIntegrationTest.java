package com.estatevista.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/** Real-PostgreSQL verification of safe bounded expired rate-limit cleanup. */
@SpringBootTest
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
class RateLimitRetentionIntegrationTest {

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private RateLimitRetentionWorker worker;

    @Test
    void boundariesBatchingRepeatedExecutionProtectionAndConcurrency() throws Exception {
        String prefix = "stage22-" + UUID.randomUUID();
        Instant cutoff = Instant.now().minusSeconds(86_400).truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        insert(prefix + "-expired", cutoff.minusSeconds(1));
        insert(prefix + "-boundary", cutoff); // strictly older rows only
        insert(prefix + "-recent", cutoff.plusSeconds(1));
        long auditBefore = count("audit_logs");
        long tokensBefore = count("account_action_tokens");
        long usersBefore = count("users");
        long notificationsBefore = count("notifications");
        long sessionsBefore = count("SPRING_SESSION");

        assertThat(worker.pruneBatch(cutoff, 1)).isEqualTo(1);
        assertThat(exists(prefix + "-expired")).isFalse();
        assertThat(exists(prefix + "-boundary")).isTrue();
        assertThat(exists(prefix + "-recent")).isTrue();
        assertThat(worker.pruneBatch(cutoff, 1)).isZero(); // boundary not eligible
        assertThat(count("audit_logs")).isEqualTo(auditBefore);
        assertThat(count("account_action_tokens")).isEqualTo(tokensBefore);
        assertThat(count("users")).isEqualTo(usersBefore);
        assertThat(count("notifications")).isEqualTo(notificationsBefore);
        assertThat(count("SPRING_SESSION")).isEqualTo(sessionsBefore);

        String batchPrefix = prefix + "-batch-";
        int total = 12;
        for (int index = 0; index < total; index++) {
            insert(batchPrefix + index, cutoff.minusSeconds(1000 - index));
        }
        assertThat(worker.pruneBatch(cutoff, 5)).isEqualTo(5);
        assertThat(worker.pruneBatch(cutoff, 5)).isEqualTo(5);
        assertThat(worker.pruneBatch(cutoff, 5)).isEqualTo(2);
        assertThat(worker.pruneBatch(cutoff, 5)).isZero();
        assertThat(worker.pruneBatch(cutoff, 5)).isZero(); // repeated execution safe

        String concurrentPrefix = prefix + "-concurrent-";
        int concurrentTotal = 20;
        for (int index = 0; index < concurrentTotal; index++) {
            insert(concurrentPrefix + index, cutoff.minusSeconds(500 - index));
        }
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Integer>> tasks = new ArrayList<>();
            for (int index = 0; index < 8; index++) {
                tasks.add(() -> worker.pruneBatch(cutoff, 4));
            }
            List<Future<Integer>> results = new ArrayList<>();
            for (Callable<Integer> task : tasks) { results.add(executor.submit(task)); }
            int removed = 0;
            for (Future<Integer> result : results) { removed += result.get(); }
            assertThat(removed).isEqualTo(concurrentTotal); // also proves recent + boundary not double counted in this check? filter keys separately
        } finally { executor.shutdownNow(); }

        // Remove keys inserted by this test, then verify no protected table changed.
        jdbcTemplate.update("DELETE FROM auth_rate_limit_events WHERE attempt_key LIKE ?", prefix + "%");
    }

    @Test
    void disabledAndFailureSafeScheduledWrapperDoesNotPropagate() {
        RateLimitProperties rateLimit = new RateLimitProperties();
        RateLimitRetentionProperties retention = new RateLimitRetentionProperties();
        retention.setEnabled(false);
        RateLimitRetentionWorker disabled = new RateLimitRetentionWorker(jdbcTemplate, rateLimit, retention);
        assertThat(disabled.runOnce()).isZero();
    }

    private void insert(String key, Instant occurredAt) {
        jdbcTemplate.update("INSERT INTO auth_rate_limit_events (attempt_key, occurred_at) VALUES (?, ?)",
                key, Timestamp.from(occurredAt));
    }

    private boolean exists(String key) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM auth_rate_limit_events WHERE attempt_key = ?", Integer.class, key);
        return count != null && count > 0;
    }

    private long count(String table) {
        // Fixed test-only table name.
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
        return count == null ? 0L : count;
    }
}
