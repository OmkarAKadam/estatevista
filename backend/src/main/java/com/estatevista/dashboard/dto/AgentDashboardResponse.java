package com.estatevista.dashboard.dto;

import java.util.List;
import java.util.Map;

/** Fixed agent dashboard response authorized in Stage 8.2. */
public record AgentDashboardResponse(
        AssignedPropertiesSummary assignedProperties,
        InquirySummary inquiries,
        ConversationSummary conversations,
        List<RecentNotificationActivity> recentActivity) {

    /**
     * Current-assignment property counters. Historical assignment is preserved
     * for inquiries and conversations and is never rewritten from these values.
     */
    public record AssignedPropertiesSummary(
            long total, long published, Map<String, Long> byStatus) {
    }
}
