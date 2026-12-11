package com.estatevista.notification.service;

import java.util.UUID;

import com.estatevista.notification.event.NotificationContract;
import com.estatevista.notification.event.NotificationEvent;
import com.estatevista.notification.repository.NotificationRepository;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class WorkflowNotifications {
    private final NotificationRepository notifications;
    private final NotificationRealtimePublisher publisher;

    public WorkflowNotifications(NotificationRepository notifications, NotificationRealtimePublisher publisher) {
        this.notifications = notifications;
        this.publisher = publisher;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void send(UUID recipient, String type, String title, String message,
            String resource, UUID resourceId, String eventKey) {
        if (!NotificationContract.isWorkflowHint(type, title, resource)) {
            throw new IllegalArgumentException("Unrecognized workflow notification");
        }
        UUID id = UUID.randomUUID();
        if (notifications.insertIfAbsent(id, recipient, type, title, message, resource, resourceId, eventKey) != 0) {
            publisher.publish(recipient, NotificationEvent.created(notifications.findById(id).orElseThrow()));
        }
    }
}
