package com.estatevista.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.estatevista.notification.service.NotificationRetentionProperties;
import com.estatevista.notification.service.NotificationRetentionService;
import com.estatevista.notification.service.NotificationRetentionWorker;
import com.estatevista.user.entity.AccountStatus;
import com.estatevista.user.entity.Role;
import com.estatevista.user.entity.User;
import com.estatevista.user.repository.RoleRepository;
import com.estatevista.user.repository.UserRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/** Real-PostgreSQL verification of conservative bounded notification retention. */
@SpringBootTest
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
class NotificationRetentionIntegrationTest {

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private NotificationRetentionService retentionService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;

    private UUID recipientId;
    private UUID otherRecipientId;

    @BeforeEach
    void createRecipients() {
        recipientId = persistUser("retention-a");
        otherRecipientId = persistUser("retention-b");
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM notifications WHERE recipient_id IN (?, ?)", recipientId, otherRecipientId);
        jdbcTemplate.update("DELETE FROM users WHERE id IN (?, ?)", recipientId, otherRecipientId);
    }

    @Test
    void retentionBoundaryProtectedRowsBatchProcessingAndRepeatedExecution() {
        Instant cutoff = Instant.now().minusSeconds(60).truncatedTo(ChronoUnit.MICROS);
        UUID expired = insertNotification(recipientId, true, cutoff.minusSeconds(1), "expired");
        UUID atBoundary = insertNotification(recipientId, true, cutoff, "at-boundary");
        UUID recent = insertNotification(recipientId, true, cutoff.plusSeconds(1), "recent");
        UUID unreadOld = insertNotification(recipientId, false, null, "unread-old");
        jdbcTemplate.update(
                "UPDATE notifications SET created_at = ? WHERE id = ?",
                Timestamp.from(cutoff.minus(365, ChronoUnit.DAYS)), unreadOld);
        UUID readWithoutTimestamp = insertNotification(recipientId, true, null, "read-without-timestamp");
        jdbcTemplate.update("UPDATE notifications SET read_at = NULL WHERE id = ?", readWithoutTimestamp);

        long usersBefore = tableCount("users");
        long propertiesBefore = tableCount("properties");
        long inquiriesBefore = tableCount("inquiries");
        long conversationsBefore = tableCount("conversations");
        long messagesBefore = tableCount("messages");
        long auditBefore = tableCount("audit_logs");

        assertThat(retentionService.pruneBatch(cutoff, 1)).isEqualTo(1);
        assertThat(exists(expired)).isFalse();
        assertThat(exists(atBoundary)).isTrue();
        assertThat(retentionService.pruneBatch(cutoff, 100)).isZero();
        assertThat(exists(atBoundary)).isTrue();
        assertThat(exists(recent)).isTrue();
        assertThat(exists(unreadOld)).isTrue();
        assertThat(exists(readWithoutTimestamp)).isTrue();

        assertThat(tableCount("users")).isEqualTo(usersBefore);
        assertThat(tableCount("properties")).isEqualTo(propertiesBefore);
        assertThat(tableCount("inquiries")).isEqualTo(inquiriesBefore);
        assertThat(tableCount("conversations")).isEqualTo(conversationsBefore);
        assertThat(tableCount("messages")).isEqualTo(messagesBefore);
        assertThat(tableCount("audit_logs")).isEqualTo(auditBefore);
    }

    @Test
    void pruningOneRecipientCannotRemoveAnotherRecipientsProtectedRows() {
        Instant oldReadAt = Instant.now().minus(400, ChronoUnit.DAYS);
        insertNotification(recipientId, true, oldReadAt, "a-expired");
        UUID otherUnread = insertNotification(otherRecipientId, false, null, "b-unread");
        UUID otherRecent = insertNotification(otherRecipientId, true, Instant.now(), "b-recent");

        assertThat(retentionService.pruneBatch(Instant.now().minus(1, ChronoUnit.DAYS), 100))
                .isEqualTo(1);
        assertThat(exists(otherUnread)).isTrue();
        assertThat(exists(otherRecent)).isTrue();
        assertThat(countFor(otherRecipientId)).isEqualTo(2);
    }

    @Test
    void fullPassProcessesOnlyCompleteBoundedBatchesAndCanRunRepeatedlyAndBeDisabled() {
        Instant old = Instant.now().minus(400, ChronoUnit.DAYS);
        List<UUID> ids = new ArrayList<>();
        for (int index = 0; index < 5; index++) {
            ids.add(insertNotification(recipientId, true, old.plusSeconds(index), "old-" + index));
        }
        UUID unread = insertNotification(recipientId, false, null, "unread");

        NotificationRetentionProperties properties = new NotificationRetentionProperties();
        properties.setRetentionDays(1);
        properties.setBatchSize(2);
        properties.setMaxBatchesPerRun(1);
        NotificationRetentionWorker worker = new NotificationRetentionWorker(retentionService, properties);

        assertThat(worker.runOnce()).isEqualTo(2); // maxBatchesPerRun bound
        assertThat(worker.runOnce()).isEqualTo(2);
        assertThat(worker.runOnce()).isEqualTo(1);
        assertThat(worker.runOnce()).isZero();
        assertThat(worker.runOnce()).isZero(); // repeated execution safe
        assertThat(exists(unread)).isTrue();
        assertThat(countFor(recipientId)).isEqualTo(1);

        UUID anotherOld = insertNotification(recipientId, true, old, "another");
        properties.setEnabled(false);
        assertThat(worker.runOnce()).isZero();
        assertThat(exists(anotherOld)).isTrue();
    }

    @Test
    void concurrentPrunersDoNotDoubleDeleteAndConcurrentReadsRemainSafe() throws Exception {
        Instant oldReadAt = Instant.now().minus(400, ChronoUnit.DAYS);
        int total = 20;
        for (int index = 0; index < total; index++) {
            insertNotification(recipientId, true, oldReadAt.plusSeconds(index), "concurrent-" + index);
        }
        UUID readableUnread = insertNotification(recipientId, false, null, "unread");
        jdbcTemplate.update(
                "UPDATE notifications SET created_at = ? WHERE id = ?",
                Timestamp.from(oldReadAt), readableUnread);

        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Integer>> tasks = new ArrayList<>();
            for (int index = 0; index < 8; index++) {
                tasks.add(() -> retentionService.pruneBatch(Instant.now().minus(1, ChronoUnit.DAYS), 4));
            }
            List<Future<Integer>> results = new ArrayList<>();
            for (Callable<Integer> task : tasks) {
                results.add(executor.submit(task));
            }
            int removed = 0;
            for (Future<Integer> result : results) {
                removed += result.get();
            }
            assertThat(removed).isEqualTo(total); // no double counting; unread unaffected
        } finally {
            executor.shutdownNow();
        }
        assertThat(countFor(recipientId)).isEqualTo(1);
        assertThat(exists(readableUnread)).isTrue();
    }

    @Test
    void cleanupFailureIsContainedAndDoesNotThrowToApplicationWork() {
        NotificationRetentionProperties properties = new NotificationRetentionProperties();
        properties.setEnabled(true);
        NotificationRetentionService failing = org.mockito.Mockito.mock(NotificationRetentionService.class);
        org.mockito.Mockito.when(failing.pruneBatch(org.mockito.ArgumentMatchers.any(Instant.class),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenThrow(new IllegalStateException("private diagnostic detail"));
        NotificationRetentionWorker worker = new NotificationRetentionWorker(failing, properties);

        assertThat(worker.runOnce()).isZero(); // failure contained
    }

    private UUID persistUser(String label) {
        Role role = roleRepository.findByName("BUYER").orElseThrow();
        User user = new User();
        user.setRole(role);
        user.setFirstName("Retention");
        user.setLastName(label);
        user.setEmail(label + "-" + UUID.randomUUID() + "@example.com");
        user.setPasswordHash("not-a-real-password-hash");
        user.setAccountStatus(AccountStatus.ACTIVE);
        return userRepository.saveAndFlush(user).getId();
    }

    private UUID insertNotification(UUID recipient, boolean read, Instant readAt, String eventKey) {
        UUID id = UUID.randomUUID();
        Instant createdAt = readAt == null ? Instant.now().minus(500, ChronoUnit.DAYS) : readAt;
        jdbcTemplate.update("""
                INSERT INTO notifications (
                    id, recipient_id, type, title, body, resource_type, resource_id,
                    is_read, read_at, created_at, event_key)
                VALUES (?, ?, 'NEW_MESSAGE', 'New message', 'Generic', 'CONVERSATION', ?, ?, ?, ?, ?)
                """, id, recipient, UUID.randomUUID(), read,
                readAt == null ? null : Timestamp.from(readAt), Timestamp.from(createdAt),
                "test:" + eventKey + ":" + id);
        return id;
    }

    private boolean exists(UUID id) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE id = ?", Integer.class, id);
        return count != null && count > 0;
    }

    private long countFor(UUID recipient) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE recipient_id = ?", Long.class, recipient);
        return count == null ? 0L : count;
    }

    private long tableCount(String table) {
        // Fixed test-only table names, never user input.
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
        return count == null ? 0L : count;
    }
}
