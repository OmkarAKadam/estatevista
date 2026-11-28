package com.estatevista.notification.dto;

/** Result of an idempotent bulk read operation. */
public record BulkReadResponse(int updatedCount) {
}
