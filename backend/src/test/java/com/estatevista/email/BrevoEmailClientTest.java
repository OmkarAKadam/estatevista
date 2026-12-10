package com.estatevista.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class BrevoEmailClientTest {
    private static final String KEY = "synthetic-brevo-fixture";
    private static final String RECIPIENT = "test-inbox@example.test";
    private static final String SENDER = "sender@example.test";

    @Test
    void acceptsOnlyAcknowledgedMessagesAndDoesNotRetryFailures() throws Exception {
        var status = new AtomicInteger(201);
        var requests = new AtomicInteger();
        var body = new AtomicReference<String>();
        var key = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        try {
            server.createContext("/v3/smtp/email", exchange -> {
                requests.incrementAndGet();
                key.set(exchange.getRequestHeaders().getFirst("api-key"));
                body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                var reply = (status.get() == 201 ? "{\"messageId\":\"simulated\"}" : "{}").getBytes(StandardCharsets.UTF_8);
                try (exchange) {
                    exchange.sendResponseHeaders(status.get(), reply.length);
                    exchange.getResponseBody().write(reply);
                }
            });
            server.start();
            var client = new BrevoEmailClient(properties(true, KEY), JsonMapper.builder().build(), endpoint(server),
                    Duration.ofSeconds(3), false);
            var message = EmailTemplates.contact("Fixture", "visitor@example.test", "general", "A complete test message <script>");
            assertThat(client.send(RECIPIENT, "visitor@example.test", message)).isEqualTo(BrevoEmailClient.Outcome.ACCEPTED);
            var payload = JsonMapper.builder().build().readTree(body.get());
            assertThat(key.get()).isEqualTo(KEY);
            assertThat(payload.path("sender").path("email").asString()).isEqualTo(SENDER);
            assertThat(payload.path("to").get(0).path("email").asString()).isEqualTo(RECIPIENT);
            assertThat(payload.path("replyTo").path("email").asString()).isEqualTo("visitor@example.test");
            assertThat(payload.path("htmlContent").asString()).contains("&lt;script&gt;").doesNotContain("<script>");
            assertThat(payload.path("textContent").asString()).contains("test message");
            for (int failure : new int[] {400, 401, 403}) {
                status.set(failure);
                assertThat(client.send(RECIPIENT, null, message)).isEqualTo(BrevoEmailClient.Outcome.REJECTED);
            }
            status.set(429);
            assertThat(client.send(RECIPIENT, null, message)).isEqualTo(BrevoEmailClient.Outcome.THROTTLED);
            status.set(503);
            assertThat(client.send(RECIPIENT, null, message)).isEqualTo(BrevoEmailClient.Outcome.UNCONFIRMED);
            assertThat(requests.get()).isEqualTo(6);
            assertThat(client.send(RECIPIENT, "visitor@example.test\r\nBcc: unsafe@example.test", message))
                    .isEqualTo(BrevoEmailClient.Outcome.REJECTED);
            assertThat(requests.get()).isEqualTo(6);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void timesOutWithoutResending() throws Exception {
        var requests = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        try {
            server.createContext("/v3/smtp/email", exchange -> {
                requests.incrementAndGet();
                try (exchange) {
                    try { Thread.sleep(800); }
                    catch (InterruptedException exception) { Thread.currentThread().interrupt(); }
                }
            });
            server.start();
            var client = new BrevoEmailClient(properties(true, KEY), JsonMapper.builder().build(), endpoint(server),
                    Duration.ofMillis(500), false);
            assertThat(client.send(RECIPIENT, null, EmailTemplates.contact("Fixture", RECIPIENT, "other", "An example message")))
                    .isEqualTo(BrevoEmailClient.Outcome.UNCONFIRMED);
            assertThat(requests.get()).isEqualTo(1);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void validatesEnabledSettingsWithoutPrintingValues() {
        var codec = JsonMapper.builder().build();
        var unused = URI.create("http://127.0.0.1:1/v3/smtp/email");
        var disabled = new BrevoEmailClient(properties(false, ""), codec, unused, Duration.ofSeconds(1), true);
        assertThat(disabled.send(RECIPIENT, null, EmailTemplates.contact("Fixture", RECIPIENT, "general", "A test")))
                .isEqualTo(BrevoEmailClient.Outcome.DISABLED);
        assertThatThrownBy(() -> new BrevoEmailClient(properties(true, ""), codec, unused, Duration.ofSeconds(1), false))
                .hasMessageContaining("BREVO_API_KEY");
        assertThatThrownBy(() -> new BrevoEmailClient(properties(true, KEY), codec, unused, Duration.ofSeconds(1), true))
                .hasMessageContaining("EMAIL_PUBLIC_BASE_URL").hasMessageNotContaining(KEY);
        var token = "fixture-secret-code";
        var action = EmailTemplates.action(EmailTemplates.Action.PASSWORD_RECOVERY, "<em>Buyer</em>",
                "https://estatevista.example.test", token);
        assertThat(action.html()).contains("&lt;em&gt;Buyer&lt;/em&gt;", "?action=recovery");
        assertThat(action.subject()).doesNotContain(token);
        assertThat(action.toString()).doesNotContain(token);
        assertThat(action.html().substring(action.html().indexOf("href="), action.html().indexOf("\">Reset password")))
                .doesNotContain(token);
    }

    private static URI endpoint(HttpServer server) {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v3/smtp/email");
    }

    @Test
    void everyTransactionalVariantUsesTheSharedLayout() {
        String origin = "https://estatevista.example.test";
        String code = "<fixture-code>";
        for (var variant : EmailTemplates.Action.values()) {
            var message = EmailTemplates.action(variant, "Preview buyer", origin, code);
            assertSharedLayout(message);
            assertThat(message.html()).contains("One-time code", "&lt;fixture-code&gt;")
                    .containsPattern("Expires in (30 minutes|72 hours)")
                    .containsPattern("href=\"https://estatevista\\.example\\.test/activate\\.html\\?action=(buyer|invite|recovery)\"");
            assertThat(message.text()).contains("One-time code\n" + code);
        }
        var contact = EmailTemplates.contact("Preview sender", "sender@example.test", "<Topic>", "<Message>");
        assertSharedLayout(contact);
        assertThat(contact.html()).contains("&lt;Topic&gt;", "&lt;Message&gt;").doesNotContain("One-time code");
        assertThat(contact.text()).contains("<Topic>", "<Message>");
    }

    private static void assertSharedLayout(EmailTemplates.Message message) {
        assertThat(message.html()).contains("role=\"presentation\"", "max-width:600px", "bgcolor=\"#1E3A2E\"",
                "bgcolor=\"#FFFFFF\"", "bgcolor=\"#FAF8F5\"", "This email was sent by EstateVista.");
    }

    static BrevoProperties properties(boolean enabled, String key) {
        return new BrevoProperties(enabled, key, "EstateVista", SENDER, RECIPIENT, "http://localhost:8080");
    }
}
