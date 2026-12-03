package com.estatevista.dashboard.dto;

import java.util.Map;

/** Inquiry counts shared by the buyer and agent dashboard contracts. */
public record InquirySummary(long total, long active, Map<String, Long> byStatus) {
}
