package com.estatevista.dashboard.dto;

import java.util.Map;

/** Platform inquiry counts exposed by the administrator dashboard contract. */
public record AdminInquirySummary(long total, Map<String, Long> byStatus) {
}
