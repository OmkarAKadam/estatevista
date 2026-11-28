package com.estatevista.dashboard;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.estatevista.audit.AuditEventService;
import com.estatevista.config.AppProperties;
import com.estatevista.config.CorsConfig;
import com.estatevista.config.SecurityConfig;
import com.estatevista.dashboard.controller.DashboardController;
import com.estatevista.dashboard.dto.AdminDashboardResponse;
import com.estatevista.dashboard.dto.AdminInquirySummary;
import com.estatevista.dashboard.dto.AgentDashboardResponse;
import com.estatevista.dashboard.dto.BuyerDashboardResponse;
import com.estatevista.dashboard.dto.ConversationSummary;
import com.estatevista.dashboard.dto.InquirySummary;
import com.estatevista.dashboard.dto.RecentAuditActivity;
import com.estatevista.dashboard.dto.RecentNotificationActivity;
import com.estatevista.dashboard.service.DashboardService;
import com.estatevista.security.RateLimitService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** HTTP contract and exact role-gate tests for the Stage 8.2 dashboard routes. */
@WebMvcTest(controllers = DashboardController.class)
@Import({SecurityConfig.class, CorsConfig.class})
@EnableConfigurationProperties(AppProperties.class)
@TestPropertySource(properties = {
        "app.cors.allowed-origins=http://localhost:5500",
        "app.websocket.endpoint=/ws",
        "app.websocket.allowed-origins=http://localhost:5500"
})
class DashboardControllerTest {

    private static final UUID ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final Instant OCCURRED_AT = Instant.parse("2026-11-28T10:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DashboardService service;
    @MockitoBean
    private RateLimitService rateLimitService;
    @MockitoBean
    private AuditEventService auditEventService;

    @Test
    void buyerEndpointReturnsFixedContractWithNoStore() throws Exception {
        when(service.buyerDashboard(any(Authentication.class))).thenReturn(
                new BuyerDashboardResponse(
                        new BuyerDashboardResponse.SavedPropertiesSummary(2L, 1L),
                        inquirySummary(),
                        new ConversationSummary(3L, 4L),
                        List.of(new RecentNotificationActivity(
                                ID, "PROPERTY_STATUS_CHANGED", "Status changed", "PROPERTY",
                                ID, OCCURRED_AT, false))));

        mockMvc.perform(get("/api/v1/dashboard/buyer").with(user("buyer").roles("BUYER")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.savedProperties.total").value(2L))
                .andExpect(jsonPath("$.data.inquiries.byStatus.NEW").value(1L))
                .andExpect(jsonPath("$.data.conversations.unreadMessages").value(4L))
                .andExpect(jsonPath("$.data.recentActivity[0].id").value(ID.toString()));

        verify(service).buyerDashboard(any(Authentication.class));
    }

    @Test
    void agentEndpointReturnsFixedContractWithNoStore() throws Exception {
        when(service.agentDashboard(any(Authentication.class))).thenReturn(
                new AgentDashboardResponse(
                        new AgentDashboardResponse.AssignedPropertiesSummary(1L, 1L, propertyMap()),
                        inquirySummary(),
                        new ConversationSummary(2L, 1L),
                        List.of()));

        mockMvc.perform(get("/api/v1/dashboard/agent").with(user("agent").roles("AGENT")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.data.assignedProperties.total").value(1L))
                .andExpect(jsonPath("$.data.conversations.unreadMessages").value(1L))
                .andExpect(jsonPath("$.data.recentActivity.length()").value(0));
    }

    @Test
    void adminEndpointContractsWithoutPrivateChatFields() throws Exception {
        Map<String, Map<String, Long>> byRoleAndStatus = new LinkedHashMap<>();
        byRoleAndStatus.put("BUYER", statusMap());
        when(service.adminDashboard(any(Authentication.class))).thenReturn(
                new AdminDashboardResponse(
                        new AdminDashboardResponse.AccountSummary(3L, roleMap(), statusMap(),
                                byRoleAndStatus),
                        new AdminDashboardResponse.PropertySummary(1L, propertyMap()),
                        adminInquirySummary(),
                        List.of(new RecentAuditActivity(
                                ID, "PROPERTY_UPDATE", "PROPERTY", ID, OCCURRED_AT))));

        String raw = mockMvc.perform(get("/api/v1/dashboard/admin")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.data.accounts.byRole.BUYER").value(1L))
                .andExpect(jsonPath("$.data.accounts.byRoleAndStatus.BUYER.ACTIVE").value(1L))
                .andExpect(jsonPath("$.data.inquiries.active").doesNotExist())
                .andExpect(jsonPath("$.data.recentActivity[0].action").value("PROPERTY_UPDATE"))
                .andExpect(jsonPath("$.data.recentActivity[0].body").doesNotExist())
                .andExpect(jsonPath("$.data.recentActivity[0].content").doesNotExist())
                .andExpect(jsonPath("$.data.recentActivity[0].messageBody").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(raw.toLowerCase(java.util.Locale.ROOT))
                .doesNotContain("conversation", "transcript", "participant", "messagebody")
                .doesNotContain("\"body\"", "\"content\"", "\"message\"");
    }

    @Test
    void exactRoleGatesRejectAnonymousAndCrossRoleRequests() throws Exception {
        mockMvc.perform(get("/api/v1/dashboard/buyer"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"));
        mockMvc.perform(get("/api/v1/dashboard/agent").with(user("buyer").roles("BUYER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/dashboard/admin").with(user("agent").roles("AGENT")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/dashboard/buyer").with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    void unlistedDashboardPathsAndWritesRemainDenied() throws Exception {
        mockMvc.perform(get("/api/v1/dashboard/unknown").with(user("buyer").roles("BUYER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/dashboard/buyer")
                        .with(user("buyer").roles("BUYER"))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    private static AdminInquirySummary adminInquirySummary() {
        Map<String, Long> statuses = new LinkedHashMap<>();
        statuses.put("NEW", 1L);
        statuses.put("IN_PROGRESS", 0L);
        statuses.put("RESOLVED", 0L);
        statuses.put("CLOSED", 0L);
        return new AdminInquirySummary(1L, statuses);
    }

    private static InquirySummary inquirySummary() {
        Map<String, Long> statuses = new LinkedHashMap<>();
        statuses.put("NEW", 1L);
        statuses.put("IN_PROGRESS", 0L);
        statuses.put("RESOLVED", 0L);
        statuses.put("CLOSED", 0L);
        return new InquirySummary(1L, 1L, statuses);
    }

    private static Map<String, Long> propertyMap() {
        Map<String, Long> statuses = new LinkedHashMap<>();
        statuses.put("DRAFT", 0L);
        statuses.put("PUBLISHED", 1L);
        statuses.put("UNAVAILABLE", 0L);
        statuses.put("SOLD", 0L);
        statuses.put("RENTED", 0L);
        statuses.put("ARCHIVED", 0L);
        return statuses;
    }

    private static Map<String, Long> roleMap() {
        Map<String, Long> roles = new LinkedHashMap<>();
        roles.put("BUYER", 1L);
        roles.put("AGENT", 1L);
        roles.put("ADMIN", 1L);
        return roles;
    }

    private static Map<String, Long> statusMap() {
        Map<String, Long> statuses = new LinkedHashMap<>();
        statuses.put("ACTIVE", 1L);
        statuses.put("INACTIVE", 0L);
        statuses.put("SUSPENDED", 0L);
        return statuses;
    }
}
