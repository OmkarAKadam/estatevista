package com.estatevista.notification.event;

import java.util.UUID;

/** Stable Stage 8.3 notification type and event identifiers. */
public final class NotificationContract {

    public static final String NEW_MESSAGE = "NEW_MESSAGE";
    public static final String NEW_MESSAGE_TITLE = "New message";
    public static final String CONVERSATION_RESOURCE = "CONVERSATION";

    public static final String EVENT_CREATED = "NOTIFICATION_CREATED";
    public static final String EVENT_READ = "NOTIFICATION_READ";
    public static final String EVENT_READ_ALL = "NOTIFICATIONS_READ_ALL";

    /** Event key prefix for a persisted conversation message. */
    public static final String NEW_MESSAGE_EVENT_PREFIX = "chat.message:";

    private NotificationContract() {
    }

    /** Stable logical event identity shared by retries and replays of one message. */
    public static String newMessageEventKey(UUID messageId) {
        return NEW_MESSAGE_EVENT_PREFIX + messageId;
    }
}
