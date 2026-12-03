package com.estatevista.dashboard.dto;

import java.util.List;

/** Fixed buyer dashboard response authorized in Stage 8.2. */
public record BuyerDashboardResponse(
        SavedPropertiesSummary savedProperties,
        InquirySummary inquiries,
        ConversationSummary conversations,
        List<RecentNotificationActivity> recentActivity) {

    /** Current-state favorite counters for the authenticated buyer. */
    public record SavedPropertiesSummary(long total, long published) {
    }
}
