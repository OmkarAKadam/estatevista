package com.estatevista.dashboard.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.estatevista.authorization.AuthenticatedAccount;
import com.estatevista.authorization.AccountAuthorizationService;
import com.estatevista.authorization.PlatformRole;
import com.estatevista.authorization.ResourceAuthorizationService;
import com.estatevista.audit.repository.AuditLogRepository;
import com.estatevista.chat.repository.ConversationRepository;
import com.estatevista.chat.repository.MessageRepository;
import com.estatevista.dashboard.dto.AdminDashboardResponse;
import com.estatevista.dashboard.dto.AdminInquirySummary;
import com.estatevista.dashboard.dto.AgentDashboardResponse;
import com.estatevista.dashboard.dto.BuyerDashboardResponse;
import com.estatevista.dashboard.dto.ConversationSummary;
import com.estatevista.dashboard.dto.InquirySummary;
import com.estatevista.dashboard.dto.RecentAuditActivity;
import com.estatevista.dashboard.dto.RecentNotificationActivity;
import com.estatevista.dashboard.repository.AccountStatusCountProjection;
import com.estatevista.dashboard.repository.PropertyStatusCountProjection;
import com.estatevista.dashboard.repository.RoleCountProjection;
import com.estatevista.dashboard.repository.RoleStatusCountProjection;
import com.estatevista.dashboard.repository.StatusCountProjection;
import com.estatevista.favorite.repository.FavoriteRepository;
import com.estatevista.inquiry.repository.InquiryRepository;
import com.estatevista.notification.repository.NotificationRepository;
import com.estatevista.property.entity.PropertyStatus;
import com.estatevista.property.repository.PropertyRepository;
import com.estatevista.user.entity.AccountStatus;
import com.estatevista.user.repository.UserRepository;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only aggregation for the three authorized Stage 8.2 dashboard APIs.
 *
 * <p>Identity is resolved only from the server-side session principal. Buyer and
 * agent counters use participant-scoped queries, administrator counters are
 * platform aggregates, and no administrator response contains private chat data.
 * Every query is a count or bounded projection; no dashboard entity is created.
 * A repeatable-read, read-only transaction gives each response one consistent
 * snapshot across its independent counters.</p>
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class DashboardService {

    static final int RECENT_LIMIT = 10;
    static final Duration RECENT_WINDOW = Duration.ofDays(90);

    private static final Set<String> INQUIRY_STATUSES =
            Set.of("NEW", "IN_PROGRESS", "RESOLVED", "CLOSED");
    private static final List<String> ACTIVE_INQUIRY_STATUSES =
            List.of("NEW", "IN_PROGRESS");

    private final AccountAuthorizationService accounts;
    private final ResourceAuthorizationService resources;
    private final FavoriteRepository favorites;
    private final InquiryRepository inquiries;
    private final PropertyRepository properties;
    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final NotificationRepository notifications;
    private final AuditLogRepository auditLogs;
    private final UserRepository users;
    private final Clock clock;

    @Autowired
    public DashboardService(
            AccountAuthorizationService accounts,
            ResourceAuthorizationService resources,
            FavoriteRepository favorites,
            InquiryRepository inquiries,
            PropertyRepository properties,
            ConversationRepository conversations,
            MessageRepository messages,
            NotificationRepository notifications,
            AuditLogRepository auditLogs,
            UserRepository users) {
        this(accounts, resources, favorites, inquiries, properties, conversations, messages,
                notifications, auditLogs, users, Clock.systemUTC());
    }

    DashboardService(
            AccountAuthorizationService accounts,
            ResourceAuthorizationService resources,
            FavoriteRepository favorites,
            InquiryRepository inquiries,
            PropertyRepository properties,
            ConversationRepository conversations,
            MessageRepository messages,
            NotificationRepository notifications,
            AuditLogRepository auditLogs,
            UserRepository users,
            Clock clock) {
        this.accounts = accounts;
        this.resources = resources;
        this.favorites = favorites;
        this.inquiries = inquiries;
        this.properties = properties;
        this.conversations = conversations;
        this.messages = messages;
        this.notifications = notifications;
        this.auditLogs = auditLogs;
        this.users = users;
        this.clock = clock;
    }

    public BuyerDashboardResponse buyerDashboard(Authentication authentication) {
        AuthenticatedAccount account = accounts.requireActive(authentication);
        resources.requireBuyer(account);
        UUID buyerId = account.id();

        InquirySummary inquirySummary = new InquirySummary(
                inquiries.countByBuyer_Id(buyerId),
                inquiries.countByBuyer_IdAndStatusIn(buyerId, ACTIVE_INQUIRY_STATUSES),
                applyInquiryCounts(
                        emptyInquiryStatuses(),
                        inquiries.countByBuyerGroupByStatus(buyerId)));

        return new BuyerDashboardResponse(
                new BuyerDashboardResponse.SavedPropertiesSummary(
                        favorites.countByBuyer_Id(buyerId),
                        favorites.countByBuyer_IdAndProperty_Status(
                                buyerId, PropertyStatus.PUBLISHED)),
                inquirySummary,
                new ConversationSummary(
                        conversations.countByBuyer_Id(buyerId),
                        messages.countUnreadForBuyerConversations(buyerId)),
                recentNotifications(buyerId));
    }

    public AgentDashboardResponse agentDashboard(Authentication authentication) {
        AuthenticatedAccount account = accounts.requireActive(authentication);
        resources.requireAgent(account);
        UUID agentId = account.id();

        Map<String, Long> propertyStatuses = new LinkedHashMap<>();
        for (PropertyStatus status : PropertyStatus.values()) {
            propertyStatuses.put(status.name(), 0L);
        }
        for (PropertyStatusCountProjection count :
                properties.countByAgentGroupByStatus(agentId)) {
            if (count.getStatus() != null && propertyStatuses.containsKey(count.getStatus().name())) {
                propertyStatuses.put(count.getStatus().name(), count.getCount());
            }
        }

        InquirySummary inquirySummary = new InquirySummary(
                inquiries.countByAssignedAgent_Id(agentId),
                inquiries.countByAssignedAgent_IdAndStatusIn(agentId, ACTIVE_INQUIRY_STATUSES),
                applyInquiryCounts(
                        emptyInquiryStatuses(),
                        inquiries.countByAssignedAgentGroupByStatus(agentId)));

        return new AgentDashboardResponse(
                new AgentDashboardResponse.AssignedPropertiesSummary(
                        properties.countByPrimaryAgent_Id(agentId),
                        properties.countByPrimaryAgent_IdAndStatus(
                                agentId, PropertyStatus.PUBLISHED),
                        propertyStatuses),
                inquirySummary,
                new ConversationSummary(
                        conversations.countByAssignedAgent_Id(agentId),
                        messages.countUnreadForAgentConversations(agentId)),
                recentNotifications(agentId));
    }

    public AdminDashboardResponse adminDashboard(Authentication authentication) {
        AuthenticatedAccount account = accounts.requireActive(authentication);
        resources.requireAdmin(account);

        Map<String, Long> roles = new LinkedHashMap<>();
        for (PlatformRole role : PlatformRole.values()) {
            roles.put(role.name(), 0L);
        }
        for (RoleCountProjection count : users.countAllGroupByRole()) {
            if (count.getRole() != null && roles.containsKey(count.getRole())) {
                roles.put(count.getRole(), count.getCount());
            }
        }

        Map<String, Long> accountStatuses = emptyAccountStatuses();
        for (AccountStatusCountProjection count : users.countAllGroupByStatus()) {
            if (count.getStatus() != null && accountStatuses.containsKey(count.getStatus().name())) {
                accountStatuses.put(count.getStatus().name(), count.getCount());
            }
        }

        Map<String, Map<String, Long>> byRoleAndStatus = new LinkedHashMap<>();
        for (PlatformRole role : PlatformRole.values()) {
            byRoleAndStatus.put(role.name(), emptyAccountStatuses());
        }
        for (RoleStatusCountProjection count : users.countAllGroupByRoleAndStatus()) {
            Map<String, Long> statusCounts =
                    count.getRole() == null ? null : byRoleAndStatus.get(count.getRole());
            if (statusCounts != null
                    && count.getStatus() != null
                    && statusCounts.containsKey(count.getStatus().name())) {
                statusCounts.put(count.getStatus().name(), count.getCount());
            }
        }

        Map<String, Long> propertyStatuses = new LinkedHashMap<>();
        for (PropertyStatus status : PropertyStatus.values()) {
            propertyStatuses.put(status.name(), 0L);
        }
        for (PropertyStatusCountProjection count : properties.countAllGroupByStatus()) {
            if (count.getStatus() != null && propertyStatuses.containsKey(count.getStatus().name())) {
                propertyStatuses.put(count.getStatus().name(), count.getCount());
            }
        }

        List<RecentAuditActivity> recentActivity = List.copyOf(
                auditLogs.findRecentAdminActivity(recentSince(), recentPage()));

        return new AdminDashboardResponse(
                new AdminDashboardResponse.AccountSummary(
                        users.count(), roles, accountStatuses, byRoleAndStatus),
                new AdminDashboardResponse.PropertySummary(
                        properties.count(), propertyStatuses),
                new AdminInquirySummary(
                        inquiries.count(),
                        applyInquiryCounts(
                                emptyInquiryStatuses(), inquiries.countAllGroupByStatus())),
                recentActivity);
    }

    private List<RecentNotificationActivity> recentNotifications(UUID userId) {
        return List.copyOf(notifications.findRecentActivity(userId, recentSince(), recentPage()));
    }

    private Instant recentSince() {
        return clock.instant().minus(RECENT_WINDOW);
    }

    private static PageRequest recentPage() {
        return PageRequest.of(0, RECENT_LIMIT);
    }

    private static Map<String, Long> emptyInquiryStatuses() {
        Map<String, Long> statuses = new LinkedHashMap<>();
        for (String status : new String[] {"NEW", "IN_PROGRESS", "RESOLVED", "CLOSED"}) {
            statuses.put(status, 0L);
        }
        return statuses;
    }

    private static Map<String, Long> emptyAccountStatuses() {
        Map<String, Long> statuses = new LinkedHashMap<>();
        for (AccountStatus status : AccountStatus.values()) {
            statuses.put(status.name(), 0L);
        }
        return statuses;
    }

    private static Map<String, Long> applyInquiryCounts(
            Map<String, Long> statuses, Collection<StatusCountProjection> counts) {
        for (StatusCountProjection count : counts) {
            if (count.getStatus() != null && INQUIRY_STATUSES.contains(count.getStatus())) {
                statuses.put(count.getStatus(), count.getCount());
            }
        }
        return statuses;
    }
}
