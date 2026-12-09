package com.estatevista.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import com.estatevista.authorization.PlatformRole;
import com.estatevista.dashboard.service.DashboardService;
import com.estatevista.property.entity.PropertyStatus;
import com.estatevista.user.entity.AccountStatus;
import com.estatevista.user.entity.Role;
import com.estatevista.user.entity.User;
import com.estatevista.user.repository.RoleRepository;
import com.estatevista.user.repository.UserRepository;

import jakarta.persistence.EntityManagerFactory;
import jakarta.servlet.http.Cookie;

import org.hibernate.SessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Real-PostgreSQL verification of the three approved Stage 8.2 dashboard APIs.
 *
 * <p>Every request uses a real opaque session cookie and CSRF flow. Fixtures are
 * inserted into the actual schema; no H2, mock authentication, or stub backend
 * is used.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class DashboardApiIntegrationTest {

    private static final String ORIGIN = "http://localhost:5500";
    private static final String PASSWORD = "Example-Password-123";
    private static final String CSRF_HEADER = "X-CSRF-TOKEN";
    private static final String SESSION_COOKIE = "EV_SESSION";
    private static final UUID CATEGORY_ID =
            UUID.fromString("00000000-0000-0000-0000-000000000101");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private DashboardService dashboardService;
    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private final List<UUID> createdUserIds = new ArrayList<>();
    private final List<UUID> createdPropertyIds = new ArrayList<>();
    private final List<UUID> createdConversationIds = new ArrayList<>();
    private final List<UUID> createdAuditIds = new ArrayList<>();
    private final Set<String> createdSessionIds = new HashSet<>();

    @AfterEach
    void cleanUp() {
        for (String sessionId : createdSessionIds) {
            jdbcTemplate.update("DELETE FROM SPRING_SESSION WHERE SESSION_ID = ?", sessionId);
        }
        for (UUID userId : createdUserIds) {
            jdbcTemplate.update("DELETE FROM notifications WHERE recipient_id = ?", userId);
            jdbcTemplate.update("DELETE FROM favorites WHERE buyer_id = ?", userId);
            jdbcTemplate.update("DELETE FROM inquiries WHERE buyer_id = ?", userId);
            jdbcTemplate.update("DELETE FROM inquiries WHERE assigned_agent_id = ?", userId);
        }
        for (UUID conversationId : createdConversationIds) {
            jdbcTemplate.update(
                    "DELETE FROM conversation_read_states WHERE conversation_id = ?", conversationId);
            jdbcTemplate.update("DELETE FROM messages WHERE conversation_id = ?", conversationId);
            jdbcTemplate.update("DELETE FROM conversations WHERE id = ?", conversationId);
        }
        for (UUID propertyId : createdPropertyIds) {
            jdbcTemplate.update("DELETE FROM favorites WHERE property_id = ?", propertyId);
            jdbcTemplate.update("DELETE FROM inquiries WHERE property_id = ?", propertyId);
            jdbcTemplate.update("DELETE FROM conversations WHERE property_id = ?", propertyId);
        }
        for (UUID auditId : createdAuditIds) {
            jdbcTemplate.update("DELETE FROM audit_logs WHERE id = ?", auditId);
        }
        for (UUID propertyId : createdPropertyIds) {
            jdbcTemplate.update("DELETE FROM properties WHERE id = ?", propertyId);
        }
        for (UUID userId : createdUserIds) {
            jdbcTemplate.update("DELETE FROM audit_logs WHERE actor_id = ?", userId);
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
        }
    }

    @Test
    void buyerDashboardReturnsScopedCountsAndBoundedRecentActivity() throws Exception {
        User admin = persistUser("ADMIN", "dash-buyer-admin", AccountStatus.ACTIVE);
        User agent = persistUser("AGENT", "dash-buyer-agent", AccountStatus.ACTIVE);
        User otherAgent = persistUser("AGENT", "dash-buyer-other-agent", AccountStatus.ACTIVE);
        User buyer = persistUser("BUYER", "dash-buyer", AccountStatus.ACTIVE);
        User otherBuyer = persistUser("BUYER", "dash-buyer-other", AccountStatus.ACTIVE);

        UUID published = insertProperty(admin, agent, PropertyStatus.PUBLISHED, "buyer-published");
        UUID draft = insertProperty(admin, agent, PropertyStatus.DRAFT, "buyer-draft");
        UUID resolvedProperty =
                insertProperty(admin, otherAgent, PropertyStatus.PUBLISHED, "buyer-resolved");
        UUID closedProperty =
                insertProperty(admin, agent, PropertyStatus.SOLD, "buyer-closed");

        insertFavorite(buyer.getId(), published);
        insertFavorite(buyer.getId(), draft);
        insertFavorite(otherBuyer.getId(), published);

        insertInquiry(buyer.getId(), published, agent.getId(), "NEW");
        insertInquiry(buyer.getId(), draft, agent.getId(), "IN_PROGRESS");
        insertInquiry(buyer.getId(), resolvedProperty, otherAgent.getId(), "RESOLVED");
        insertInquiry(buyer.getId(), closedProperty, agent.getId(), "CLOSED");
        insertInquiry(otherBuyer.getId(), published, agent.getId(), "NEW");

        Instant base = Instant.now().minusSeconds(120);
        UUID conversationA = insertConversation(buyer.getId(), published, agent.getId());
        UUID conversationB = insertConversation(buyer.getId(), draft, otherAgent.getId());
        UUID conversationC = insertConversation(otherBuyer.getId(), published, agent.getId());
        UUID agentMessageA = UUID.randomUUID();
        UUID buyerMessageA = UUID.randomUUID();
        UUID agentMessageB = UUID.randomUUID();
        insertMessage(agentMessageA, conversationA, agent.getId(), base.plusSeconds(10));
        insertMessage(buyerMessageA, conversationA, buyer.getId(), base.plusSeconds(20));
        insertMessage(agentMessageB, conversationA, agent.getId(), base.plusSeconds(30));
        insertMessage(UUID.randomUUID(), conversationB, otherAgent.getId(), base.plusSeconds(15));
        insertMessage(UUID.randomUUID(), conversationC, buyer.getId(), base.plusSeconds(12));
        insertMessage(UUID.randomUUID(), conversationC, agent.getId(), base.plusSeconds(18));
        insertReadState(conversationA, buyer.getId(), agentMessageA, base.plusSeconds(11));
        insertReadState(conversationA, agent.getId(), buyerMessageA, base.plusSeconds(21));

        List<UUID> recentIds = insertBuyerNotifications(buyer, base);

        Session buyerSession = login(buyer.getEmail());
        MvcResult result = mockMvc.perform(dashboardGet("/api/v1/dashboard/buyer", buyerSession))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.savedProperties.total").value(2L))
                .andExpect(jsonPath("$.data.savedProperties.published").value(1L))
                .andExpect(jsonPath("$.data.inquiries.total").value(4L))
                .andExpect(jsonPath("$.data.inquiries.active").value(2L))
                .andExpect(jsonPath("$.data.inquiries.byStatus.NEW").value(1L))
                .andExpect(jsonPath("$.data.inquiries.byStatus.IN_PROGRESS").value(1L))
                .andExpect(jsonPath("$.data.inquiries.byStatus.RESOLVED").value(1L))
                .andExpect(jsonPath("$.data.inquiries.byStatus.CLOSED").value(1L))
                .andExpect(jsonPath("$.data.conversations.total").value(2L))
                .andExpect(jsonPath("$.data.conversations.unreadMessages").value(1L))
                .andExpect(jsonPath("$.data.recentActivity.length()").value(10))
                .andExpect(jsonPath("$.data.recentActivity[0].id")
                        .value(recentIds.get(0).toString()))
                .andExpect(jsonPath("$.data.recentActivity[9].id")
                        .value(recentIds.get(9).toString()))
                .andExpect(jsonPath("$.data.recentActivity[0].body").doesNotExist())
                .andReturn();

        JsonNode buyerBody = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(buyerBody.at("/data/recentActivity/0/isRead").asBoolean()).isTrue();

        insertReadState(conversationB, buyer.getId(), null, null);
        mockMvc.perform(dashboardGet("/api/v1/dashboard/buyer", buyerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.conversations.unreadMessages").value(2L));

        Session otherSession = login(otherBuyer.getEmail());
        mockMvc.perform(dashboardGet("/api/v1/dashboard/buyer", otherSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.savedProperties.total").value(1L))
                .andExpect(jsonPath("$.data.inquiries.total").value(1L))
                .andExpect(jsonPath("$.data.conversations.total").value(1L))
                .andExpect(jsonPath("$.data.conversations.unreadMessages").value(0L))
                .andExpect(jsonPath("$.data.recentActivity.length()").value(0));

        long statements = countStatementsFor(() ->
                dashboardService.buyerDashboard(principal(buyer.getId(), PlatformRole.BUYER)));
        assertThat(statements).as("bounded buyer dashboard SQL statements").isLessThanOrEqualTo(10);
    }

    @Test
    void agentDashboardPreservesHistoricalAssignmentAndUsesCurrentPropertyAssignment()
            throws Exception {
        User admin = persistUser("ADMIN", "dash-agent-admin", AccountStatus.ACTIVE);
        User agent = persistUser("AGENT", "dash-agent", AccountStatus.ACTIVE);
        User otherAgent = persistUser("AGENT", "dash-agent-other", AccountStatus.ACTIVE);
        User buyer = persistUser("BUYER", "dash-agent-buyer", AccountStatus.ACTIVE);
        User otherBuyer = persistUser("BUYER", "dash-agent-other-buyer", AccountStatus.ACTIVE);

        UUID published = insertProperty(admin, agent, PropertyStatus.PUBLISHED, "agent-published");
        UUID reassignedDraft =
                insertProperty(admin, agent, PropertyStatus.DRAFT, "agent-reassigned-draft");
        UUID historical =
                insertProperty(admin, agent, PropertyStatus.PUBLISHED, "agent-historical");
        UUID otherProperty =
                insertProperty(admin, otherAgent, PropertyStatus.PUBLISHED, "agent-other");
        jdbcTemplate.update("UPDATE properties SET primary_agent_id = ? WHERE id IN (?, ?)",
                otherAgent.getId(), reassignedDraft, historical);

        insertInquiry(buyer.getId(), published, agent.getId(), "IN_PROGRESS");
        insertInquiry(buyer.getId(), historical, agent.getId(), "NEW");
        insertInquiry(buyer.getId(), reassignedDraft, agent.getId(), "RESOLVED");
        insertInquiry(buyer.getId(), otherProperty, otherAgent.getId(), "CLOSED");
        insertInquiry(otherBuyer.getId(), reassignedDraft, agent.getId(), "CLOSED");

        Instant base = Instant.now().minusSeconds(60);
        UUID historicalConversation =
                insertConversation(buyer.getId(), historical, agent.getId());
        insertConversation(otherBuyer.getId(), reassignedDraft, agent.getId());
        insertConversation(buyer.getId(), otherProperty, otherAgent.getId());
        insertMessage(UUID.randomUUID(), historicalConversation, buyer.getId(), base);
        insertNotification(agent.getId(), base.minusSeconds(60), UUID.randomUUID(), false);

        Session agentSession = login(agent.getEmail());
        mockMvc.perform(dashboardGet("/api/v1/dashboard/agent", agentSession))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.data.assignedProperties.total").value(1L))
                .andExpect(jsonPath("$.data.assignedProperties.published").value(1L))
                .andExpect(jsonPath("$.data.assignedProperties.byStatus.PUBLISHED").value(1L))
                .andExpect(jsonPath("$.data.assignedProperties.byStatus.DRAFT").value(0L))
                .andExpect(jsonPath("$.data.inquiries.total").value(4L))
                .andExpect(jsonPath("$.data.inquiries.active").value(2L))
                .andExpect(jsonPath("$.data.inquiries.byStatus.NEW").value(1L))
                .andExpect(jsonPath("$.data.inquiries.byStatus.IN_PROGRESS").value(1L))
                .andExpect(jsonPath("$.data.inquiries.byStatus.RESOLVED").value(1L))
                .andExpect(jsonPath("$.data.inquiries.byStatus.CLOSED").value(1L))
                .andExpect(jsonPath("$.data.conversations.total").value(2L))
                .andExpect(jsonPath("$.data.conversations.unreadMessages").value(0L))
                .andExpect(jsonPath("$.data.recentActivity.length()").value(1));

        insertReadState(historicalConversation, agent.getId(), null, null);
        mockMvc.perform(dashboardGet("/api/v1/dashboard/agent", agentSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.conversations.unreadMessages").value(1L));

        Session otherAgentSession = login(otherAgent.getEmail());
        mockMvc.perform(dashboardGet("/api/v1/dashboard/agent", otherAgentSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assignedProperties.total").value(3L))
                .andExpect(jsonPath("$.data.assignedProperties.published").value(2L))
                .andExpect(jsonPath("$.data.inquiries.total").value(1L))
                .andExpect(jsonPath("$.data.inquiries.byStatus.CLOSED").value(1L))
                .andExpect(jsonPath("$.data.conversations.total").value(1L))
                .andExpect(jsonPath("$.data.conversations.unreadMessages").value(0L));

        long statements = countStatementsFor(() ->
                dashboardService.agentDashboard(principal(agent.getId(), PlatformRole.AGENT)));
        assertThat(statements).as("bounded agent dashboard SQL statements").isLessThanOrEqualTo(11);
    }

    @Test
    void adminDashboardMatchesIndependentAggregatesAndExcludesPrivateChatData() throws Exception {
        User admin = persistUser("ADMIN", "dash-admin", AccountStatus.ACTIVE);
        User buyer = persistUser("BUYER", "dash-admin-buyer", AccountStatus.ACTIVE);
        User inactive = persistUser("AGENT", "dash-admin-inactive", AccountStatus.INACTIVE);
        User suspended = persistUser("BUYER", "dash-admin-suspended", AccountStatus.SUSPENDED);

        for (PropertyStatus status : PropertyStatus.values()) {
            insertProperty(admin, inactive, status, "admin-" + status.name().toLowerCase(Locale.ROOT));
        }
        insertInquiry(buyer.getId(), createdPropertyIds.get(0), inactive.getId(), "NEW");
        insertInquiry(buyer.getId(), createdPropertyIds.get(1), inactive.getId(), "IN_PROGRESS");
        insertInquiry(buyer.getId(), createdPropertyIds.get(2), inactive.getId(), "RESOLVED");
        insertInquiry(buyer.getId(), createdPropertyIds.get(3), inactive.getId(), "CLOSED");

        Instant base = Instant.now().plusSeconds(600);
        List<UUID> recentAuditIds = new ArrayList<>();
        for (int index = 0; index < 12; index++) {
            UUID auditId = UUID.randomUUID();
            recentAuditIds.add(auditId);
            insertAudit(auditId, admin.getId(), "PROPERTY_UPDATE", "PROPERTY",
                    base.minusSeconds(index * 10L));
        }
        insertAudit(UUID.randomUUID(), admin.getId(), "AUTH_LOGIN_SUCCESS", "USER", base);
        insertAudit(UUID.randomUUID(), admin.getId(), "MESSAGE_CREATE", "CONVERSATION", base);
        insertAudit(UUID.randomUUID(), admin.getId(), "PROPERTY_CREATE", "PROPERTY",
                Instant.now().minus(Duration.ofDays(91)));

        Session adminSession = login(admin.getEmail());
        MvcResult result = mockMvc.perform(dashboardGet("/api/v1/dashboard/admin", adminSession))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accounts.byRole.BUYER").exists())
                .andExpect(jsonPath("$.data.accounts.byRole.AGENT").exists())
                .andExpect(jsonPath("$.data.accounts.byRole.ADMIN").exists())
                .andExpect(jsonPath("$.data.accounts.byStatus.ACTIVE").exists())
                .andExpect(jsonPath("$.data.accounts.byStatus.INACTIVE").exists())
                .andExpect(jsonPath("$.data.accounts.byStatus.SUSPENDED").exists())
                .andExpect(jsonPath("$.data.properties.byStatus.DRAFT").value(1L))
                .andExpect(jsonPath("$.data.properties.byStatus.PUBLISHED").value(1L))
                .andExpect(jsonPath("$.data.properties.byStatus.UNAVAILABLE").value(1L))
                .andExpect(jsonPath("$.data.properties.byStatus.SOLD").value(1L))
                .andExpect(jsonPath("$.data.properties.byStatus.RENTED").value(1L))
                .andExpect(jsonPath("$.data.properties.byStatus.ARCHIVED").value(1L))
                .andExpect(jsonPath("$.data.inquiries.byStatus.NEW").value(1L))
                .andExpect(jsonPath("$.data.inquiries.active").doesNotExist())
                .andExpect(jsonPath("$.data.recentActivity.length()").value(10))
                .andExpect(jsonPath("$.data.recentActivity[0].id")
                        .value(recentAuditIds.get(0).toString()))
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(body.at("/data/accounts/total").asLong())
                .isEqualTo(countLong("SELECT COUNT(*) FROM users"));
        assertThat(body.at("/data/accounts/byRole/BUYER").asLong())
                .isEqualTo(countLong(
                        "SELECT COUNT(*) FROM users u JOIN roles r ON r.id = u.role_id "
                                + "WHERE r.name = 'BUYER'"));
        assertThat(body.at("/data/accounts/byRoleAndStatus/AGENT/INACTIVE").asLong())
                .isEqualTo(countLong(
                        "SELECT COUNT(*) FROM users u JOIN roles r ON r.id = u.role_id "
                                + "WHERE r.name = 'AGENT' AND u.account_status = 'INACTIVE'"));
        assertThat(body.at("/data/accounts/byRoleAndStatus/BUYER/SUSPENDED").asLong())
                .isEqualTo(countLong(
                        "SELECT COUNT(*) FROM users u JOIN roles r ON r.id = u.role_id "
                                + "WHERE r.name = 'BUYER' AND u.account_status = 'SUSPENDED'"));
        assertThat(body.at("/data/properties/total").asLong())
                .isEqualTo(countLong("SELECT COUNT(*) FROM properties"));
        assertThat(body.at("/data/inquiries/total").asLong())
                .isEqualTo(countLong("SELECT COUNT(*) FROM inquiries"));

        String raw = result.getResponse().getContentAsString().toLowerCase(Locale.ROOT);
        assertThat(raw).doesNotContain("conversation", "transcript", "participant", "messagebody")
                .doesNotContain("\"body\"", "\"content\"", "\"message\"");
        assertThat(raw).doesNotContain("password", "email", "ipaddress", "beforedata", "afterdata");

        long statements = countStatementsFor(() ->
                dashboardService.adminDashboard(principal(admin.getId(), PlatformRole.ADMIN)));
        assertThat(statements).as("bounded admin dashboard SQL statements").isLessThanOrEqualTo(12);
    }

    @Test
    void roleMatrixAndAccountStatusFailClosedForAllDashboardRoutes() throws Exception {
        User admin = persistUser("ADMIN", "dash-matrix-admin", AccountStatus.ACTIVE);
        User agent = persistUser("AGENT", "dash-matrix-agent", AccountStatus.ACTIVE);
        User buyer = persistUser("BUYER", "dash-matrix-buyer", AccountStatus.ACTIVE);
        User inactive = persistUser("BUYER", "dash-matrix-inactive", AccountStatus.ACTIVE);
        User suspended = persistUser("AGENT", "dash-matrix-suspended", AccountStatus.ACTIVE);

        Session adminSession = login(admin.getEmail());
        Session agentSession = login(agent.getEmail());
        Session buyerSession = login(buyer.getEmail());
        Session inactiveSession = login(inactive.getEmail());
        Session suspendedSession = login(suspended.getEmail());
        jdbcTemplate.update("UPDATE users SET account_status = 'INACTIVE' WHERE id = ?",
                inactive.getId());
        jdbcTemplate.update("UPDATE users SET account_status = 'SUSPENDED' WHERE id = ?",
                suspended.getId());

        for (String path : List.of("/api/v1/dashboard/buyer", "/api/v1/dashboard/agent",
                "/api/v1/dashboard/admin")) {
            mockMvc.perform(get(path))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                    .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        }

        mockMvc.perform(dashboardGet("/api/v1/dashboard/agent", buyerSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(dashboardGet("/api/v1/dashboard/admin", buyerSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(dashboardGet("/api/v1/dashboard/buyer", agentSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(dashboardGet("/api/v1/dashboard/admin", agentSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(dashboardGet("/api/v1/dashboard/buyer", adminSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(dashboardGet("/api/v1/dashboard/agent", adminSession))
                .andExpect(status().isForbidden());

        mockMvc.perform(dashboardGet("/api/v1/dashboard/buyer", inactiveSession))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        mockMvc.perform(dashboardGet("/api/v1/dashboard/agent", suspendedSession))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        mockMvc.perform(dashboardGet("/api/v1/dashboard/unknown", buyerSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/dashboard/buyer").cookie(buyerSession.cookie())
                        .header(HttpHeaders.ORIGIN, "https://untrusted.example"))
                .andExpect(status().isForbidden());
    }

    @Test
    void emptyAccountsReceiveZeroDefaultsAndEmptyActivity() throws Exception {
        User admin = persistUser("ADMIN", "dash-empty-admin", AccountStatus.ACTIVE);
        User buyer = persistUser("BUYER", "dash-empty-buyer", AccountStatus.ACTIVE);
        User agent = persistUser("AGENT", "dash-empty-agent", AccountStatus.ACTIVE);
        Session buyerSession = login(buyer.getEmail());
        Session agentSession = login(agent.getEmail());

        mockMvc.perform(dashboardGet("/api/v1/dashboard/buyer", buyerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.savedProperties.total").value(0L))
                .andExpect(jsonPath("$.data.savedProperties.published").value(0L))
                .andExpect(jsonPath("$.data.inquiries.total").value(0L))
                .andExpect(jsonPath("$.data.inquiries.active").value(0L))
                .andExpect(jsonPath("$.data.inquiries.byStatus.NEW").value(0L))
                .andExpect(jsonPath("$.data.inquiries.byStatus.IN_PROGRESS").value(0L))
                .andExpect(jsonPath("$.data.inquiries.byStatus.RESOLVED").value(0L))
                .andExpect(jsonPath("$.data.inquiries.byStatus.CLOSED").value(0L))
                .andExpect(jsonPath("$.data.conversations.total").value(0L))
                .andExpect(jsonPath("$.data.conversations.unreadMessages").value(0L))
                .andExpect(jsonPath("$.data.recentActivity.length()").value(0));

        mockMvc.perform(dashboardGet("/api/v1/dashboard/agent", agentSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assignedProperties.total").value(0L))
                .andExpect(jsonPath("$.data.assignedProperties.published").value(0L))
                .andExpect(jsonPath("$.data.assignedProperties.byStatus.DRAFT").value(0L))
                .andExpect(jsonPath("$.data.assignedProperties.byStatus.ARCHIVED").value(0L))
                .andExpect(jsonPath("$.data.inquiries.total").value(0L))
                .andExpect(jsonPath("$.data.conversations.total").value(0L))
                .andExpect(jsonPath("$.data.recentActivity.length()").value(0));

        assertThat(admin.getId()).isNotNull();
    }

    @Test
    void recentActivityUsesNinetyDayWindowAndEventIdTieBreak() throws Exception {
        User admin = persistUser("ADMIN", "dash-window-admin", AccountStatus.ACTIVE);
        User buyer = persistUser("BUYER", "dash-window-buyer", AccountStatus.ACTIVE);
        Instant tie = Instant.now().minusSeconds(60);
        UUID lowerNotificationId =
                UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID higherNotificationId =
                UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID oldNotificationId = UUID.randomUUID();
        insertNotification(buyer.getId(), tie, lowerNotificationId, false);
        insertNotification(buyer.getId(), tie, higherNotificationId, false);
        insertNotification(buyer.getId(), Instant.now().minus(Duration.ofDays(91)),
                oldNotificationId, false);

        Session buyerSession = login(buyer.getEmail());
        MvcResult buyerResult = mockMvc.perform(dashboardGet("/api/v1/dashboard/buyer", buyerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recentActivity.length()").value(2))
                .andExpect(jsonPath("$.data.recentActivity[0].id")
                        .value(higherNotificationId.toString()))
                .andExpect(jsonPath("$.data.recentActivity[1].id")
                        .value(lowerNotificationId.toString()))
                .andReturn();
        assertThat(objectMapper.readTree(buyerResult.getResponse().getContentAsString())
                .at("/data/recentActivity").toString())
                .doesNotContain(oldNotificationId.toString());

        UUID lowerAuditId = UUID.fromString("00000000-0000-0000-0000-000000000003");
        UUID higherAuditId = UUID.fromString("00000000-0000-0000-0000-000000000004");
        UUID oldAuditId = UUID.randomUUID();
        insertAudit(lowerAuditId, admin.getId(), "PROPERTY_UPDATE", "PROPERTY", tie);
        insertAudit(higherAuditId, admin.getId(), "PROPERTY_UPDATE", "PROPERTY", tie);
        insertAudit(oldAuditId, admin.getId(), "PROPERTY_CREATE", "PROPERTY",
                Instant.now().minus(Duration.ofDays(91)));

        Session adminSession = login(admin.getEmail());
        MvcResult adminResult = mockMvc.perform(dashboardGet("/api/v1/dashboard/admin", adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recentActivity[0].id")
                        .value(higherAuditId.toString()))
                .andExpect(jsonPath("$.data.recentActivity[1].id")
                        .value(lowerAuditId.toString()))
                .andReturn();
        assertThat(objectMapper.readTree(adminResult.getResponse().getContentAsString())
                .at("/data/recentActivity").toString())
                .doesNotContain(oldAuditId.toString());
    }

    private MockHttpServletRequestBuilder dashboardGet(String path, Session session) {
        return get(path).cookie(session.cookie());
    }

    private Authentication principal(UUID userId, PlatformRole role) {
        return new UsernamePasswordAuthenticationToken(
                userId.toString(), null,
                List.of(new org.springframework.security.core.authority
                        .SimpleGrantedAuthority(role.authority())));
    }

    private long countStatementsFor(Runnable action) {
        SessionFactory sessionFactory = entityManagerFactory.unwrap(SessionFactory.class);
        var statistics = sessionFactory.getStatistics();
        statistics.clear();
        action.run();
        return statistics.getPrepareStatementCount();
    }

    private long countLong(String sql) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class);
        return value == null ? 0L : value;
    }

    private User persistUser(String roleName, String label, AccountStatus status) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User user = new User();
        user.setRole(role);
        user.setFirstName("Stage82");
        user.setLastName(label);
        user.setEmail(unique(label + "@example.com"));
        user.setPhone("+919876543210");
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        user.setAccountStatus(status);
        User saved = userRepository.saveAndFlush(user);
        createdUserIds.add(saved.getId());
        return saved;
    }

    private UUID insertProperty(User admin, User agent, PropertyStatus status, String label) {
        UUID id = UUID.randomUUID();
        String slug = unique(label.toLowerCase(Locale.ROOT).replace('_', '-'));
        UUID subtypeId = jdbcTemplate.queryForObject(
                "SELECT id FROM property_subtypes WHERE category_id = ? ORDER BY name LIMIT 1",
                UUID.class, CATEGORY_ID);
        jdbcTemplate.update("""
                INSERT INTO properties (
                    id, title, slug, description, category_id, subtype_id, listing_type,
                    price, currency_code, area_value, area_unit, city, state, country,
                    status, primary_agent_id, created_by, updated_by, published_at,
                    created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'SALE', ?, 'INR', ?, 'SQ_FT',
                        'Vadodara', 'Gujarat', 'India', ?, ?, ?, ?, ?,
                        now(), now())
                """,
                id, unique(label), slug, "Stage 8.2 dashboard fixture", CATEGORY_ID, subtypeId,
                new BigDecimal("2500000.00"), new BigDecimal("1200.00"), status.name(),
                agent.getId(), admin.getId(), admin.getId(),
                status == PropertyStatus.PUBLISHED ? Timestamp.from(Instant.now()) : null);
        createdPropertyIds.add(id);
        return id;
    }

    private void insertFavorite(UUID buyerId, UUID propertyId) {
        jdbcTemplate.update(
                "INSERT INTO favorites (id, buyer_id, property_id, created_at) "
                        + "VALUES (?, ?, ?, now())",
                UUID.randomUUID(), buyerId, propertyId);
    }

    private void insertInquiry(
            UUID buyerId, UUID propertyId, UUID agentId, String status) {
        jdbcTemplate.update("""
                INSERT INTO inquiries (
                    id, buyer_id, property_id, assigned_agent_id, subject, message,
                    status, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'Enquiry', 'Stage 8.2 fixture message', ?, now(), now())
                """, UUID.randomUUID(), buyerId, propertyId, agentId, status);
    }

    private UUID insertConversation(UUID buyerId, UUID propertyId, UUID agentId) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO conversations (
                    id, buyer_id, property_id, assigned_agent_id, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'ACTIVE', now(), now())
                """, id, buyerId, propertyId, agentId);
        createdConversationIds.add(id);
        return id;
    }

    private void insertMessage(UUID id, UUID conversationId, UUID senderId, Instant sentAt) {
        jdbcTemplate.update("""
                INSERT INTO messages (
                    id, conversation_id, sender_id, message_type, content, sent_at, idempotency_key)
                VALUES (?, ?, ?, 'TEXT', 'Stage 8.2 fixture content', ?, ?)
                """, id, conversationId, senderId, Timestamp.from(sentAt), UUID.randomUUID());
    }

    private void insertReadState(
            UUID conversationId, UUID userId, UUID lastReadMessageId, Instant readAt) {
        jdbcTemplate.update("""
                INSERT INTO conversation_read_states (
                    conversation_id, user_id, last_read_message_id, last_read_at)
                VALUES (?, ?, ?, ?)
                """, conversationId, userId, lastReadMessageId, readAt == null ? null : Timestamp.from(readAt));
    }

    private List<UUID> insertBuyerNotifications(User buyer, Instant base) {
        List<UUID> ids = new ArrayList<>();
        for (int index = 0; index < 11; index++) {
            UUID id = UUID.randomUUID();
            ids.add(id);
            insertNotification(
                    buyer.getId(), base.minusSeconds(index * 60L), id, index == 0);
        }
        insertNotification(
                buyer.getId(), Instant.now().minus(Duration.ofDays(91)), UUID.randomUUID(), false);
        return ids;
    }

    private void insertNotification(UUID recipientId, Instant createdAt, UUID id, boolean isRead) {
        jdbcTemplate.update("""
                INSERT INTO notifications (
                    id, recipient_id, type, title, body, resource_type, resource_id,
                    is_read, read_at, created_at, event_key)
                VALUES (?, ?, 'PROPERTY_STATUS_CHANGED', 'Status changed',
                        'Generic notification text', 'PROPERTY', ?, ?, ?, ?, ?)
                """, id, recipientId, UUID.randomUUID(), isRead,
                isRead ? Timestamp.from(createdAt) : null, Timestamp.from(createdAt),
                "test:" + id);
    }

    private void insertAudit(
            UUID id, UUID actorId, String action, String entityType, Instant createdAt) {
        createdAuditIds.add(id);
        jdbcTemplate.update("""
                INSERT INTO audit_logs (
                    id, actor_id, action, entity_type, entity_id, request_id, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, actorId, action, entityType, UUID.randomUUID(),
                "dash-audit-" + id, Timestamp.from(createdAt));
    }

    private Session login(String email) throws Exception {
        MvcResult csrfResult = mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie csrfCookie = requireSessionCookie(csrfResult);
        String csrfToken = csrfResult.getResponse().getHeader(CSRF_HEADER);
        assertThat(csrfToken).isNotBlank();

        MvcResult login = mockMvc.perform(org.springframework.test.web.servlet.request
                        .MockMvcRequestBuilders.post("/api/v1/auth/login")
                        .cookie(csrfCookie)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .header(CSRF_HEADER, csrfToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\""
                                + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie sessionCookie = requireSessionCookie(login);
        String rotatedToken = login.getResponse().getHeader(CSRF_HEADER);
        assertThat(rotatedToken).isNotBlank();
        return new Session(sessionCookie, rotatedToken);
    }

    private Cookie requireSessionCookie(MvcResult result) {
        Cookie cookie = result.getResponse().getCookie(SESSION_COOKIE);
        assertThat(cookie).as("session cookie").isNotNull();
        assertThat(cookie.getValue()).isNotBlank();
        createdSessionIds.add(sessionIdFromCookie(cookie));
        return cookie;
    }

    private static String sessionIdFromCookie(Cookie cookie) {
        String value = cookie.getValue();
        if (value.matches("[0-9a-fA-F-]{36}")) {
            return value;
        }
        byte[] decoded;
        try {
            decoded = Base64.getUrlDecoder().decode(value);
        } catch (IllegalArgumentException exception) {
            decoded = Base64.getMimeDecoder().decode(value);
        }
        return new String(decoded, StandardCharsets.UTF_8);
    }

    private static String unique(String label) {
        return label + "-" + UUID.randomUUID();
    }

    private record Session(Cookie cookie, String csrfToken) {
    }
}
