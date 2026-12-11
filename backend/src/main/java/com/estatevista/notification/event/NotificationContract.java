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

    /** The browser receives only these fixed, persisted workflow hints. */
    public static boolean isWorkflowHint(String type, Object title, Object resourceType) {
        if (type == null) return false;
        return switch (type) {
            case "VISIT_REQUESTED" -> matches(title, resourceType, "New visit request", "PROPERTY_VISIT");
            case "VISIT_CONFIRMED" -> matches(title, resourceType, "Visit confirmed", "PROPERTY_VISIT");
            case "VISIT_ACCEPTED" -> matches(title, resourceType, "Alternative visit schedule accepted", "PROPERTY_VISIT");
            case "VISIT_PROPOSED" -> matches(title, resourceType, "Alternative visit schedule proposed", "PROPERTY_VISIT");
            case "VISIT_DECLINED" -> matches(title, resourceType, "Visit declined", "PROPERTY_VISIT");
            case "VISIT_CANCELLED" -> matches(title, resourceType, "Visit cancelled", "PROPERTY_VISIT");
            case "VISIT_COMPLETED" -> matches(title, resourceType, "Visit completed", "PROPERTY_VISIT");
            case "REPORT_SUBMITTED" -> matches(title, resourceType, "New property report", "PROPERTY_REPORT");
            case "REPORT_RESOLVED" -> matches(title, resourceType, "Property report resolved", "PROPERTY_REPORT");
            case "REPORT_DISMISSED" -> matches(title, resourceType, "Property report dismissed", "PROPERTY_REPORT");
            case "REPORT_WARNING" -> matches(title, resourceType, "Property moderation warning", "PROPERTY");
            case "REPORT_UNPUBLISHED" -> matches(title, resourceType, "Property unpublished", "PROPERTY");
            default -> false;
        };
    }

    private static boolean matches(Object title, Object resourceType, String expectedTitle, String expectedResource) {
        return expectedTitle.equals(title) && expectedResource.equals(resourceType);
    }
}
