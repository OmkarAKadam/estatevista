package com.estatevista.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.estatevista.audit.AuditEventService;
import com.estatevista.config.WebSocketSecurityProperties;
import com.estatevista.notification.event.NotificationContract;
import com.estatevista.notification.event.NotificationCreatedEvent;
import com.estatevista.notification.event.NotificationEvent;
import com.estatevista.notification.service.NotificationRealtimePublisher;
import com.estatevista.security.RateLimitProperties;
import com.estatevista.security.RateLimitService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;

/**
 * Real transport verification of the Stage 7.2 WebSocket security foundation.
 *
 * <p>Every case uses a live Spring Boot server, the real security filter chain,
 * real Spring Session JDBC persistence, and native WebSocket/STOMP frames. The
 * suite never substitutes a mocked handshake or a mocked repository. It is
 * gated on {@code TEST_DB_URL} so a database-free build cannot claim coverage.</p>
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.rate-limit.ws-connection-attempt.max-attempts=20",
                "app.rate-limit.ws-message-user.max-attempts=30",
                "app.rate-limit.ws-message-conversation.max-attempts=10",
                "app.websocket-security.max-sockets-per-user=5",
                "app.websocket-security.max-subscriptions-per-connection=3",
                "app.websocket-security.max-frame-bytes=32768",
                "app.websocket-security.revalidation-interval-ms=60000",
                "app.websocket-security.validation-cache-ttl-ms=0"
        })
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
class WebSocketSecurityIntegrationTest {

    private static final String ORIGIN = "http://localhost:5500";
    private static final String PASSWORD = "WebSocket-Password-123";
    private static final String WS_ENDPOINT = "/ws";
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private WebSocketConnectionRegistry registry;

    @Autowired
    private WebSocketSessionRevalidator revalidator;

    @Autowired
    private AuthoritativeSessionValidator validator;

    @Autowired
    private WebSocketSecurityProperties properties;

    @Autowired
    private RateLimitProperties rateLimitProperties;

    @Autowired
    private RateLimitService rateLimitService;

    @Autowired
    private WebSocketSessionRevocationService revocation;

    @Autowired
    private NotificationRealtimePublisher notificationPublisher;

    @Autowired
    private com.estatevista.admin.service.OperatorAccountService operatorAccounts;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .build();

    @BeforeEach
    void resetConnectionAttemptLimit() {
        rateLimitService.reset(
                RateLimitService.SCOPE_WS_CONNECTION_ATTEMPT, "ip:127.0.0.1");
    }

    @AfterEach
    void closeAllTrackedSockets() {
        for (WebSocketConnectionRegistry.ConnectionRecord record : List.copyOf(registry.all())) {
            revocation.revokeConnection(record, WebSocketSessionRevocationService.REASON_SESSION_REVOKED);
        }
    }

    @Test
    void ownerLifecycleRevokesPersistedSessionsAndConnectedTransports() throws Exception {
        var initialOne = CompletableFuture.supplyAsync(this::bootstrapForLifecycleTest);
        var initialTwo = CompletableFuture.supplyAsync(this::bootstrapForLifecycleTest);
        var bootstraps = java.util.stream.Stream.of(initialOne.get(15, TimeUnit.SECONDS),
                initialTwo.get(15, TimeUnit.SECONDS)).filter(java.util.Objects::nonNull).toList();
        assertThat(bootstraps).hasSize(1);
        var operator = bootstraps.getFirst();
        var pending = new Credentials(operator.accountId(), null, null, operator.email());
        UUID agentId = null;
        UUID adminId = null;
        UUID provisionedAdminId = null;
        try {
            jdbcTemplate.update("""
                    update account_action_tokens set created_at = now() - interval '74 hours',
                        expires_at = now() - interval '2 hours' where user_id = ?
                    """, pending.userId());
            assertThat(activateAccount(operator.rawActivationToken())).isEqualTo(400);
            var replacement = operatorAccounts.reissue(pending.email());
            assertThat(activateAccount(operator.rawActivationToken())).isEqualTo(400);
            var first = CompletableFuture.supplyAsync(() -> activateUnchecked(replacement.rawActivationToken()));
            var second = CompletableFuture.supplyAsync(() -> activateUnchecked(replacement.rawActivationToken()));
            assertThat(List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 400);
            var owner = newSession(pending);
            var unrelated = newUser("stage84-unrelated");
            assertThat(getRequest("/api/v1/admin/users", null).statusCode()).isEqualTo(401);
            assertThat(managedRequest(unrelated, "GET", "", null).statusCode()).isEqualTo(403);
            var ordinaryAdmin = newUserWithRole("stage84-admin", "ADMIN");
            assertThat(managedRequest(ordinaryAdmin, "GET", "", null).statusCode()).isEqualTo(403);
            var listed = managedRequest(owner, "GET", "?role=ADMIN&status=ACTIVE&size=1", null);
            assertThat(listed.statusCode()).isEqualTo(200);
            assertThat(listed.headers().firstValue("Cache-Control")).contains("no-store");
            assertThat(objectMapper.readTree(listed.body()).path("data").size()).isEqualTo(1);
            assertThat(getRequest("/api/v1/admin/users?size=101", owner).statusCode()).isEqualTo(400);
            assertThat(getRequest("/api/v1/admin/users?q=unmatched-stage84", owner).body())
                    .contains("\"data\":[]");

            String adminRequest = """
                    {"role":"ADMIN","firstName":"New","lastName":"Administrator",
                    "email":"%s","currentPassword":"%s"}
                    """.formatted("admin-" + UUID.randomUUID() + "@example.com", PASSWORD);
            var createAdminOne = CompletableFuture.supplyAsync(() -> createManagedUnchecked(owner, adminRequest));
            var createAdminTwo = CompletableFuture.supplyAsync(() -> createManagedUnchecked(owner, adminRequest));
            var duplicateResults = List.of(createAdminOne.get(15, TimeUnit.SECONDS),
                    createAdminTwo.get(15, TimeUnit.SECONDS));
            assertThat(duplicateResults.stream().map(HttpResponse::statusCode).toList())
                    .containsExactlyInAnyOrder(201, 409);
            var adminCreated = duplicateResults.stream().filter(response -> response.statusCode() == 201)
                    .findFirst().orElseThrow();
            provisionedAdminId = UUID.fromString(objectMapper.readTree(adminCreated.body()).path("data")
                    .path("account").path("id").asText());

            String agentEmail = "agent-" + UUID.randomUUID() + "@example.com";
            var created = managedRequest(owner, "POST", "", """
                    {"role":"AGENT","firstName":"Field","lastName":"Agent","email":"%s",
                    "agencyName":"Agency","currentPassword":"%s"}
                    """.formatted(agentEmail, PASSWORD));
            assertThat(created.statusCode()).isEqualTo(201);
            var createdData = objectMapper.readTree(created.body()).path("data");
            agentId = UUID.fromString(createdData.path("account").path("id").asText());
            String item = "/" + agentId;
            String profile = "{\"firstName\":\"Revised\",\"currentPassword\":\"%s\"}".formatted(PASSWORD);
            assertThat(managedRequest(owner, "PATCH", item, profile).statusCode()).isEqualTo(200);
            String forbiddenProfile = "{\"owner\":null,\"currentPassword\":\"%s\"}".formatted(PASSWORD);
            assertThat(managedRequest(owner, "PATCH", item, forbiddenProfile).statusCode()).isEqualTo(400);
            assertThat(managedRequest(owner, "PATCH", item,
                    profile.replace(PASSWORD, "wrong-test-password")).statusCode()).isEqualTo(403);
            var detail = managedRequest(owner, "GET", item, null);
            assertThat(detail.body()).doesNotContain("activationToken", "passwordHash").contains("Revised");
            assertThat(validator.sessionsForPrincipal(agentId.toString())).isEmpty();
            assertThat(jdbcTemplate.queryForObject(
                    "select count(*) from agent_profiles where user_id = ?", Long.class, agentId)).isEqualTo(1L);
            String enable = "{\"status\":\"ACTIVE\",\"currentPassword\":\"%s\"}".formatted(PASSWORD);
            assertThat(managedRequest(owner, "PATCH", item + "/status", enable).statusCode()).isEqualTo(409);
            var rotated = managedRequest(owner, "POST", item + "/activation",
                    "{\"currentPassword\":\"%s\"}".formatted(PASSWORD));
            assertThat(rotated.statusCode()).isEqualTo(200);
            assertThat(activateAccount(createdData.path("activationToken").asText())).isEqualTo(400);
            assertThat(activateAccount(objectMapper.readTree(rotated.body()).path("data")
                    .path("activationToken").asText())).isEqualTo(200);
            var sessionOne = newSession(new Credentials(agentId, null, null, agentEmail));
            var sessionTwo = newSession(sessionOne);
            var socketOne = connectAndAuthenticate(sessionOne);
            var socketTwo = connectAndAuthenticate(sessionTwo);
            assertThat(socketOne.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            assertThat(socketTwo.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            String disable = "{\"status\":\"INACTIVE\",\"currentPassword\":\"%s\"}".formatted(PASSWORD);
            assertThat(managedRequest(owner, "PATCH", item + "/status", disable).statusCode()).isEqualTo(200);
            assertRevokedOrRejected(socketOne);
            assertRevokedOrRejected(socketTwo);
            assertThat(validator.sessionsForPrincipal(agentId.toString())).isEmpty();
            assertThat(managedRequest(owner, "PATCH", item + "/status", enable).statusCode()).isEqualTo(200);
            assertThat(getMe(sessionOne).statusCode()).isEqualTo(401);
            assertThat(getMe(sessionTwo).statusCode()).isEqualTo(401);
            assertThat(getMe(newSession(sessionOne)).statusCode()).isEqualTo(200);
            assertThat(getMe(unrelated).statusCode()).isEqualTo(200);
            var loginAt = jdbcTemplate.queryForObject(
                    "select last_login_at from users where id = ?", java.time.OffsetDateTime.class, agentId);
            assertThat(loginAt).isNotNull();
            assertThat(failLogin(agentEmail)).isEqualTo(401);
            assertThat(jdbcTemplate.queryForObject(
                    "select last_login_at from users where id = ?", java.time.OffsetDateTime.class, agentId))
                    .isEqualTo(loginAt);
            String suspend = "{\"status\":\"SUSPENDED\",\"currentPassword\":\"%s\"}".formatted(PASSWORD);
            assertThat(managedRequest(owner, "PATCH", item + "/status", suspend).statusCode()).isEqualTo(200);
            assertThat(managedRequest(owner, "PATCH", item + "/status", disable).statusCode()).isEqualTo(409);
            assertThat(managedRequest(owner, "PATCH", item + "/status", enable).statusCode()).isEqualTo(200);
            String promote = "{\"role\":\"ADMIN\",\"currentPassword\":\"%s\"}".formatted(PASSWORD);
            assertThat(managedRequest(owner, "PATCH", item + "/role", promote).statusCode()).isEqualTo(200);
            String demote = "{\"role\":\"AGENT\",\"currentPassword\":\"%s\"}".formatted(PASSWORD);
            assertThat(managedRequest(owner, "PATCH", item + "/role", demote).statusCode()).isEqualTo(200);
            assertThat(jdbcTemplate.queryForObject(
                    "select count(*) from agent_profiles where user_id = ?", Long.class, agentId)).isEqualTo(1L);
            assertThat(jdbcTemplate.queryForObject("""
                    select count(*) from audit_logs where actor_id = ? and entity_id = ?
                      and action = 'ACCOUNT_ROLE_CHANGED' and before_data is not null and after_data is not null
                    """, Long.class, owner.userId(), agentId)).isEqualTo(2L);
            assertThat(jdbcTemplate.queryForObject("""
                    select count(*) from audit_logs where entity_id = ?
                      and (before_data::text like '%password%' or after_data::text like '%activationToken%')
                    """, Long.class, agentId)).isZero();

            adminId = ordinaryAdmin.userId();
            String ownerGrant = "{\"owner\":true,\"currentPassword\":\"%s\"}".formatted(PASSWORD);
            assertThat(managedRequest(owner, "PATCH", "/" + adminId + "/owner", ownerGrant).statusCode())
                    .isEqualTo(200);
            assertThat(getMe(ordinaryAdmin).statusCode()).isEqualTo(401);
            var secondOwner = newSession(ordinaryAdmin);
            String revoke = "{\"owner\":false,\"currentPassword\":\"%s\"}".formatted(PASSWORD);
            var removeFirst = CompletableFuture.supplyAsync(() ->
                    managedUnchecked(secondOwner, "/" + owner.userId() + "/owner", revoke));
            var removeSecond = CompletableFuture.supplyAsync(() ->
                    managedUnchecked(owner, "/" + secondOwner.userId() + "/owner", revoke));
            assertThat(List.of(removeFirst.get(15, TimeUnit.SECONDS), removeSecond.get(15, TimeUnit.SECONDS)))
                    .anyMatch(status -> status == 200).anyMatch(status -> status == 401 || status == 403);
            assertThat(jdbcTemplate.queryForObject(
                    "select count(*) from owner_authorizations where revoked_at is null", Long.class))
                    .isEqualTo(1L);
        } finally {
            for (UUID account : new UUID[]{operator.accountId(), agentId, adminId, provisionedAdminId}) {
                if (account != null) {
                    jdbcTemplate.update("delete from account_action_tokens where user_id = ?", account);
                    jdbcTemplate.update("delete from owner_authorizations where user_id = ?", account);
                }
            }
        }
    }

    private com.estatevista.admin.service.OperatorAccountService.OperatorResult bootstrapForLifecycleTest() {
        try {
            return operatorAccounts.bootstrap(
                    "stage84-" + UUID.randomUUID() + "@example.com", "Platform", "Operator");
        } catch (IllegalStateException exception) {
            if (exception.getMessage().startsWith("Bootstrap refused: an owner grant already exists")) {
                return null;
            }
            throw exception;
        }
    }

    private HttpResponse<String> createManagedUnchecked(Credentials owner, String body) {
        try {
            return managedRequest(owner, "POST", "", body);
        } catch (Exception exception) {
            throw new IllegalStateException("Provisioning HTTP request failed", exception);
        }
    }

    private int failLogin(String email) throws Exception {
        var csrfResponse = getRequest("/api/v1/auth/csrf", null);
        var request = HttpRequest.newBuilder(apiUri("/api/v1/auth/login"))
                .timeout(TIMEOUT).header(HttpHeaders.ORIGIN, ORIGIN)
                .header(HttpHeaders.COOKIE, sessionCookie(csrfResponse, null))
                .header("X-CSRF-TOKEN", csrfResponse.headers().firstValue("X-CSRF-TOKEN").orElseThrow())
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"email\":\"%s\",\"password\":\"wrong-test-password\"}".formatted(email)));
        return httpClient.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    private int activateUnchecked(String token) {
        try {
            return activateAccount(token);
        } catch (Exception exception) {
            throw new IllegalStateException("Activation HTTP request failed", exception);
        }
    }

    private int managedUnchecked(Credentials owner, String suffix, String body) {
        try {
            return managedRequest(owner, "PATCH", suffix, body).statusCode();
        } catch (Exception exception) {
            throw new IllegalStateException("Lifecycle HTTP request failed", exception);
        }
    }

    private int activateAccount(String token) throws Exception {
        var csrfResponse = getRequest("/api/v1/auth/csrf", null);
        var request = HttpRequest.newBuilder(apiUri("/api/v1/auth/reset-password"))
                .timeout(TIMEOUT).header(HttpHeaders.ORIGIN, ORIGIN)
                .header(HttpHeaders.COOKIE, sessionCookie(csrfResponse, null))
                .header("X-CSRF-TOKEN", csrfResponse.headers().firstValue("X-CSRF-TOKEN").orElseThrow())
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"token\":\"%s\",\"newPassword\":\"%s\"}".formatted(token, PASSWORD)));
        return httpClient.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    private HttpResponse<String> managedRequest(
            Credentials credentials, String method, String suffix, String body) throws Exception {
        var request = HttpRequest.newBuilder(apiUri("/api/v1/admin/users" + suffix))
                .timeout(TIMEOUT).header(HttpHeaders.ORIGIN, ORIGIN)
                .header(HttpHeaders.COOKIE, credentials.cookie())
                .header("X-CSRF-TOKEN", credentials.csrfToken())
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        return httpClient.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> getMe(Credentials credentials) throws Exception {
        return getRequest("/api/v1/auth/me", credentials);
    }

    private HttpResponse<String> getRequest(String path, Credentials credentials) throws Exception {
        var request = HttpRequest.newBuilder(apiUri(path)).timeout(TIMEOUT).header(HttpHeaders.ORIGIN, ORIGIN);
        if (credentials != null) {
            request.header(HttpHeaders.COOKIE, credentials.cookie());
        }
        return httpClient.send(request.GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void authenticatedIdlePolicyDistinguishesActivityFromBackgroundTraffic() throws Exception {
        var buyer = newUser("idle-policy-buyer");
        var agent = newUserWithRole("idle-policy-agent", "AGENT");
        var admin = newUserWithRole("idle-policy-admin", "ADMIN");
        var owner = newUserWithRole("idle-policy-owner", "ADMIN");
        UUID grantId = UUID.randomUUID();
        jdbcTemplate.update("insert into owner_authorizations(id, user_id) values (?, ?)", grantId, owner.userId());
        try {
            for (Credentials account : List.of(buyer, agent, admin, owner)) {
                String id = sessionId(account.cookie());
                int expected = account == admin || account == owner ? 900 : 1800;
                assertThat(jdbcTemplate.queryForObject(
                        "select max_inactive_interval from spring_session where session_id = ?",
                        Integer.class, id)).isEqualTo(expected);
                long before = sessionActivity(id);
                assertThat(getMe(account).statusCode()).isEqualTo(200);
                assertThat(getRequest("/api/v1/auth/csrf", account).statusCode()).isEqualTo(200);
                assertThat(getRequest("/api/v1/notifications/unread-count", account).statusCode()).isEqualTo(200);
                assertThat(getRequest("/api/v1/notifications?page=0", account).statusCode()).isEqualTo(200);
                assertThat(sessionActivity(id)).isEqualTo(before);
                assertThat(getRequest("/api/v1/users/me", account).statusCode()).isEqualTo(200);
                assertThat(sessionActivity(id)).isGreaterThan(before);
                rewriteAuthenticatedAt(account, Instant.now().minus(Duration.ofHours(2)).toEpochMilli());
                // Keep the physical expiry in the future to exercise the logical boundary.
                jdbcTemplate.update("""
                        update spring_session set last_access_time =
                            floor(extract(epoch from clock_timestamp()) * 1000)::bigint - ? + 10000
                        where session_id = ?
                        """, 1000L * expected, id);
                assertThat(getMe(account).statusCode()).isEqualTo(200);
                jdbcTemplate.update("""
                        update spring_session set last_access_time =
                            floor(extract(epoch from clock_timestamp()) * 1000)::bigint - ?
                        where session_id = ?
                        """, 1000L * expected, id);
                assertThat(getMe(account).statusCode()).isEqualTo(401);
                assertThat(getMe(account).statusCode()).isEqualTo(401);
            }
        } finally {
            jdbcTemplate.update("delete from owner_authorizations where id = ?", grantId);
        }
    }

    @Test
    void absoluteAndLegacySessionsFailClosedWithFreshIdleClocks() throws Exception {
        var buyer = newUser("absolute-policy");
        var legacy = newSession(buyer);
        var absoluteSocket = connectAndAuthenticate(buyer);
        try {
            assertThat(absoluteSocket.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            rewriteAuthenticatedAt(legacy, null);
            assertThat(getRequest("/api/v1/users/me", legacy).statusCode()).isEqualTo(401);
            long nearlyAbsolute = Instant.now().minus(Duration.ofHours(12)).plusSeconds(60).toEpochMilli();
            rewriteAuthenticatedAt(buyer, nearlyAbsolute);
            assertThat(getRequest("/api/v1/users/me", buyer).statusCode()).isEqualTo(200);
            assertThat(jdbcTemplate.queryForObject("""
                    select expiry_time from spring_session where session_id = ?
                    """, Long.class, sessionId(buyer.cookie())))
                    .isEqualTo(nearlyAbsolute + Duration.ofHours(12).toMillis());
            rewriteAuthenticatedAt(buyer, Instant.now().minus(Duration.ofHours(12)).toEpochMilli());
            assertThat(getMe(buyer).statusCode()).isEqualTo(401);
            assertRevokedOrRejected(absoluteSocket);
            assertThat(getMe(newSession(buyer)).statusCode()).isEqualTo(200);
        } finally {
            absoluteSocket.session.close();
        }
    }

    @Test
    void idleExpiredSocketClosesOnRevalidationWithoutHttpActivity() throws Exception {
        var buyer = newUser("idle-ws");
        String id = sessionId(buyer.cookie());
        long before = sessionActivity(id);
        var socket = connectAndAuthenticate(buyer);
        try {
            assertThat(socket.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            assertThat(sessionActivity(id)).isEqualTo(before);
            rewriteAuthenticatedAt(buyer, Instant.now().minus(Duration.ofHours(2)).toEpochMilli());
            jdbcTemplate.update("""
                    update spring_session set last_access_time =
                        floor(extract(epoch from clock_timestamp()) * 1000)::bigint - 1800000
                    where session_id = ?
                    """, id);
            revalidator.revalidateAll();
            assertRevokedOrRejected(socket);
            assertThat(getMe(buyer).statusCode()).isEqualTo(401);
        } finally {
            socket.session.close();
        }
    }

    @Test
    void concurrentLoginsEvictOldestWithUnrelatedSessionAndSocketPreservation() throws Exception {
        var first = newUser("session-cap");
        var unrelated = newUser("session-cap-unrelated");
        var oldestSocket = connectAndAuthenticate(first);
        var unrelatedSocket = connectAndAuthenticate(unrelated);
        try {
            assertThat(oldestSocket.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            assertThat(unrelatedSocket.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            var second = newSession(first);
            var third = newSession(first);
            newSession(first);
            newSession(first);
            assertThat(validator.sessionsForPrincipal(first.userId().toString())).hasSize(5);
            assertThat(failLogin(first.email())).isEqualTo(401);
            assertThat(getMe(first).statusCode()).isEqualTo(200);
            var a = CompletableFuture.supplyAsync(() -> newSessionForConcurrentTest(first));
            var b = CompletableFuture.supplyAsync(() -> newSessionForConcurrentTest(first));
            assertThat(getMe(a.get(20, TimeUnit.SECONDS)).statusCode()).isEqualTo(200);
            assertThat(getMe(b.get(20, TimeUnit.SECONDS)).statusCode()).isEqualTo(200);
            assertThat(validator.sessionsForPrincipal(first.userId().toString())).hasSize(5);
            assertThat(getMe(first).statusCode()).isEqualTo(401);
            assertThat(getMe(second).statusCode()).isEqualTo(401);
            assertThat(getMe(third).statusCode()).isEqualTo(200);
            assertThat(getMe(unrelated).statusCode()).isEqualTo(200);
            assertRevokedOrRejected(oldestSocket);
            assertThat(unrelatedSocket.session.isOpen()).isTrue();
            assertThat(jdbcTemplate.queryForObject("""
                    select count(*) from audit_logs where actor_id = ? and action = 'SESSION_LIMIT_EVICTION'
                    """, Long.class, first.userId())).isEqualTo(2L);
        } finally {
            oldestSocket.session.close();
            unrelatedSocket.session.close();
        }
    }

    private Credentials newSessionForConcurrentTest(Credentials account) {
        try {
            return newSession(account);
        } catch (Exception exception) {
            throw new IllegalStateException("Concurrent test login failed", exception);
        }
    }

    private long sessionActivity(String id) {
        return jdbcTemplate.queryForObject("select last_access_time from spring_session where session_id = ?", Long.class, id);
    }

    private void rewriteAuthenticatedAt(Credentials account, Long time) {
        String id = sessionId(account.cookie());
        var context = org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
        var authorities = List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_BUYER"));
        var token = new com.estatevista.authorization.SessionAuthenticationToken(
                account.userId().toString(), authorities, 0, time == null ? 0 : time);
        context.setAuthentication(token);
        jdbcTemplate.update("""
                update spring_session_attributes set attribute_bytes = ?
                where attribute_name = 'SPRING_SECURITY_CONTEXT' and session_primary_id = (
                  select primary_id from spring_session where session_id = ?)
                """, org.springframework.util.SerializationUtils.serialize(context), id);
        if (time != null) jdbcTemplate.update("update spring_session set creation_time = ? where session_id = ?", time, id);
    }

    @Test
    void authenticatedHandshakeAndConnectFrameAreAuthorized() throws Exception {
        Credentials user = newUser("connect");
        Connected connected = connectAndAuthenticate(user);
        try {
            assertThat(connected.handler.frames.take()).startsWith("CONNECTED");
            assertThat(activeCount()).isEqualTo(1);
        } finally {
            connected.session.close();
        }
    }

    @Test
    void connectFrameWithoutMatchingSessionCsrfTokenIsRejected() throws Exception {
        Credentials user = newUser("csrf");
        Connected connected = connect(user, user.cookie(), user.csrfToken() + "-tampered");
        try {
            String response = connected.handler.frames.poll(5, TimeUnit.SECONDS);
            assertThat(response == null || response.startsWith("ERROR")).isTrue();
            assertRevokedOrRejected(connected);
        } finally {
            connected.session.close();
        }
    }

    @Test
    void handshakeWithDisallowedOriginIsForbidden() throws Exception {
        Credentials user = newUser("origin");
        WebSocketHttpHeaders headers = handshakeHeaders(user.cookie(), "https://evil.example");
        assertThatThrownBy(() -> openSocket(headers))
                .hasMessageContaining("403");
    }

    @Test
    void handshakeWithClientIdentityOverrideIsForbidden() throws Exception {
        Credentials user = newUser("identity");
        WebSocketHttpHeaders headers = handshakeHeaders(user.cookie(), ORIGIN);
        headers.add("X-User-Id", user.userId().toString());
        assertThatThrownBy(() -> openSocket(headers))
                .hasMessageContaining("403");
    }

    @Test
    void handshakeWithQueryCredentialsIsForbidden() throws Exception {
        Credentials user = newUser("query");
        assertThatThrownBy(() -> openSocket(handshakeHeaders(user.cookie(), ORIGIN), "?token=secret"))
                .hasMessageContaining("403");
    }

    @Test
    void unauthenticatedHandshakeIsForbidden() throws Exception {
        assertThatThrownBy(() -> openSocket(handshakeHeaders(null, ORIGIN)))
                .hasMessageMatching(".*(401|403).*");
    }

    @Test
    void handshakeOriginMatrixRejectsMissingDuplicateMalformedAndUntrustedValues() throws Exception {
        Credentials user = newUser("origin-matrix");
        assertThatThrownBy(() -> openSocket(handshakeHeaders(user.cookie(), null)))
                .hasMessageContaining("403");

        WebSocketHttpHeaders duplicateOrigin = handshakeHeaders(user.cookie(), ORIGIN);
        duplicateOrigin.add(HttpHeaders.ORIGIN, ORIGIN);
        assertThatThrownBy(() -> openSocket(duplicateOrigin))
                .hasMessageContaining("403");

        assertThatThrownBy(() -> openSocket(handshakeHeaders(user.cookie(), "not-a-url")))
                .hasMessageContaining("403");
        assertThatThrownBy(() -> openSocket(handshakeHeaders(user.cookie(), "https://evil.example")))
                .hasMessageContaining("403");
        assertThat(countAuditEvents(AuditEventService.ACTION_WS_AUTH_FAILURE, "INVALID_ORIGIN"))
                .isGreaterThanOrEqualTo(1);
    }

    @Test
    void connectFrameCsrfMatrixRejectsMissingDuplicateStaleCrossSessionAndPreLoginTokens()
            throws Exception {
        Credentials user = newUser("csrf-matrix");
        Credentials otherUser = newUser("csrf-other");
        Credentials rotated = reauthenticate(user);
        String preLoginToken = anonymousCsrfToken();
        List<List<String>> rejectedTokens = List.of(
                List.of(),
                List.of(rotated.csrfToken(), rotated.csrfToken()),
                List.of(rotated.csrfToken() + "-tampered"),
                List.of(user.csrfToken()),
                List.of(otherUser.csrfToken()),
                List.of(preLoginToken));

        for (List<String> tokens : rejectedTokens) {
            Connected connected = connectWithCsrfHeaders(rotated, rotated.cookie(), "0,0", tokens);
            try {
                String frame = connected.handler.frames.poll(5, TimeUnit.SECONDS);
                assertThat(frame == null || frame.startsWith("ERROR")).isTrue();
                assertRevokedOrRejected(connected);
                awaitRegistryEmpty();
            } finally {
                connected.session.close();
            }
        }
        assertThat(countAuditEvents(AuditEventService.ACTION_WS_AUTH_FAILURE, "INVALID_CONNECT_CSRF"))
                .isGreaterThanOrEqualTo(1);
    }

    @Test
    void buyerAndAgentCanConnectButAdminHandshakeIsForbidden() throws Exception {
        Credentials buyer = newUser("role-buyer");
        Credentials agent = newUserWithRole("role-agent", "AGENT");
        Credentials admin = newUserWithRole("role-admin", "ADMIN");
        Connected buyerSocket = connectAndAuthenticate(buyer);
        Connected agentSocket = connectAndAuthenticate(agent);
        try {
            assertThat(buyerSocket.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            assertThat(agentSocket.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            assertThat(registry.forUser(buyer.userId())).hasSize(1);
            assertThat(registry.forUser(agent.userId())).hasSize(1);
            assertThatThrownBy(() -> openSocket(handshakeHeaders(admin.cookie(), ORIGIN)))
                    .hasMessageContaining("403");
            assertThat(countAuditEvents(AuditEventService.ACTION_WS_AUTH_FAILURE, "ROLE_NOT_ELIGIBLE"))
                    .isGreaterThanOrEqualTo(1);
        } finally {
            buyerSocket.session.close();
            agentSocket.session.close();
        }
    }

    @Test
    void subscriptionIsLimitedPerConnectionAndUnauthorizedDestinationsAreDenied() throws Exception {
        Credentials user = newUser("subscriptions");
        Connected connected = connectAndAuthenticate(user);
        try {
            assertThat(connected.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            send(connected.session,
                    "SUBSCRIBE\nid:s1\ndestination:/user/queue/messages\n\n\u0000");
            send(connected.session,
                    "SUBSCRIBE\nid:s2\ndestination:/user/queue/notifications\n\n\u0000");
            send(connected.session,
                    "SUBSCRIBE\nid:s3\ndestination:/user/queue/errors\n\n\u0000");
            send(connected.session,
                    "SUBSCRIBE\nid:s4\ndestination:/user/queue/messages\n\n\u0000");
            send(connected.session,
                    "SUBSCRIBE\nid:s5\ndestination:/topic/property-updates\n\n\u0000");
            assertRevokedOrRejected(connected);
        } finally {
            connected.session.close();
        }
    }

    @Test
    void duplicateSubscriptionIdIsRejected() throws Exception {
        Credentials user = newUser("duplicate-subscription");
        Connected connected = connectAndAuthenticate(user);
        try {
            assertThat(connected.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            send(connected.session,
                    "SUBSCRIBE\nid:s1\ndestination:/user/queue/messages\n\n\u0000");
            send(connected.session,
                    "SUBSCRIBE\nid:s1\ndestination:/user/queue/notifications\n\n\u0000");
            assertRevokedOrRejected(connected);
            assertThat(countAuditEvents(AuditEventService.ACTION_WS_AUTH_FAILURE, "SUBSCRIPTION_LIMIT"))
                    .isGreaterThanOrEqualTo(1);
        } finally {
            connected.session.close();
        }
    }

    @Test
    void oversizedStompFrameRevokesTheTransport() throws Exception {
        Credentials user = newUser("frame");
        Connected connected = connectAndAuthenticate(user);
        try {
            assertThat(connected.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            String payload = "SEND\ndestination:/app/chat.send\ncontent-type:application/json\n\n"
                    + "x".repeat(properties.getMaxFrameBytes() + 1024) + "\u0000";
            try {
                send(connected.session, payload);
            } catch (IllegalStateException | IOException closedWhileWriting) {
                // The container may tear down the transport before the client
                // finishes writing a frame above the inbound size limit. The
                // observed close below is the authoritative assertion.
            }
            assertRevokedOrRejected(connected);
        } finally {
            connected.session.close();
        }
    }

    @Test
    void nativeHeartbeatFramesRemainAuthenticatedAndDoNotEscapeTheBoundary() throws Exception {
        Credentials user = newUser("heartbeat");
        Connected connected = connect(user, user.cookie(), user.csrfToken(), "10000,10000");
        try {
            assertThat(connected.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            send(connected.session, "\n");
            send(connected.session,
                    "SUBSCRIBE\nid:s1\ndestination:/user/queue/messages\n\n\u0000");
            assertThat(activeCount()).isGreaterThanOrEqualTo(1);
        } finally {
            connected.session.close();
        }
    }

    @Test
    void logoutRevokesTheLiveTransport() throws Exception {
        Credentials user = newUser("logout");
        Connected connected = connectAndAuthenticate(user);
        try {
            assertThat(connected.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            assertThat(logout(user).statusCode()).isEqualTo(200);
            assertThat(connected.handler.closed.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS).getCode())
                    .isEqualTo(4003);
            assertThat(activeCount()).isZero();
        } finally {
            connected.session.close();
        }
    }

    @Test
    void logoutRevokesOnlyTheLoggedOutSessionAndLeavesOtherSessionsActive() throws Exception {
        Credentials firstSession = newUser("logout-isolation");
        Credentials secondSession = newSession(firstSession);
        Connected firstSocket = connectAndAuthenticate(firstSession);
        Connected secondSocket = connectAndAuthenticate(secondSession);
        try {
            assertThat(firstSocket.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            assertThat(secondSocket.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            assertThat(registry.forSpringSession(sessionId(firstSession.cookie()))).hasSize(1);
            assertThat(registry.forSpringSession(sessionId(secondSession.cookie()))).hasSize(1);

            assertThat(logout(firstSession).statusCode()).isEqualTo(200);
            assertThat(firstSocket.handler.closed.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS).getCode())
                    .isEqualTo(4003);
            assertThat(secondSocket.session.isOpen()).isTrue();
            assertThat(activeCount()).isEqualTo(1);
            assertThat(registry.forSpringSession(sessionId(firstSession.cookie()))).isEmpty();
            assertThat(registry.forSpringSession(sessionId(secondSession.cookie()))).hasSize(1);
        } finally {
            firstSocket.session.close();
            secondSocket.session.close();
        }
    }

    @Test
    void accountStatusInvalidationIsDetectedByIdleRevalidation() throws Exception {
        Credentials user = newUser("status");
        Connected connected = connectAndAuthenticate(user);
        try {
            assertThat(connected.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            jdbcTemplate.update(
                    "UPDATE users SET account_status = 'SUSPENDED' WHERE id = ?", user.userId());
            assertThat(revalidator.revalidateAll()).isGreaterThanOrEqualTo(1);
            assertThat(connected.handler.closed.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS).getCode())
                    .isEqualTo(4003);
            assertThat(activeCount()).isZero();
        } finally {
            connected.session.close();
        }
    }

    @Test
    void roleLossAndDeactivationAreDetectedByIdleRevalidation() throws Exception {
        Credentials agent = newUserWithRole("role-loss", "AGENT");
        Connected roleLossSocket = connectAndAuthenticate(agent);
        try {
            assertThat(roleLossSocket.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            jdbcTemplate.update(
                    "UPDATE users SET role_id = ? WHERE id = ?",
                    UUID.fromString("00000000-0000-0000-0000-000000000003"), agent.userId());
            assertThat(revalidator.revalidateAll()).isGreaterThanOrEqualTo(1);
            assertThat(roleLossSocket.handler.closed.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS).getCode())
                    .isEqualTo(4003);
            assertThat(activeCount()).isZero();
        } finally {
            roleLossSocket.session.close();
        }

        Credentials deactivated = newUser("deactivation");
        Connected deactivatedSocket = connectAndAuthenticate(deactivated);
        try {
            assertThat(deactivatedSocket.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            jdbcTemplate.update(
                    "UPDATE users SET account_status = 'INACTIVE' WHERE id = ?", deactivated.userId());
            assertThat(revalidator.revalidateAll()).isGreaterThanOrEqualTo(1);
            assertThat(deactivatedSocket.handler.closed.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS).getCode())
                    .isEqualTo(4003);
            assertThat(activeCount()).isZero();
        } finally {
            deactivatedSocket.session.close();
        }
        assertThat(countAuditEvents(
                AuditEventService.ACTION_WS_SESSION_REVOKED, "AUTHORIZATION_LOSS"))
                .isGreaterThanOrEqualTo(2);
    }

    @Test
    void pendingAndIdleConnectionsAreCleanedUpWhenActivityStops() throws Exception {
        Credentials user = newUser("idle-cleanup");
        int originalPendingTimeout = properties.getPendingHandshakeTimeoutMs();
        int originalStaleTimeout = properties.getStaleConnectionTimeoutMs();

        Connected pending = openSocket(handshakeHeaders(user.cookie(), ORIGIN));
        try {
            properties.setPendingHandshakeTimeoutMs(1);
            Thread.sleep(25);
            assertThat(revalidator.revalidateAll()).isGreaterThanOrEqualTo(1);
            assertRevokedOrRejected(pending);
            awaitRegistryEmpty();
        } finally {
            properties.setPendingHandshakeTimeoutMs(originalPendingTimeout);
            pending.session.close();
        }

        Connected idle = connectAndAuthenticate(user);
        try {
            assertThat(idle.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            properties.setStaleConnectionTimeoutMs(1);
            Thread.sleep(25);
            assertThat(revalidator.revalidateAll()).isGreaterThanOrEqualTo(1);
            assertThat(idle.handler.closed.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS).getCode())
                    .isEqualTo(4003);
            assertThat(activeCount()).isZero();
        } finally {
            properties.setStaleConnectionTimeoutMs(originalStaleTimeout);
            idle.session.close();
        }
    }

    @Test
    void socketLimitPerUserIsEnforced() throws Exception {
        Credentials user = newUser("socket-limit");
        java.util.List<Connected> sockets = new java.util.ArrayList<>();
        try {
            for (int index = 0; index < properties.getMaxSocketsPerUser(); index++) {
                Connected connected = connectAndAuthenticate(user);
                sockets.add(connected);
                assertThat(connected.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
                assertThat(connected.session.isOpen()).isTrue();
            }
            assertThatThrownBy(() -> connectAndAuthenticate(user))
                    .hasMessageContaining("403");
        } finally {
            for (Connected connected : sockets) {
                connected.session.close();
            }
        }
    }

    @Test
    void messageRateLimitIsEnforcedPerUserAndConversation() throws Exception {
        Credentials user = newUser("message-limit");
        Connected connected = connectAndAuthenticate(user);
        try {
            assertThat(connected.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            String conversationId = UUID.randomUUID().toString();
            int userLimit = rateLimitProperties.getWsMessageUser().getMaxAttempts();
            int conversationLimit = rateLimitProperties.getWsMessageConversation().getMaxAttempts();
            int limit = Math.min(userLimit, conversationLimit);
            for (int index = 0; index < limit; index++) {
                send(connected.session, "SEND\ndestination:/app/chat.send\ncontent-type:application/json\n\n"
                        + "{\"conversationId\":\"" + conversationId + "\",\"body\":\"x\"}\u0000");
            }
            send(connected.session, "SEND\ndestination:/app/chat.send\ncontent-type:application/json\n\n"
                    + "{\"conversationId\":\"" + conversationId + "\",\"body\":\"x\"}\u0000");
            assertRevokedOrRejected(connected);
        } finally {
            connected.session.close();
        }
    }

    @Test
    void connectionAttemptLimitIsEnforcedPerClientIp() throws Exception {
        Credentials user = newUser("attempts");
        int allowed = rateLimitProperties.getWsConnectionAttempt().getMaxAttempts();
        for (int attempt = 0; attempt < allowed; attempt++) {
            try {
                Connected socket = openSocket(handshakeHeaders(user.cookie(), ORIGIN));
                socket.session.close();
            } catch (IllegalStateException denied) {
                assertThat(denied).hasMessageContaining("403");
                break;
            }
        }
        assertThatThrownBy(() -> openSocket(handshakeHeaders(user.cookie(), ORIGIN)))
                .hasMessageContaining("403");
        assertThat(countAuditEvents(AuditEventService.ACTION_WS_AUTH_FAILURE, "RATE_LIMITED"))
                .isGreaterThanOrEqualTo(1);
    }

    @Test
    void pendingSocketCannotFrameBeforeConnectAndFailedConnectLeavesNoRegistryEntry() throws Exception {
        Credentials user = newUser("pending");
        Connected pending = openSocket(handshakeHeaders(user.cookie(), ORIGIN));
        try {
            send(pending.session, "SUBSCRIBE\nid:s1\ndestination:/user/queue/messages\n\n\u0000");
            assertRevokedOrRejected(pending);
            awaitRegistryEmpty();
        } finally {
            pending.session.close();
        }

        Connected failedConnect = connect(user, user.cookie(), user.csrfToken() + "-tampered");
        try {
            String response = failedConnect.handler.frames.poll(5, TimeUnit.SECONDS);
            assertThat(response == null || response.startsWith("ERROR")).isTrue();
            assertRevokedOrRejected(failedConnect);
            awaitRegistryEmpty();
        } finally {
            failedConnect.session.close();
        }
    }

    @Test
    void springSessionDeletionAndExpiryCloseLiveSocketsAndRejectLaterHandshakes() throws Exception {
        Credentials deletedUser = newUser("session-delete");
        String deletedSessionId = sessionId(deletedUser.cookie());
        Connected deleted = connectAndAuthenticate(deletedUser);
        try {
            assertThat(deleted.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            assertThat(activeCount()).isEqualTo(1);
            assertThat(registry.forSpringSession(deletedSessionId)).hasSize(1);
            validator.deleteSession(deletedSessionId);
            assertThat(validator.validate(
                    deletedSessionId, deletedUser.userId().toString(), deletedSessionId, false).valid())
                    .isFalse();
            revalidator.revalidateAll();
            assertThat(deleted.handler.closed.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS).getCode())
                    .isEqualTo(4003);
            assertThat(activeCount()).isZero();
        } finally {
            deleted.session.close();
        }
        assertThatThrownBy(() -> openSocket(handshakeHeaders(deletedUser.cookie(), ORIGIN)))
                .hasMessageMatching(".*(401|403).*");

        Credentials expiredUser = newUser("session-expiry");
        String expiredSessionId = sessionId(expiredUser.cookie());
        Connected expired = connectAndAuthenticate(expiredUser);
        try {
            assertThat(expired.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            long expiredAt = System.currentTimeMillis() - Duration.ofHours(1).toMillis();
            jdbcTemplate.update(
                    "UPDATE spring_session SET last_access_time = ?, expiry_time = ? WHERE session_id = ?",
                    expiredAt, expiredAt, expiredSessionId);
            assertThat(validator.validate(
                    expiredSessionId, expiredUser.userId().toString(), expiredSessionId, false).valid())
                    .isFalse();
            revalidator.revalidateAll();
            assertThat(expired.handler.closed.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS).getCode())
                    .isEqualTo(4003);
            assertThat(activeCount()).isZero();
        } finally {
            expired.session.close();
        }
    }

    @Test
    void accountWideRevocationClosesEverySocketAndDeletesIndexedSessions() throws Exception {
        Credentials firstSession = newUser("account-revoke");
        Credentials secondSession = newSession(firstSession);
        Connected first = connectAndAuthenticate(firstSession);
        Connected second = connectAndAuthenticate(secondSession);
        try {
            assertThat(first.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            assertThat(second.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            assertThat(validator.sessionsForPrincipal(firstSession.userId().toString())).hasSizeGreaterThanOrEqualTo(2);

            assertThat(revocation.revokeAccount(
                    firstSession.userId(), WebSocketSessionRevocationService.REASON_ACCOUNT_REVOKED))
                    .isEqualTo(2);
            assertThat(first.handler.closed.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS).getCode())
                    .isEqualTo(4003);
            assertThat(second.handler.closed.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS).getCode())
                    .isEqualTo(4003);
            assertThat(activeCount()).isZero();
            assertThat(validator.sessionsForPrincipal(firstSession.userId().toString())).isEmpty();
        } finally {
            first.session.close();
            second.session.close();
        }
    }

    @Test
    void sessionRotationClosesStaleSocketsAndRejectsStaleTokens() throws Exception {
        Credentials user = newUser("rotation");
        Connected stale = connectAndAuthenticate(user);
        try {
            assertThat(stale.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            Credentials rotated = reauthenticate(user);
            assertThat(rotated.cookie()).isNotEqualTo(user.cookie());
            revalidator.revalidateAll();
            assertThat(stale.handler.closed.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS).getCode())
                    .isEqualTo(4003);
            assertThat(activeCount()).isZero();
            assertThatThrownBy(() -> openSocket(handshakeHeaders(user.cookie(), ORIGIN)))
                    .hasMessageMatching(".*(401|403).*");

            Connected fresh = connectAndAuthenticate(rotated);
            try {
                assertThat(fresh.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            } finally {
                fresh.session.close();
            }
        } finally {
            stale.session.close();
        }
    }

    @Test
    void notificationEventReachesOnlyTheSubscribedRecipient() throws Exception {
        Credentials recipient = newUser("notify-owner");
        Credentials unrelated = newUser("notify-unrelated");
        Connected ownerSocket = connectAndAuthenticate(recipient);
        Connected unrelatedSocket = connectAndAuthenticate(unrelated);
        try {
            assertThat(ownerSocket.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            assertThat(unrelatedSocket.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            subscribeNotifications(ownerSocket);
            subscribeNotifications(unrelatedSocket);
            awaitNotificationSubscriptions(recipient.userId(), 1);
            awaitNotificationSubscriptions(unrelated.userId(), 1);

            UUID notificationId = UUID.randomUUID();
            UUID conversationId = UUID.randomUUID();
            insertNotificationFixture(recipient.userId(), notificationId, conversationId);
            notificationPublisher.publish(unrelated.userId(), createdEvent(notificationId, conversationId));
            notificationPublisher.publish(recipient.userId(), createdEvent(notificationId, conversationId));

            String frame = awaitFrameContaining(ownerSocket, NotificationContract.EVENT_CREATED);
            assertThat(frame).contains(notificationId.toString(), conversationId.toString());
            assertThat(frame).doesNotContain("\"body\"", "senderId", "recipientId", "cookie", "token");
            assertThat(unrelatedSocket.handler.frames.poll(1, TimeUnit.SECONDS)).isNull();
        } finally {
            ownerSocket.session.close();
            unrelatedSocket.session.close();
        }
    }

    @Test
    void notificationEventReachesEveryAuthorizedConnectionOfTheRecipient() throws Exception {
        Credentials recipient = newUser("notify-multi");
        Credentials secondSession = newSession(recipient);
        Connected first = connectAndAuthenticate(recipient);
        Connected second = connectAndAuthenticate(secondSession);
        try {
            assertThat(first.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            assertThat(second.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            subscribeNotifications(first);
            subscribeNotifications(second);
            awaitNotificationSubscriptions(recipient.userId(), 2);

            notificationPublisher.publish(
                    recipient.userId(), NotificationEvent.readAll(2, Instant.now()));

            assertThat(awaitFrameContaining(first, NotificationContract.EVENT_READ_ALL))
                    .contains("\"updatedCount\":2");
            assertThat(awaitFrameContaining(second, NotificationContract.EVENT_READ_ALL))
                    .contains("\"updatedCount\":2");
        } finally {
            first.session.close();
            second.session.close();
        }
    }

    @Test
    void revokedAndExpiredSessionsDoNotReceiveQueuedNotificationFrames() throws Exception {
        Credentials revoked = newUser("notify-revoked");
        Connected revokedSocket = connectAndAuthenticate(revoked);
        try {
            assertThat(revokedSocket.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            subscribeNotifications(revokedSocket);
            awaitNotificationSubscriptions(revoked.userId(), 1);
            UUID notificationId = UUID.randomUUID();
            UUID conversationId = UUID.randomUUID();
            insertNotificationFixture(revoked.userId(), notificationId, conversationId);
            assertThat(revocation.revokeSession(
                    sessionId(revoked.cookie()), WebSocketSessionRevocationService.REASON_LOGOUT))
                    .isEqualTo(1);
            assertThat(revokedSocket.handler.closed.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS).getCode())
                    .isEqualTo(4003);
            notificationPublisher.publish(revoked.userId(), createdEvent(notificationId, conversationId));
            assertThat(revokedSocket.handler.frames.poll(1, TimeUnit.SECONDS)).isNull();
        } finally {
            revokedSocket.session.close();
        }

        Credentials expired = newUser("notify-expired");
        Connected expiredSocket = connectAndAuthenticate(expired);
        try {
            assertThat(expiredSocket.handler.frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
            subscribeNotifications(expiredSocket);
            awaitNotificationSubscriptions(expired.userId(), 1);
            UUID notificationId = UUID.randomUUID();
            UUID conversationId = UUID.randomUUID();
            insertNotificationFixture(expired.userId(), notificationId, conversationId);
            long expiredAt = System.currentTimeMillis() - Duration.ofHours(1).toMillis();
            jdbcTemplate.update(
                    "UPDATE spring_session SET last_access_time = ?, expiry_time = ? WHERE session_id = ?",
                    expiredAt, expiredAt, sessionId(expired.cookie()));
            assertThat(revalidator.revalidateAll()).isGreaterThanOrEqualTo(1);
            assertThat(expiredSocket.handler.closed.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS).getCode())
                    .isEqualTo(4003);
            notificationPublisher.publish(expired.userId(), createdEvent(notificationId, conversationId));
            assertThat(expiredSocket.handler.frames.poll(1, TimeUnit.SECONDS)).isNull();
        } finally {
            expiredSocket.session.close();
        }
    }

    @Test
    void adminHandshakeRemainsForbiddenForNotificationDelivery() throws Exception {
        Credentials admin = newUserWithRole("notify-admin", "ADMIN");
        assertThatThrownBy(() -> openSocket(handshakeHeaders(admin.cookie(), ORIGIN)))
                .hasMessageContaining("403");
    }

    @Test
    void websocketAuditPayloadsContainOnlySafeClassifications() throws Exception {
        Credentials user = newUser("audit");
        Connected connected = connect(user, user.cookie(), "invalid-token");
        assertRevokedOrRejected(connected);
        connected.session.close();

        List<AuditRow> rows = awaitWebSocketAuditRows(user.userId());
        assertThat(rows).extracting(AuditRow::action).contains(
                AuditEventService.ACTION_WS_AUTH_FAILURE,
                AuditEventService.ACTION_WS_SESSION_REVOKED);
        for (AuditRow row : rows) {
            JsonNode node = objectMapper.readTree(row.payload());
            assertThat(row.actorId()).isEqualTo(user.userId());
            assertThat(row.action()).isIn(
                    AuditEventService.ACTION_WS_AUTH_FAILURE,
                    AuditEventService.ACTION_WS_SESSION_REVOKED);
            assertThat(row.entityId()).isEqualTo(UUID.fromString(node.path("correlationId").asText()));
            assertThat(node.path("outcome").asText()).isEqualTo(
                    AuditEventService.ACTION_WS_SESSION_REVOKED.equals(row.action())
                            ? "REVOKED" : "DENIED");
            assertThat(node.path("reason").asText()).matches("[A-Z_]{1,40}");
            assertThat(node.path("scope").asText()).isIn("connect", "session");
            assertThat(row.payload()).doesNotContain(
                    user.csrfToken(), user.cookie(), user.userId().toString());
        }
    }

    private static void subscribeNotifications(Connected connected) throws Exception {
        send(connected.session,
                "SUBSCRIBE\nid:notes\ndestination:/user/queue/notifications\n\n\u0000");
    }

    private void insertNotificationFixture(UUID recipientId, UUID notificationId, UUID conversationId) {
        jdbcTemplate.update("""
                insert into notifications(id, recipient_id, type, title, body, resource_type, resource_id, is_read, event_key)
                values (?, ?, 'NEW_MESSAGE', 'New message', 'Test notification', 'CONVERSATION', ?, false, ?)
                """, notificationId, recipientId, conversationId, "test:" + notificationId);
    }

    private static NotificationCreatedEvent createdEvent(UUID notificationId, UUID conversationId) {
        return new NotificationCreatedEvent(
                NotificationContract.EVENT_CREATED,
                notificationId,
                NotificationContract.NEW_MESSAGE,
                NotificationContract.NEW_MESSAGE_TITLE,
                NotificationContract.CONVERSATION_RESOURCE,
                conversationId,
                false,
                Instant.now());
    }

    private void awaitNotificationSubscriptions(UUID userId, int expectedCount)
            throws InterruptedException {
        long deadline = System.nanoTime() + TIMEOUT.toNanos();
        while (System.nanoTime() < deadline) {
            long ready = registry.forUser(userId).stream()
                    .filter(record -> record.subscriptions().contains("/user/queue/notifications"))
                    .count();
            if (ready >= expectedCount) {
                return;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("Notification subscription was not registered for " + userId);
    }

    private static String awaitFrameContaining(Connected connected, String needle)
            throws InterruptedException {
        long deadline = System.nanoTime() + TIMEOUT.toNanos();
        List<String> seen = new java.util.ArrayList<>();
        String frame;
        while ((frame = connected.handler.frames.poll(100, TimeUnit.MILLISECONDS)) != null) {
            seen.add(frame);
            if (frame.contains(needle)) {
                return frame;
            }
            if (System.nanoTime() >= deadline) {
                break;
            }
        }
        throw new AssertionError("No STOMP frame containing " + needle + "; seen=" + seen);
    }

    private Connected connectAndAuthenticate(Credentials user) throws Exception {
        return connect(user, user.cookie(), user.csrfToken(), "0,0");
    }

    private Connected connect(Credentials user, String cookie, String csrfToken) throws Exception {
        return connect(user, cookie, csrfToken, "0,0");
    }

    private Connected connect(
            Credentials user, String cookie, String csrfToken, String heartBeat) throws Exception {
        return connectWithCsrfHeaders(user, cookie, heartBeat, List.of(csrfToken));
    }

    private Connected connectWithCsrfHeaders(
            Credentials user, String cookie, String heartBeat, List<String> csrfTokens) throws Exception {
        Connected connected = openSocket(handshakeHeaders(cookie, ORIGIN));
        StringBuilder frame = new StringBuilder("CONNECT\naccept-version:1.2\nheart-beat:")
                .append(heartBeat).append('\n');
        for (String token : csrfTokens) {
            frame.append("X-CSRF-TOKEN:").append(token).append('\n');
        }
        frame.append('\n').append('\u0000');
        send(connected.session, frame.toString());
        return connected;
    }

    private Connected openSocket(WebSocketHttpHeaders headers) throws Exception {
        return openSocket(headers, "");
    }

    private Connected openSocket(WebSocketHttpHeaders headers, String query) throws Exception {
        StandardWebSocketClient client = new StandardWebSocketClient();
        TestWebSocketHandler handler = new TestWebSocketHandler();
        URI uri = URI.create("ws://localhost:" + port + WS_ENDPOINT + query);
        try {
            WebSocketSession session = client.execute(handler, headers, uri)
                    .get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
            return new Connected(session, handler);
        } catch (java.util.concurrent.ExecutionException exception) {
            Throwable cause = exception.getCause() == null ? exception : exception.getCause();
            throw new IllegalStateException(cause.getMessage(), cause);
        }
    }

    private static WebSocketHttpHeaders handshakeHeaders(String cookie, String origin) {
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        if (cookie != null) {
            headers.add(HttpHeaders.COOKIE, cookie);
        }
        if (origin != null) {
            headers.add(HttpHeaders.ORIGIN, origin);
        }
        return headers;
    }

    private static void send(WebSocketSession session, String frame) throws Exception {
        session.sendMessage(new TextMessage(frame));
    }

    private static void assertRevokedOrRejected(Connected connected) throws Exception {
        CloseStatus status = connected.handler.closed.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        // The framework may send ERROR/oversize close frames before the
        // revocation close frame reaches the client; both prove the transport
        // was terminated rather than left usable.
        assertThat(status.getCode()).isNotEqualTo(1000);
    }

    private HttpResponse<String> logout(Credentials user) throws Exception {
        return httpClient.send(
                HttpRequest.newBuilder(apiUri("/api/v1/auth/logout"))
                        .timeout(TIMEOUT)
                        .header(HttpHeaders.COOKIE, user.cookie())
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .header("X-CSRF-TOKEN", user.csrfToken())
                        .POST(HttpRequest.BodyPublishers.noBody())
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private String anonymousCsrfToken() throws Exception {
        HttpResponse<String> bootstrap = httpClient.send(
                HttpRequest.newBuilder(apiUri("/api/v1/auth/csrf"))
                        .timeout(TIMEOUT)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(bootstrap.statusCode()).isEqualTo(200);
        return bootstrap.headers().firstValue("X-CSRF-TOKEN").orElseThrow();
    }

    private Credentials newUserWithRole(String label, String roleName) throws Exception {
        Credentials user = newUser(label);
        UUID roleId = switch (roleName) {
            case "AGENT" -> UUID.fromString("00000000-0000-0000-0000-000000000002");
            case "ADMIN" -> UUID.fromString("00000000-0000-0000-0000-000000000003");
            default -> UUID.fromString("00000000-0000-0000-0000-000000000001");
        };
        jdbcTemplate.update("UPDATE users SET role_id = ? WHERE id = ?", roleId, user.userId());
        jdbcTemplate.update("delete from spring_session where session_id = ?", sessionId(user.cookie()));
        return newSession(user);
    }

    private Credentials newUser(String label) throws Exception {
        String email = "ws72-" + label + "-" + UUID.randomUUID() + "@example.com";
        String registerBody = """
                {"firstName":"Stage","lastName":"Seven","email":"%s","password":"%s","phone":"+919876543210"}
                """.formatted(email, PASSWORD);
        HttpResponse<String> registration = httpClient.send(
                HttpRequest.newBuilder(apiUri("/api/v1/auth/register"))
                        .timeout(TIMEOUT)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .POST(HttpRequest.BodyPublishers.ofString(registerBody))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(registration.statusCode()).isEqualTo(201);

        HttpResponse<String> bootstrap = httpClient.send(
                HttpRequest.newBuilder(apiUri("/api/v1/auth/csrf"))
                        .timeout(TIMEOUT)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(bootstrap.statusCode()).isEqualTo(200);
        String anonymousCookie = sessionCookie(bootstrap, null);
        String anonymousCsrf = bootstrap.headers().firstValue("X-CSRF-TOKEN").orElseThrow();

        String loginBody = """
                {"email":"%s","password":"%s"}
                """.formatted(email, PASSWORD);
        HttpResponse<String> login = httpClient.send(
                HttpRequest.newBuilder(apiUri("/api/v1/auth/login"))
                        .timeout(TIMEOUT)
                        .header(HttpHeaders.COOKIE, anonymousCookie)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .header("X-CSRF-TOKEN", anonymousCsrf)
                        .POST(HttpRequest.BodyPublishers.ofString(loginBody))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(login.statusCode()).isEqualTo(200);
        String cookie = sessionCookie(login, anonymousCookie);
        String csrfToken = login.headers().firstValue("X-CSRF-TOKEN").orElseThrow();
        JsonNode body = objectMapper.readTree(login.body());
        UUID userId = UUID.fromString(body.path("data").path("id").asText());
        return new Credentials(userId, cookie, csrfToken, email);
    }

    private URI apiUri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private static String sessionCookie(HttpResponse<String> response, String fallback) {
        List<String> cookies = response.headers().allValues("Set-Cookie");
        for (String cookie : cookies) {
            if (cookie.startsWith("EV_SESSION=")) {
                return cookie.substring(0, cookie.indexOf(';'));
            }
        }
        return fallback;
    }

    private static String sessionId(String cookie) {
        String value = cookie.startsWith("EV_SESSION=")
                ? cookie.substring("EV_SESSION=".length()) : cookie;
        // DefaultCookieSerializer base64-encodes the session identifier in the
        // cookie; the registry stores the decoded Spring Session identifier.
        return new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
    }

    private Credentials newSession(Credentials user) throws Exception {
        HttpResponse<String> bootstrap = httpClient.send(
                HttpRequest.newBuilder(apiUri("/api/v1/auth/csrf"))
                        .timeout(TIMEOUT)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(bootstrap.statusCode()).isEqualTo(200);
        String anonymousCookie = sessionCookie(bootstrap, null);
        String anonymousCsrf = bootstrap.headers().firstValue("X-CSRF-TOKEN").orElseThrow();
        String loginBody = """
                {"email":"%s","password":"%s"}
                """.formatted(user.email(), PASSWORD);
        HttpResponse<String> login = httpClient.send(
                HttpRequest.newBuilder(apiUri("/api/v1/auth/login"))
                        .timeout(TIMEOUT)
                        .header(HttpHeaders.COOKIE, anonymousCookie)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .header("X-CSRF-TOKEN", anonymousCsrf)
                        .POST(HttpRequest.BodyPublishers.ofString(loginBody))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(login.statusCode()).isEqualTo(200);
        return new Credentials(
                user.userId(),
                sessionCookie(login, anonymousCookie),
                login.headers().firstValue("X-CSRF-TOKEN").orElseThrow(),
                user.email());
    }

    private Credentials reauthenticate(Credentials user) throws Exception {
        String loginBody = """
                {"email":"%s","password":"%s"}
                """.formatted(user.email(), PASSWORD);
        HttpResponse<String> login = httpClient.send(
                HttpRequest.newBuilder(apiUri("/api/v1/auth/login"))
                        .timeout(TIMEOUT)
                        .header(HttpHeaders.COOKIE, user.cookie())
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .header("X-CSRF-TOKEN", user.csrfToken())
                        .POST(HttpRequest.BodyPublishers.ofString(loginBody))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(login.statusCode()).isEqualTo(200);
        return new Credentials(
                user.userId(),
                sessionCookie(login, user.cookie()),
                login.headers().firstValue("X-CSRF-TOKEN").orElseThrow(),
                user.email());
    }

    private void awaitRegistryEmpty() throws InterruptedException {
        long deadline = System.nanoTime() + TIMEOUT.toNanos();
        while (!registry.all().isEmpty() && System.nanoTime() < deadline) {
            Thread.sleep(25);
        }
        assertThat(registry.all()).isEmpty();
    }

    private long activeCount() {
        return registry.all().stream()
                .filter(record -> record.state() == WebSocketConnectionRegistry.State.AUTHENTICATED)
                .count();
    }

    /** Audit rows are written after the close frame reaches the client. */
    private List<AuditRow> awaitWebSocketAuditRows(UUID actorId) throws InterruptedException {
        long deadline = System.nanoTime() + TIMEOUT.toNanos();
        List<AuditRow> rows;
        do {
            rows = jdbcTemplate.query(
                    "SELECT actor_id, action, entity_id, after_data::text AS after_data "
                            + "FROM audit_logs WHERE actor_id = ? AND action IN (?, ?)",
                    (resultSet, rowNumber) -> new AuditRow(
                            resultSet.getObject("actor_id", UUID.class),
                            resultSet.getString("action"),
                            resultSet.getObject("entity_id", UUID.class),
                            resultSet.getString("after_data")),
                    actorId,
                    AuditEventService.ACTION_WS_AUTH_FAILURE,
                    AuditEventService.ACTION_WS_SESSION_REVOKED);
            if (rows.stream().anyMatch(row -> AuditEventService.ACTION_WS_AUTH_FAILURE.equals(row.action()))
                    && rows.stream().anyMatch(row -> AuditEventService.ACTION_WS_SESSION_REVOKED.equals(row.action()))) {
                return rows;
            }
            if (System.nanoTime() < deadline) {
                Thread.sleep(25);
            }
        } while (System.nanoTime() < deadline);
        return rows;
    }

    private int countAuditEvents(String action, String reason) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE action = ? AND after_data::text LIKE ?",
                Integer.class, action, "%" + reason + "%");
    }

    private record AuditRow(UUID actorId, String action, UUID entityId, String payload) {
    }

    private record Credentials(UUID userId, String cookie, String csrfToken, String email) {
    }

    private record Connected(WebSocketSession session, TestWebSocketHandler handler) {
    }

    private static final class TestWebSocketHandler extends AbstractWebSocketHandler {
        private final LinkedBlockingQueue<String> frames = new LinkedBlockingQueue<>();
        private final CompletableFuture<CloseStatus> closed = new CompletableFuture<>();

        @Override
        protected void handleTextMessage(WebSocketSession session, TextMessage message) {
            frames.add(message.getPayload());
        }

        @Override
        public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
            closed.complete(status);
        }

        @Override
        public void handleTransportError(WebSocketSession session, Throwable exception) {
            closed.complete(new CloseStatus(4003, exception.getClass().getSimpleName()));
        }
    }
}
