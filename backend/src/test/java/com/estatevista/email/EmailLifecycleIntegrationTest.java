package com.estatevista.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;
import com.estatevista.admin.service.AccountActionTokenService;
import com.sun.net.httpserver.HttpServer;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {
        "app.email.enabled=true", "app.email.api-key=synthetic-workflow-key",
        "app.email.sender-email=sender@example.test", "app.email.contact-recipient=inbox@example.test",
        "app.email.public-origin=http://localhost:8080", "app.rate-limit.account-activation.max-attempts=20"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
class EmailLifecycleIntegrationTest {
    private static final String PASSWORD = "Cycling!Meadow928";
    private static final String UPDATED = "Lavender!Orbit672";
    private static final String BASE = "/api/v1/auth/";
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;
    @Autowired ObjectMapper json;
    @Autowired Server provider;
    @Autowired PasswordEncoder encoder;
    @Autowired com.estatevista.auth.oauth.GoogleOAuthAccountService google;

    @Test
    void buyerActivationSurvivesRejectedEmailAndResendSupersedesOriginalToken() throws Exception {
        String email = address();
        provider.status = 403;
        var form = Map.of("firstName", "Fixture", "lastName", "Buyer", "email", email, "password", PASSWORD);
        String accepted = mvc.perform(request(BASE + "register", form)).andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        var failed = provider.take();
        provider.status = 201;
        UUID id = id(email);
        assertThat(accountStatus(id)).isEqualTo("INACTIVE");
        assertThat(mvc.perform(request(BASE + "register", form)).andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString()).isEqualTo(accepted);
        mvc.perform(request(BASE + "login", Map.of("email", email, "password", PASSWORD))).andExpect(status().isUnauthorized());
        String first = code(failed);
        assertThat(jdbc.queryForObject("select token_hash from account_action_tokens where user_id = ?", String.class, id))
                .isEqualTo(AccountActionTokenService.hash(first));
        // Advance the cooldown on the persisted fixture without sleeping.
        jdbc.update("update account_action_tokens set created_at=now()-interval '2 minutes' where user_id=?", id);
        mvc.perform(request(BASE + "activation/resend", Map.of("email", email))).andExpect(status().isAccepted());
        String replacement = code(provider.take());
        mvc.perform(request(BASE + "activation/confirm", Map.of("token", first))).andExpect(status().isBadRequest());
        mvc.perform(request(BASE + "recovery/complete", Map.of("token", replacement, "newPassword", UPDATED)))
                .andExpect(status().isBadRequest());
        mvc.perform(request(BASE + "activation/confirm", Map.of("token", replacement))).andExpect(status().isOk());
        mvc.perform(request(BASE + "activation/confirm", Map.of("token", replacement))).andExpect(status().isBadRequest());
        assertThat(accountStatus(id)).isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject("select email_verified_at is not null from users where id=?", Boolean.class, id)).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from users where email=?", Integer.class, email)).isEqualTo(1);
    }

    @Test
    void verifiedGoogleBuyerEstablishesPasswordAndRevokesSessionsWithSingleConsumption() throws Exception {
        String email = address();
        UUID id = insert(email, "BUYER", "ACTIVE", null, true);
        String subject = UUID.randomUUID().toString();
        jdbc.update("""
                insert into user_external_identities(id,user_id,provider,provider_subject,provider_email_verified)
                values (?,?,'GOOGLE',?,true)
                """, UUID.randomUUID(), id, subject);
        mvc.perform(request(BASE + "login", Map.of("email", email, "password", PASSWORD))).andExpect(status().isUnauthorized());
        String generic = mvc.perform(request(BASE + "recovery/request", Map.of("email", email)))
                .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        var mail = provider.take();
        assertThat(mail.path("subject").asString()).contains("Set your");
        assertThat(mvc.perform(request(BASE + "recovery/request", Map.of("email", address())))
                .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString()).isEqualTo(generic);
        long now = System.currentTimeMillis();
        jdbc.update("insert into spring_session values (?,?,?,?,?,?,?)", UUID.randomUUID().toString(),
                UUID.randomUUID().toString(), now, now, 1800, now + 1800000, id.toString());
        var payload = Map.of("token", code(mail), "newPassword", UPDATED);
        try (var executor = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> mvc.perform(request(BASE + "recovery/complete", payload)).andReturn().getResponse().getStatus());
            var second = executor.submit(() -> mvc.perform(request(BASE + "recovery/complete", payload)).andReturn().getResponse().getStatus());
            assertThat(java.util.List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 400);
        }
        assertThat(jdbc.queryForObject("select count(*) from spring_session where principal_name=?", Integer.class, id.toString())).isZero();
        assertThat(jdbc.queryForObject("select count(*) from user_external_identities where user_id=?", Integer.class, id)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from audit_logs where entity_id=? and action='BUYER_PASSWORD_ESTABLISHED'",
                Integer.class, id)).isEqualTo(1);
        mvc.perform(request(BASE + "login", Map.of("email", email, "password", UPDATED)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value(id.toString()));
        assertThat(google.authenticateOrRegister(new com.estatevista.auth.oauth.GoogleOAuthAccountService.GooglePrincipal(
                subject, email, true, "Fixture", "Account")).user().id()).isEqualTo(id);
    }

    @Test
    void recoveryRejectsExpiredCodesAndSuspensionAndRetainsOriginalRole() throws Exception {
        String email = address();
        UUID id = insert(email, "BUYER", "ACTIVE", encoder.encode(PASSWORD), true);
        mvc.perform(request(BASE + "recovery/request", Map.of("email", email))).andExpect(status().isAccepted());
        String expired = code(provider.take());
        jdbc.update("""
                update account_action_tokens set created_at=now()-interval '2 hours',expires_at=now()-interval '1 hour'
                where user_id=?
                """, id);
        mvc.perform(request(BASE + "recovery/complete", Map.of("token", expired, "newPassword", UPDATED)))
                .andExpect(status().isBadRequest());
        mvc.perform(request(BASE + "recovery/request", Map.of("email", email))).andExpect(status().isAccepted());
        String current = code(provider.take());
        jdbc.update("update users set account_status='SUSPENDED' where id=?", id);
        mvc.perform(request(BASE + "recovery/complete", Map.of("token", current, "newPassword", UPDATED)))
                .andExpect(status().isBadRequest());
        assertThat(accountStatus(id)).isEqualTo("SUSPENDED");
        jdbc.update("update users set account_status='ACTIVE' where id=?", id);
        mvc.perform(request(BASE + "recovery/complete", Map.of("token", current, "newPassword", UPDATED)))
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select count(*) from audit_logs where entity_id=? and action='BUYER_PASSWORD_RECOVERED'",
                Integer.class, id)).isEqualTo(1);
        mvc.perform(request(BASE + "login", Map.of("email", email, "password", PASSWORD)))
                .andExpect(status().isUnauthorized());
        mvc.perform(request(BASE + "login", Map.of("email", email, "password", UPDATED)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value(id.toString()));
    }

    @Test
    void contactValidatesOriginCsrfFieldsAndReportsOnlyProviderAcceptance() throws Exception {
        var contact = Map.of("name", "Test & Buyer", "email", "visitor@example.test", "subject", "general",
                "message", "A detailed message <script> with markup");
        mvc.perform(post("/api/v1/contact").contentType("application/json").content(json.writeValueAsString(contact)))
                .andExpect(status().isForbidden());
        mvc.perform(request("/api/v1/contact", contact)).andExpect(status().isAccepted());
        var mail = provider.take();
        assertThat(mail.path("to").get(0).path("email").asString()).isEqualTo("inbox@example.test");
        assertThat(mail.path("replyTo").path("email").asString()).isEqualTo("visitor@example.test");
        assertThat(mail.path("htmlContent").asString()).doesNotContain("<script>");
        var invalid = new java.util.HashMap<String, String>(contact);
        invalid.put("recipient", "other@example.test");
        mvc.perform(request("/api/v1/contact", invalid)).andExpect(status().isBadRequest());
        invalid.remove("recipient");
        invalid.put("message", "too short");
        mvc.perform(request("/api/v1/contact", invalid)).andExpect(status().isBadRequest());
        provider.status = 502;
        try {
            mvc.perform(request("/api/v1/contact", contact)).andExpect(status().isServiceUnavailable());
            provider.take();
        } finally {
            provider.status = 201;
        }
    }

    @Test
    void authorizedOwnerInvitesAgentWithoutReturningTheRawCode() throws Exception {
        UUID owner = insert(address(), "ADMIN", "ACTIVE", encoder.encode(PASSWORD), true);
        jdbc.update("insert into owner_authorizations(id,user_id) values (?,?)", UUID.randomUUID(), owner);
        try {
            var invited = address();
            var body = Map.of("role", "AGENT", "firstName", "Fixture", "lastName", "Agent", "email", invited,
                    "agencyName", "Fixture Realty", "currentPassword", PASSWORD);
            mvc.perform(request("/api/v1/admin/users", body).with(user(UUID.randomUUID().toString()).roles("ADMIN")))
                    .andExpect(status().isForbidden());
            mvc.perform(request("/api/v1/admin/users", body).with(user(owner.toString()).roles("ADMIN")))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.data.activationToken").doesNotExist());
            var mail = provider.take();
            assertThat(mail.path("subject").asString()).contains("agent invitation");
            mvc.perform(request(BASE + "reset-password", Map.of("token", code(mail), "newPassword", UPDATED)))
                    .andExpect(status().isOk());
            assertThat(accountStatus(id(invited))).isEqualTo("ACTIVE");
            assertThat(jdbc.queryForObject("select r.name from users u join roles r on r.id=u.role_id where u.id=?",
                    String.class, id(invited))).isEqualTo("AGENT");
        } finally {
            jdbc.update("delete from owner_authorizations where user_id=?", owner);
        }
    }

    @Test
    void populatedV23UpgradePreservesHistoricalInvitationToken() {
        String schema = "stage32_" + UUID.randomUUID().toString().replace("-", "");
        var old = Flyway.configure().dataSource(dataSource).schemas(schema).target("23").load();
        var current = Flyway.configure().dataSource(dataSource).schemas(schema).load();
        UUID historicalUser = UUID.randomUUID();
        try {
            old.migrate();
            jdbc.update("insert into " + schema + ".users(id,role_id,first_name,last_name,email,account_status) "
                    + "select ?,id,'Historical','Agent',?,'INACTIVE' from " + schema + ".roles where name='AGENT'",
                    historicalUser, address());
            jdbc.update("insert into " + schema + ".account_action_tokens(id,user_id,purpose,token_hash,expires_at) "
                    + "values (?,?,'ACCOUNT_ACTIVATION',?,now()+interval '1 hour')",
                    UUID.randomUUID(), historicalUser, "a".repeat(64));
            assertThat(current.migrate().migrationsExecuted).isEqualTo(5);
            current.validate();
            assertThat(jdbc.queryForObject("select purpose from " + schema + ".account_action_tokens where user_id=?",
                    String.class, historicalUser)).isEqualTo("ACCOUNT_ACTIVATION");
        } finally {
            jdbc.execute("drop schema if exists " + schema + " cascade");
        }
    }

    private MockHttpServletRequestBuilder request(String path, Object body) {
        return post(path).header("Origin", "http://localhost:5500").with(csrf()).contentType("application/json")
                .content(json.writeValueAsString(body));
    }

    private UUID id(String address) {
        return jdbc.queryForObject("select id from users where email=?", UUID.class, address);
    }

    private String accountStatus(UUID id) {
        return jdbc.queryForObject("select account_status from users where id=?", String.class, id);
    }

    private UUID insert(String email, String role, String status, String hash, boolean verified) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into users(id,role_id,first_name,last_name,email,account_status,password_hash,email_verified_at)
                select ?,id,'Fixture','Account',?,?,?,case when ? then now() else null end from roles where name=?
                """, id, email, status, hash, verified, role);
        return id;
    }

    private static String address() { return "stage32-" + UUID.randomUUID() + "@example.test"; }

    private static String code(JsonNode message) {
        var matcher = java.util.regex.Pattern.compile("One-time code\\R([A-Za-z0-9_-]{43})")
                .matcher(message.path("textContent").asString());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    @TestConfiguration
    static class ControlledEmail {
        @Bean(destroyMethod = "close") Server simulatedEmail(ObjectMapper json) throws Exception { return new Server(json); }
        @Bean @Primary BrevoEmailClient localBrevo(BrevoProperties properties, ObjectMapper json, Server server) {
            return new BrevoEmailClient(properties, json, server.endpoint(), Duration.ofSeconds(3), false);
        }
    }

    static final class Server implements AutoCloseable {
        private final HttpServer http;
        private final LinkedBlockingQueue<JsonNode> requests = new LinkedBlockingQueue<>();
        volatile int status = 201;

        Server(ObjectMapper json) throws Exception {
            http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            http.createContext("/v3/smtp/email", exchange -> {
                try (exchange) {
                    var request = json.readTree(exchange.getRequestBody().readAllBytes());
                    byte[] body = "{\"messageId\":\"fixture\"}".getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(status, body.length);
                    exchange.getResponseBody().write(body);
                    requests.add(request);
                }
            });
            http.start();
        }

        URI endpoint() { return URI.create("http://127.0.0.1:" + http.getAddress().getPort() + "/v3/smtp/email"); }

        JsonNode take() throws InterruptedException {
            JsonNode request = requests.poll(10, TimeUnit.SECONDS);
            assertThat(request).isNotNull();
            return request;
        }

        @Override public void close() { http.stop(0); }
    }
}
