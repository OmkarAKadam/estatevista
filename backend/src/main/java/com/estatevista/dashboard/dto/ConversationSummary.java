package com.estatevista.dashboard.dto;

/** Participant-scoped conversation counters; no conversation data is included. */
public record ConversationSummary(long total, long unreadMessages) {
}
