package com.estatevista.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import com.estatevista.notification.event.NotificationContract;
import com.estatevista.notification.repository.NotificationRepository;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Durable per-logical-event and per-recipient notification deduplication. */
@SpringBootTest
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
class NotificationDeduplicationIntegrationTest {

    @Autowired private NotificationRepository notifications;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PlatformTransactionManager transactionManager;

    private UUID recipientId;
    private UUID otherRecipientId;

    @BeforeEach
    void createRecipients() {
        recipientId = persistUser("dedup-a");
        otherRecipientId = persistUser("dedup-b");
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM notifications WHERE recipient_id IN (?, ?)", recipientId, otherRecipientId);
        jdbcTemplate.update("DELETE FROM users WHERE id IN (?, ?)", recipientId, otherRecipientId);
    }

    @Test
    void sameRecipientAndEventIsInsertedOnceWhileRepeatedEventsAndRecipientsRemainLegitimate() {
        String sharedEvent = NotificationContract.newMessageEventKey(UUID.randomUUID());
        assertThat(insert(recipientId, sharedEvent)).isEqualTo(1);
        assertThat(insert(recipientId, sharedEvent)).isZero(); // retry/replay
        assertThat(insert(recipientId, sharedEvent)).isZero(); // repeated application request
        assertThat(insert(otherRecipientId, sharedEvent)).isEqualTo(1); // recipient isolation

        String repeatedBusinessActivity = NotificationContract.newMessageEventKey(UUID.randomUUID());
        assertThat(insert(recipientId, repeatedBusinessActivity)).isEqualTo(1);
        assertThat(insert(recipientId, repeatedBusinessActivity)).isZero();
        assertThat(insert(recipientId, NotificationContract.newMessageEventKey(UUID.randomUUID()))).isEqualTo(1);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE recipient_id = ?", Integer.class, recipientId))
                .isEqualTo(3);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE recipient_id = ?", Integer.class, otherRecipientId))
                .isEqualTo(1);
    }

    @Test
    void concurrentRetriesProduceExactlyOneNotificationPerRecipientEventNotPerText() throws Exception {
        String eventKey = "chat.message:" + UUID.randomUUID();
        int workers = 12;
        ExecutorService executor = Executors.newFixedThreadPool(workers);
        AtomicInteger inserted = new AtomicInteger();
        try {
            List<Callable<Integer>> tasks = new ArrayList<>();
            for (int index = 0; index < workers; index++) {
                tasks.add(() -> insert(recipientId, eventKey));
            }
            List<Future<Integer>> results = new ArrayList<>();
            for (Callable<Integer> task : tasks) {
                results.add(executor.submit(task));
            }
            for (Future<Integer> result : results) {
                inserted.addAndGet(result.get());
            }
        } finally {
            executor.shutdownNow();
        }
        assertThat(inserted).hasValue(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE recipient_id = ? AND event_key = ?",
                Integer.class, recipientId, eventKey)).isEqualTo(1);
    }

    @Test
    void notificationAndOriginatingTransactionCommitOrRollBackTogether() {
        String eventKey = "chat.message:" + UUID.randomUUID();
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        try {
            transaction.executeWithoutResult(status -> {
                insert(recipientId, eventKey);
                throw new IllegalStateException("rollback test");
            });
        } catch (IllegalStateException expected) {
            // verify rollback, not swallow an unrelated failure
        }
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE recipient_id = ? AND event_key = ?",
                Integer.class, recipientId, eventKey)).isZero();

        transaction.executeWithoutResult(status -> insert(recipientId, eventKey));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE recipient_id = ? AND event_key = ?",
                Integer.class, recipientId, eventKey)).isEqualTo(1);
    }

    private int insert(UUID recipient, String eventKey) {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        Integer inserted = transaction.execute(status -> notifications.insertIfAbsent(
                UUID.randomUUID(), recipient, NotificationContract.NEW_MESSAGE,
                NotificationContract.NEW_MESSAGE_TITLE, "You have a new conversation message.",
                NotificationContract.CONVERSATION_RESOURCE, UUID.randomUUID(), eventKey));
        return inserted == null ? 0 : inserted;
    }

    private UUID persistUser(String label) {
        Role role = roleRepository.findByName("BUYER").orElseThrow();
        User user = new User();
        user.setRole(role);
        user.setFirstName("Dedup");
        user.setLastName(label);
        user.setEmail(label + "-" + UUID.randomUUID() + "@example.com");
        user.setPasswordHash("not-a-real-password-hash");
        user.setAccountStatus(AccountStatus.ACTIVE);
        return userRepository.saveAndFlush(user).getId();
    }
}
