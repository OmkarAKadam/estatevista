package com.estatevista.notification.service;

import java.util.UUID;

import com.estatevista.notification.event.NotificationEvent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Publishes minimal notification hints to every authorized connection of the
 * recipient derived from trusted server state.
 *
 * <p>Publication is registered after commit whenever a transaction is active.
 * Transport failures are logged by exception class only and never roll back or
 * misreport a committed persistence change. At-least-once/duplicate frames are
 * possible; REST remains authoritative and exactly-once network delivery is not
 * claimed.</p>
 */
@Component
public final class NotificationRealtimePublisher {

    private static final Logger log = LoggerFactory.getLogger(NotificationRealtimePublisher.class);
    private static final String DESTINATION = "/queue/notifications";

    private final SimpMessagingTemplate messaging;

    /** Operator bootstrap/recovery mode has no STOMP broker; delivery is skipped. */
    @Autowired
    public NotificationRealtimePublisher(ObjectProvider<SimpMessagingTemplate> messagingProvider) {
        this(messagingProvider.getIfAvailable());
    }

    /** Constructor retained for isolated publisher tests. */
    public NotificationRealtimePublisher(SimpMessagingTemplate messaging) {
        this.messaging = messaging;
    }

    public void publish(UUID recipientId, NotificationEvent event) {
        if (recipientId == null || event == null) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            deliver(recipientId, event);
                        }
                    });
        } else {
            deliver(recipientId, event);
        }
    }

    private void deliver(UUID recipientId, NotificationEvent event) {
        if (messaging == null) {
            return;
        }
        try {
            messaging.convertAndSendToUser(recipientId.toString(), DESTINATION, event);
        } catch (RuntimeException exception) {
            // The mutation is already durable. Never log payloads, identities, or
            // private content from a failed realtime delivery.
            log.warn("Notification publication failed: {}", exception.getClass().getSimpleName());
        }
    }
}
