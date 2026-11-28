package com.estatevista.dashboard.dto;

import java.util.List;
import java.util.Map;

/**
 * Fixed administrator dashboard response authorized in Stage 8.2.
 *
 * <p>This record intentionally has no conversation or message fields. Platform
 * aggregates and whitelisted audit activity only are exposed.</p>
 */
public record AdminDashboardResponse(
        AccountSummary accounts,
        PropertySummary properties,
        AdminInquirySummary inquiries,
        List<RecentAuditActivity> recentActivity) {

    /** Platform account counts by role and status. */
    public record AccountSummary(
            long total,
            Map<String, Long> byRole,
            Map<String, Long> byStatus,
            Map<String, Map<String, Long>> byRoleAndStatus) {
    }

    /** Platform property inventory counts. */
    public record PropertySummary(long total, Map<String, Long> byStatus) {
    }
}
