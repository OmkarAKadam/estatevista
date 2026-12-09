package com.estatevista.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import com.estatevista.authorization.AccountAuthorizationService;
import com.estatevista.authorization.SessionAuthenticationToken;
import com.estatevista.notification.service.NotificationService;
import com.estatevista.user.entity.AccountStatus;
import com.estatevista.user.entity.Role;
import com.estatevista.user.entity.User;
import com.estatevista.user.repository.RoleRepository;
import com.estatevista.user.repository.UserRepository;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Real-PostgreSQL verification of the Stage 8.3 recipient-owned REST surface.
 *
 * <p>Every HTTP case uses a real opaque Spring Session cookie and CSRF token.
 * Service-level concurrency cases call the real service against the same
 * database; no mock repository or in-memory notification store is used.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
class NotificationApiIntegrationTest {

    private static final String ORIGIN = "http://localhost:5500";
    private static final String PASSWORD = "Notification-Password-123";
    private static final String CSRF_HEADER = "X-CSRF-TOKEN";
    private static final String SESSION_COOKIE = "EV_SESSION";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private NotificationService notificationService;
    @Autowired private AccountAuthorizationService accounts;

    private final List<UUID> createdUserIds = new ArrayList<>();
    private final Set<String> createdSessionIds = new HashSet<>();

    @AfterEach
    void cleanUp() {
        for (String sessionId : createdSessionIds) {
            jdbcTemplate.update("DELETE FROM SPRING_SESSION WHERE SESSION_ID = ?", sessionId);
        }
        for (UUID userId : createdUserIds) {
            jdbcTemplate.update("DELETE FROM notifications WHERE recipient_id = ?", userId);
        }
        for (UUID userId : createdUserIds) {
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
        }
    }

    @Test
    void collectionIsRecipientScopedBoundedFilteredAndDeterministicallyOrdered() throws Exception {
        User buyer = persistUser("BUYER", "notes-buyer");
        User otherBuyer = persistUser("BUYER", "notes-other-buyer");
        User admin = persistUser("ADMIN", "notes-admin");

        Instant base = Instant.now().minusSeconds(600);
        List<UUID> buyerIds = new ArrayList<>();
        for (int index = 0; index < 7; index++) {
            UUID id = UUID.randomUUID();
            buyerIds.add(id);
            insertNotification(buyer.getId(), id, base.plusSeconds(index * 10L), index == 0);
        }
        for (int index = 0; index < 3; index++) {
            insertNotification(otherBuyer.getId(), UUID.randomUUID(), base.plusSeconds(index), false);
        }

        Session buyerSession = login(buyer.getEmail());
        MvcResult first = mockMvc.perform(listRequest(buyerSession).param("page", "0").param("size", "3"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].id").value(buyerIds.get(6).toString()))
                .andExpect(jsonPath("$.data[1].id").value(buyerIds.get(5).toString()))
                .andExpect(jsonPath("$.data[2].id").value(buyerIds.get(4).toString()))
                .andExpect(jsonPath("$.meta.page").value(0))
                .andExpect(jsonPath("$.meta.size").value(3))
                .andExpect(jsonPath("$.meta.totalElements").value(7))
                .andExpect(jsonPath("$.meta.totalPages").value(3))
                .andExpect(jsonPath("$.meta.hasNext").value(true))
                .andExpect(jsonPath("$.meta.hasPrevious").value(false))
                .andReturn();
        JsonNode firstBody = objectMapper.readTree(first.getResponse().getContentAsString());
        assertThat(firstBody.at("/data/0/body").asText()).isNotBlank();

        mockMvc.perform(listRequest(buyerSession).param("page", "2").param("size", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.meta.page").value(2))
                .andExpect(jsonPath("$.meta.hasNext").value(false))
                .andExpect(jsonPath("$.meta.hasPrevious").value(true));

        mockMvc.perform(listRequest(buyerSession).param("isRead", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(buyerIds.get(0).toString()))
                .andExpect(jsonPath("$.meta.totalElements").value(1));

        mockMvc.perform(listRequest(buyerSession).param("isRead", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.totalElements").value(6));

        Session otherSession = login(otherBuyer.getEmail());
        mockMvc.perform(listRequest(otherSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.meta.totalElements").value(3));

        Session adminSession = login(admin.getEmail());
        mockMvc.perform(listRequest(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data.length()").value(0))
                .andExpect(jsonPath("$.meta.totalElements").value(0));
    }

    @Test
    void unreadCountIsDatabaseBackedRecipientSpecificAndZeroWhenOwnedRowsAreAbsent() throws Exception {
        User buyer = persistUser("BUYER", "notes-count-buyer");
        User otherBuyer = persistUser("BUYER", "notes-count-other");
        User admin = persistUser("ADMIN", "notes-count-admin");
        Instant now = Instant.now();

        insertNotification(buyer.getId(), UUID.randomUUID(), now, false);
        insertNotification(buyer.getId(), UUID.randomUUID(), now.minusSeconds(1), false);
        insertNotification(buyer.getId(), UUID.randomUUID(), now.minusSeconds(2), true);
        insertNotification(otherBuyer.getId(), UUID.randomUUID(), now, false);
        long independentCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND is_read = false
                """, Long.class, buyer.getId());
        assertThat(independentCount).isEqualTo(2L);

        Session buyerSession = login(buyer.getEmail());
        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .cookie(buyerSession.cookie()).header(HttpHeaders.ORIGIN, ORIGIN))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.count").value(2));

        Session otherSession = login(otherBuyer.getEmail());
        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .cookie(otherSession.cookie()).header(HttpHeaders.ORIGIN, ORIGIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.count").value(1));

        Session adminSession = login(admin.getEmail());
        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .cookie(adminSession.cookie()).header(HttpHeaders.ORIGIN, ORIGIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.count").value(0));
    }

    @Test
    void individualReadIsOwnerOnlyIdempotentAndPreservesFirstReadAt() throws Exception {
        User buyer = persistUser("BUYER", "notes-read-buyer");
        User otherBuyer = persistUser("BUYER", "notes-read-other");
        UUID ownId = UUID.randomUUID();
        UUID alreadyReadId = UUID.randomUUID();
        UUID foreignId = UUID.randomUUID();
        Instant originalReadAt = Instant.now().minusSeconds(120);
        insertNotification(buyer.getId(), ownId, Instant.now(), false);
        insertNotification(buyer.getId(), alreadyReadId, Instant.now().minusSeconds(1), true);
        setReadAt(alreadyReadId, originalReadAt);
        insertNotification(otherBuyer.getId(), foreignId, Instant.now(), false);

        Session buyerSession = login(buyer.getEmail());
        mockMvc.perform(readRequest(buyerSession, ownId))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(ownId.toString()))
                .andExpect(jsonPath("$.data.isRead").value(true))
                .andExpect(jsonPath("$.data.readAt").isNotEmpty());
        Timestamp firstReadAt = readAt(ownId);
        assertThat(firstReadAt).isNotNull();

        mockMvc.perform(readRequest(buyerSession, ownId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isRead").value(true));
        assertThat(readAt(ownId)).isEqualTo(firstReadAt);

        mockMvc.perform(readRequest(buyerSession, alreadyReadId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isRead").value(true));
        assertThat(Duration.between(readAt(alreadyReadId).toInstant(), originalReadAt).abs())
                .isLessThanOrEqualTo(Duration.ofNanos(1_000));

        mockMvc.perform(readRequest(buyerSession, foreignId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
        mockMvc.perform(readRequest(buyerSession, UUID.randomUUID()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
        assertThat(isRead(foreignId)).isFalse();

        mockMvc.perform(patch("/api/v1/notifications/{id}/read", ownId)
                        .cookie(buyerSession.cookie()).header(HttpHeaders.ORIGIN, ORIGIN))
                .andExpect(status().isForbidden());
        mockMvc.perform(readRequest(buyerSession, ownId)
                        .header(HttpHeaders.ORIGIN, "https://evil.example"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/notifications/{id}/read", ownId)
                        .header(HttpHeaders.ORIGIN, ORIGIN))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    void bulkReadIsRecipientScopedIdempotentAndLeavesLaterNotificationsUnread() throws Exception {
        User buyer = persistUser("BUYER", "notes-bulk-buyer");
        User otherBuyer = persistUser("BUYER", "notes-bulk-other");
        List<UUID> own = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        UUID alreadyRead = UUID.randomUUID();
        UUID foreign = UUID.randomUUID();
        Instant protectedReadAt = Instant.now().minusSeconds(300);
        for (UUID id : own) {
            insertNotification(buyer.getId(), id, Instant.now(), false);
        }
        insertNotification(buyer.getId(), alreadyRead, Instant.now().minusSeconds(1), true);
        setReadAt(alreadyRead, protectedReadAt);
        insertNotification(otherBuyer.getId(), foreign, Instant.now(), false);

        Session buyerSession = login(buyer.getEmail());
        mockMvc.perform(patch("/api/v1/notifications/read-all")
                        .cookie(buyerSession.cookie())
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .header(CSRF_HEADER, buyerSession.csrfToken()))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.updatedCount").value(3));

        for (UUID id : own) {
            assertThat(isRead(id)).isTrue();
            assertThat(readAt(id)).isNotNull();
        }
        assertThat(Duration.between(readAt(alreadyRead).toInstant(), protectedReadAt).abs())
                .isLessThanOrEqualTo(Duration.ofNanos(1_000));
        assertThat(isRead(foreign)).isFalse();

        mockMvc.perform(patch("/api/v1/notifications/read-all")
                        .cookie(buyerSession.cookie())
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .header(CSRF_HEADER, buyerSession.csrfToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updatedCount").value(0));

        UUID later = UUID.randomUUID();
        insertNotification(buyer.getId(), later, Instant.now(), false);
        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .cookie(buyerSession.cookie()).header(HttpHeaders.ORIGIN, ORIGIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.count").value(1));
    }

    @Test
    void invalidPaginationAndFilterValuesAreRejectedSafely() throws Exception {
        User buyer = persistUser("BUYER", "notes-invalid-buyer");
        Session session = login(buyer.getEmail());

        mockMvc.perform(listRequest(session).param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BAD_REQUEST"));
        mockMvc.perform(listRequest(session).param("size", "0"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(listRequest(session).param("size", "51"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(listRequest(session).param("page", "2147483647").param("size", "2"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BAD_REQUEST"));
        mockMvc.perform(listRequest(session).param("isRead", "perhaps"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/notifications/unknown")
                        .cookie(session.cookie()).header(HttpHeaders.ORIGIN, ORIGIN))
                .andExpect(status().isForbidden());
    }

    @Test
    void concurrentIndividualAndBulkReadsAreIdempotent() throws Exception {
        User buyer = persistUser("BUYER", "notes-concurrent-buyer");
        UUID singleId = UUID.randomUUID();
        insertNotification(buyer.getId(), singleId, Instant.now(), false);
        List<UUID> bulkIds = IntStream.range(0, 5)
                .mapToObj(index -> UUID.randomUUID()).toList();
        for (UUID id : bulkIds) {
            insertNotification(buyer.getId(), id, Instant.now().minusSeconds(10), false);
        }
        Authentication authentication = auth(buyer.getId(), "BUYER");
        int workers = 8;
        ExecutorService executor = Executors.newFixedThreadPool(workers);
        try {
            List<Callable<String>> singleTasks = IntStream.range(0, workers)
                    .<Callable<String>>mapToObj(index -> () ->
                            notificationService.markRead(authentication, singleId).readAt().toString())
                    .toList();
            List<Future<String>> singleResults = singleTasks.stream().map(executor::submit).toList();
            Set<String> singleTimestamps = new HashSet<>();
            for (Future<String> result : singleResults) {
                singleTimestamps.add(result.get(30, TimeUnit.SECONDS));
            }
            assertThat(singleTimestamps).hasSize(1);

            List<Callable<Integer>> bulkTasks = IntStream.range(0, workers)
                    .<Callable<Integer>>mapToObj(index -> () ->
                            notificationService.markAllRead(authentication).updatedCount())
                    .toList();
            List<Future<Integer>> bulkResults = bulkTasks.stream().map(executor::submit).toList();
            int totalUpdated = 0;
            for (Future<Integer> result : bulkResults) {
                totalUpdated += result.get(30, TimeUnit.SECONDS);
            }
            assertThat(totalUpdated).isEqualTo(5);
        } finally {
            executor.shutdownNow();
        }
        assertThat(isRead(singleId)).isTrue();
        for (UUID id : bulkIds) {
            assertThat(isRead(id)).isTrue();
        }
        assertThat(notificationService.unreadCount(authentication).count()).isZero();
    }

    private MockHttpServletRequestBuilder listRequest(Session session) {
        return get("/api/v1/notifications")
                .cookie(session.cookie())
                .header(HttpHeaders.ORIGIN, ORIGIN);
    }

    private MockHttpServletRequestBuilder readRequest(Session session, UUID id) {
        return patch("/api/v1/notifications/{id}/read", id)
                .cookie(session.cookie())
                .header(HttpHeaders.ORIGIN, ORIGIN)
                .header(CSRF_HEADER, session.csrfToken());
    }

    private User persistUser(String roleName, String label) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User user = new User();
        user.setRole(role);
        user.setFirstName("Stage83");
        user.setLastName(label);
        user.setEmail(unique(label + "@example.com"));
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        user.setAccountStatus(AccountStatus.ACTIVE);
        UUID id = userRepository.saveAndFlush(user).getId();
        createdUserIds.add(id);
        return user;
    }

    private void insertNotification(UUID recipientId, UUID id, Instant createdAt, boolean isRead) {
        jdbcTemplate.update("""
                INSERT INTO notifications (
                    id, recipient_id, type, title, body, resource_type, resource_id,
                    is_read, read_at, created_at, event_key)
                VALUES (?, ?, 'NEW_MESSAGE', 'New message',
                        'You have a new conversation message.', 'CONVERSATION', ?, ?, ?, ?, ?)
                """, id, recipientId, UUID.randomUUID(), isRead,
                isRead ? Timestamp.from(createdAt) : null, Timestamp.from(createdAt),
                "test:" + id);
    }

    private void setReadAt(UUID id, Instant readAt) {
        jdbcTemplate.update(
                "UPDATE notifications SET read_at = ? WHERE id = ?",
                Timestamp.from(readAt), id);
    }

    private Timestamp readAt(UUID id) {
        return jdbcTemplate.queryForObject(
                "SELECT read_at FROM notifications WHERE id = ?", Timestamp.class, id);
    }

    private boolean isRead(UUID id) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "SELECT is_read FROM notifications WHERE id = ?", Boolean.class, id));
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
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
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

    private static Authentication auth(UUID userId, String role) {
        return new SessionAuthenticationToken(
                userId.toString(), List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }

    private static String unique(String label) {
        return (label + "-" + UUID.randomUUID()).toLowerCase(java.util.Locale.ROOT);
    }

    private record Session(Cookie cookie, String csrfToken) {
    }
}
