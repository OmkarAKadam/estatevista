package com.estatevista.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

/**
 * Real-server verification of FA-002: an unknown public document route renders
 * the packaged branded 404 with HTTP 404, while API, Actuator, WebSocket and
 * non-GET requests keep their existing denial contracts.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
class PublicDocumentRoutingIntegrationTest {

    @LocalServerPort
    private int port;

    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void unknownPublicDocumentRendersBrandedNotFound() throws Exception {
        HttpResponse<String> response = send(
                HttpRequest.newBuilder(uri("/this-page-does-not-exist"))
                        .header("Accept", "text/html")
                        .GET());

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.headers().firstValue("Content-Type").orElse(""))
                .contains("text/html");
        assertThat(response.body())
                .contains("Page not found")
                .contains("/assets/css/theme.css");
    }

    @Test
    void unknownApiRouteKeepsTheUnauthorizedJsonEnvelope() throws Exception {
        HttpResponse<String> response = send(
                HttpRequest.newBuilder(uri("/api/v1/not-implemented"))
                        .header("Accept", "application/json")
                        .GET());

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("Content-Type").orElse(""))
                .contains("application/json");
        assertThat(response.body()).contains("UNAUTHORIZED");
    }

    @Test
    void actuatorAndWebSocketPathsRemainDenied() throws Exception {
        assertThat(send(HttpRequest.newBuilder(uri("/actuator/beans")).GET())
                .statusCode()).isEqualTo(401);
        assertThat(send(HttpRequest.newBuilder(uri("/ws")).GET())
                .statusCode()).isEqualTo(401);
    }

    @Test
    void nonGetDocumentRouteRemainsDenied() throws Exception {
        HttpResponse<String> response = send(
                HttpRequest.newBuilder(uri("/this-page-does-not-exist"))
                        .POST(HttpRequest.BodyPublishers.noBody()));

        // CSRF rejects a state-changing request before authorization; the path
        // never reaches the document fallback.
        assertThat(response.statusCode()).isEqualTo(403);
    }

    @Test
    void existingPublicDocumentStillServesNormally() throws Exception {
        HttpResponse<String> response = send(
                HttpRequest.newBuilder(uri("/about.html"))
                        .header("Accept", "text/html")
                        .GET());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("EstateVista");
    }

    private HttpResponse<String> send(HttpRequest.Builder builder) throws Exception {
        return client.send(builder.header("Accept-Language", "en").build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}
