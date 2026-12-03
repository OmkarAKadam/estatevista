package com.estatevista.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.estatevista.notification.event.NotificationContract;
import com.estatevista.notification.event.NotificationCreatedEvent;
import com.estatevista.notification.event.NotificationEvent;
import com.estatevista.notification.service.NotificationRealtimePublisher;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import tools.jackson.databind.ObjectMapper;

/** Deterministic publication-boundary coverage without a broker or transport. */
class NotificationRealtimePublisherTest {

    private final SimpMessagingTemplate messaging = mock(SimpMessagingTemplate.class);
    private final NotificationRealtimePublisher publisher =
            new NotificationRealtimePublisher(messaging);

    @AfterEach
    void clearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void activeTransactionPublishesOnlyAfterCommit() {
        UUID recipient = UUID.randomUUID();
        NotificationCreatedEvent event = createdEvent();
        TransactionSynchronizationManager.initSynchronization();

        publisher.publish(recipient, event);
        verifyNoInteractions(messaging);

        List<TransactionSynchronization> synchronizations =
                TransactionSynchronizationManager.getSynchronizations();
        assertThat(synchronizations).hasSize(1);
        synchronizations.iterator().next().afterCommit();

        verify(messaging).convertAndSendToUser(
                recipient.toString(), "/queue/notifications", event);
    }

    @Test
    void publicationWithoutActiveTransactionIsImmediate() {
        UUID recipient = UUID.randomUUID();
        NotificationCreatedEvent event = createdEvent();

        publisher.publish(recipient, event);

        verify(messaging).convertAndSendToUser(
                recipient.toString(), "/queue/notifications", event);
    }

    @Test
    void transportFailureDoesNotPropagateToCommittedMutation() {
        UUID recipient = UUID.randomUUID();
        doThrow(new IllegalStateException("private content must never be logged"))
                .when(messaging)
                .convertAndSendToUser(eq(recipient.toString()), eq("/queue/notifications"), any());

        assertThatCode(() -> publisher.publish(recipient, createdEvent())).doesNotThrowAnyException();
    }

    @Test
    void nullInputsAreIgnored() {
        publisher.publish(null, createdEvent());
        publisher.publish(UUID.randomUUID(), null);
        verifyNoInteractions(messaging);
    }

    @Test
    void eventPayloadContainsNoMessageBodyOrIdentity() throws Exception {
        String json = new ObjectMapper().writeValueAsString(createdEvent());
        assertThat(json).contains(NotificationContract.EVENT_CREATED, "notificationType", "\"isRead\":false")
                .doesNotContain("body", "SECRET", "senderId", "recipientId", "cookie", "token");
    }

    private static NotificationCreatedEvent createdEvent() {
        return new NotificationCreatedEvent(
                NotificationContract.EVENT_CREATED,
                UUID.randomUUID(),
                NotificationContract.NEW_MESSAGE,
                NotificationContract.NEW_MESSAGE_TITLE,
                NotificationContract.CONVERSATION_RESOURCE,
                UUID.randomUUID(),
                false,
                Instant.now());
    }
}
