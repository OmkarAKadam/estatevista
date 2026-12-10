package com.estatevista.email;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class BrevoEmailClient {
    private static final Logger log = LoggerFactory.getLogger(BrevoEmailClient.class);
    public enum Outcome { ACCEPTED, DISABLED, REJECTED, THROTTLED, UNCONFIRMED }

    private final BrevoProperties properties;
    private final ObjectMapper json;
    private final HttpClient http;
    private final URI endpoint;
    private final Duration timeout;

    @Autowired
    public BrevoEmailClient(BrevoProperties properties, ObjectMapper json, Environment environment) {
        this(properties, json, URI.create("https://api.brevo.com/v3/smtp/email"), Duration.ofSeconds(8),
                environment.matchesProfiles("prod"));
    }

    BrevoEmailClient(BrevoProperties properties, ObjectMapper json, URI endpoint, Duration timeout, boolean production) {
        properties.validate(production);
        this.properties = properties;
        this.json = json;
        this.endpoint = endpoint;
        this.timeout = timeout;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER).build();
    }

    public Outcome send(String recipient, String replyTo, EmailTemplates.Message message) {
        if (!properties.enabled()) return Outcome.DISABLED;
        if (!BrevoProperties.validAddress(recipient) || (replyTo != null && !BrevoProperties.validAddress(replyTo))) {
            return Outcome.REJECTED;
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("sender", Map.of("name", properties.senderName(), "email", properties.senderEmail()));
        body.put("to", List.of(Map.of("email", recipient)));
        if (replyTo != null) body.put("replyTo", Map.of("email", replyTo));
        body.put("subject", message.subject());
        body.put("textContent", message.text());
        body.put("htmlContent", message.html());
        try {
            var request = HttpRequest.newBuilder(endpoint).timeout(timeout)
                    .header("api-key", properties.apiKey())
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(body)))
                    .build();
            var response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            int status = response.statusCode();
            if (status == 201) {
                if (response.body().length > 8192) return Outcome.UNCONFIRMED;
                return json.readTree(response.body()).path("messageId").asText("").isBlank()
                        ? Outcome.UNCONFIRMED : Outcome.ACCEPTED;
            }
            log.warn("Brevo returned HTTP {}", status);
            if (status == 429) return Outcome.THROTTLED;
            return status >= 400 && status < 500 && status != 408 ? Outcome.REJECTED : Outcome.UNCONFIRMED;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return Outcome.UNCONFIRMED;
        } catch (IOException | RuntimeException exception) {
            return Outcome.UNCONFIRMED;
        }
    }
}
