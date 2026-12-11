package com.estatevista.config;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import com.estatevista.audit.AuditEventService;
import com.estatevista.auth.AuthService;
import com.estatevista.authorization.AccountAuthorizationService;
import com.estatevista.chat.service.ChatMessageService;
import com.estatevista.chat.service.ConversationService;
import com.estatevista.dashboard.service.DashboardService;
import com.estatevista.favorite.service.FavoriteService;
import com.estatevista.inquiry.service.InquiryService;
import com.estatevista.notification.service.NotificationService;
import com.estatevista.property.PropertyService;
import com.estatevista.security.RateLimitService;
import com.estatevista.property.image.PropertyImageService;
import com.estatevista.user.UserService;

/**
 * Request-level authorization matrix for Stage 3.5.
 *
 * <p>Test-only probe endpoints stand in for business controllers that are not
 * implemented until later stages. They verify that request matchers enforce role
 * boundaries, CSRF, CORS, deny-by-default, and the WebSocket handshake gate
 * without a database.</p>
 */
@WebMvcTest
@Import({SecurityConfig.class, CorsConfig.class, EndpointAuthorizationTest.ProbeController.class})
@EnableConfigurationProperties({AppProperties.class, com.estatevista.auth.oauth.GoogleAuthProperties.class})
@TestPropertySource(properties = {
        "app.cors.allowed-origins=http://localhost:5500",
        "app.websocket.endpoint=/ws",
        "app.websocket.allowed-origins=http://localhost:5500"
})
class EndpointAuthorizationTest {
    @MockitoBean
    private com.estatevista.email.TransactionalEmailService email;
    @MockitoBean
    private com.estatevista.auth.BuyerEmailLifecycle buyerEmailLifecycle;
    @MockitoBean
    private com.estatevista.auth.oauth.GoogleOAuthAccountService googleAccounts;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private RateLimitService rateLimitService;

    @MockitoBean
    private AuditEventService auditEventService;

    @MockitoBean
    private PropertyService propertyService;

    @MockitoBean
    private PropertyImageService propertyImageService;

    @MockitoBean
    private FavoriteService favoriteService;

    @MockitoBean
    private InquiryService inquiryService;

    @MockitoBean
    private ConversationService conversationService;

    @MockitoBean
    private ChatMessageService chatMessageService;

    @MockitoBean
    private DashboardService dashboardService;

    @MockitoBean
    private NotificationService notificationService;

    @MockitoBean
    private com.estatevista.workflow.visit.VisitService visitService;

    @MockitoBean
    private com.estatevista.workflow.report.ReportService reportService;

    @MockitoBean
    private com.estatevista.user.ProfessionalProfileService professionalProfileService;

    @MockitoBean
    private com.estatevista.audit.AuditHistoryService auditHistoryService;

    @MockitoBean
    private com.estatevista.admin.service.ManagedAccountService managedAccountService;

    @MockitoBean
    private com.estatevista.admin.service.AccountActivationService accountActivationService;

    @MockitoBean
    private AccountAuthorizationService accountAuthorizationService;

    @MockitoBean
    private SimpMessagingTemplate simpMessagingTemplate;

    @Test
    void adminPrefixAllowsOnlyAdminAndStillRequiresCsrfForWrites() throws Exception {
        mockMvc.perform(get("/api/v1/admin/probe"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        mockMvc.perform(get("/api/v1/admin/probe").with(user("buyer").roles("BUYER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
        mockMvc.perform(get("/api/v1/admin/probe").with(user("agent").roles("AGENT")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/probe").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/admin/probe")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5500")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
        mockMvc.perform(post("/api/v1/admin/probe")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5500")
                        .with(user("admin").roles("ADMIN"))
                        .with(csrf()))
                .andExpect(status().isOk());
    }

    @Test
    void agentSelfPrefixAllowsOnlyAgents() throws Exception {
        mockMvc.perform(get("/api/v1/agents/me/probe"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/agents/me/probe").with(user("buyer").roles("BUYER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/agents/me/probe").with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/agents/me/probe").with(user("agent").roles("AGENT")))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/agents/me/probe")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5500")
                        .with(user("agent").roles("AGENT")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/agents/me/probe")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5500")
                        .with(user("agent").roles("AGENT"))
                        .with(csrf()))
                .andExpect(status().isOk());
    }

    @Test
    void unknownAuthorityAndClientSuppliedRoleHeadersAreDenied() throws Exception {
        var unknownAuthority = user("guest").authorities(new SimpleGrantedAuthority("ROLE_GUEST"));

        mockMvc.perform(get("/api/v1/admin/probe").with(unknownAuthority))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/agents/me/probe")
                        .with(user("guest").authorities(new SimpleGrantedAuthority("ROLE_GUEST"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/probe")
                        .with(user("buyer").roles("BUYER"))
                        .header("X-Roles", "ADMIN")
                        .param("role", "ADMIN"))
                .andExpect(status().isForbidden());
    }

    @Test
    void notificationRoutesAllowEveryAuthenticatedRoleButRequireCsrfForWrites() throws Exception {
        for (String role : List.of("BUYER", "AGENT", "ADMIN")) {
            var principal = user("notify-" + role).roles(role);
            mockMvc.perform(get("/api/v1/notifications").with(principal))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/v1/notifications/unread-count")
                            .with(user("notify-count-" + role).roles(role)))
                    .andExpect(status().isOk());
            mockMvc.perform(patch("/api/v1/notifications/11111111-1111-1111-1111-111111111111/read")
                            .header(HttpHeaders.ORIGIN, "http://localhost:5500")
                            .with(user("notify-one-" + role).roles(role)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(patch("/api/v1/notifications/11111111-1111-1111-1111-111111111111/read")
                            .header(HttpHeaders.ORIGIN, "http://localhost:5500")
                            .with(user("notify-one-csrf-" + role).roles(role))
                            .with(csrf()))
                    .andExpect(status().isOk());
            mockMvc.perform(patch("/api/v1/notifications/read-all")
                            .header(HttpHeaders.ORIGIN, "http://localhost:5500")
                            .with(user("notify-all-" + role).roles(role))
                            .with(csrf()))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(get("/api/v1/notifications"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/v1/notifications/read-all")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5500")
                        .with(csrf()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/notifications")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5500")
                        .with(user("buyer").roles("BUYER"))
                        .with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/notifications/unknown").with(user("buyer").roles("BUYER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void unlistedRoutesRemainDeniedForEveryRole() throws Exception {
        mockMvc.perform(get("/api/v1/probe/unspecified"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/probe/unspecified").with(user("buyer").roles("BUYER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/probe/unspecified").with(user("agent").roles("AGENT")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/probe/unspecified").with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void websocketHandshakeRequiresAnAuthenticatedSession() throws Exception {
        mockMvc.perform(get("/ws"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        mockMvc.perform(get("/ws").with(user("buyer").roles("BUYER")))
                .andExpect(status().isOk());
    }

    @Test
    void healthIsPublicOnlyForGet() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/actuator/health").with(csrf()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/actuator/health")
                        .with(user("admin").roles("ADMIN"))
                        .with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void roleProtectedPreflightStillEnforcesExactCorsOrigins() throws Exception {
        mockMvc.perform(options("/api/v1/admin/probe")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5500")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5500"));

        mockMvc.perform(options("/api/v1/admin/probe")
                        .header(HttpHeaders.ORIGIN, "http://evil.example.com")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void authenticationBootstrapRoutesRemainReachableWithoutChangingRbacRules() throws Exception {
        mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @RestController
    static class ProbeController {

        @GetMapping("/api/v1/admin/probe")
        String adminRead() {
            return "admin-read";
        }

        @PostMapping("/api/v1/admin/probe")
        String adminWrite() {
            return "admin-write";
        }

        @GetMapping("/api/v1/agents/me/probe")
        String agentRead() {
            return "agent-read";
        }

        @PostMapping("/api/v1/agents/me/probe")
        String agentWrite() {
            return "agent-write";
        }

        @GetMapping("/api/v1/probe/unspecified")
        String unspecified() {
            return "unspecified";
        }

        @GetMapping("/ws")
        String websocket() {
            return "handshake";
        }

        @GetMapping("/actuator/health")
        String actuatorHealth() {
            return "{\"status\":\"UP\"}";
        }
    }
}
