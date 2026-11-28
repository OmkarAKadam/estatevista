package com.estatevista.dashboard.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Sanitised administrative activity entry.
 *
 * <p>Only whitelisted property and inquiry-status actions are projected. Actor
 * identity, request metadata, JSON snapshots, and private chat data are excluded.</p>
 */
public record RecentAuditActivity(
        UUID id,
        String action,
        String entityType,
        UUID entityId,
        Instant occurredAt) {
}
