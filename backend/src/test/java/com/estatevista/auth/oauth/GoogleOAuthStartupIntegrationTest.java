package com.estatevista.auth.oauth;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;

import com.estatevista.EstateVistaApplication;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.builder.SpringApplicationBuilder;

@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
class GoogleOAuthStartupIntegrationTest {
    @Test
    void enabledMisconfigurationFailsFullApplicationWithoutPrintingValues() {
        assertThatThrownBy(() -> {
            try (var context = new SpringApplicationBuilder(EstateVistaApplication.class).profiles("test").run(
                    "--server.port=0", "--app.auth.google.enabled=true", "--app.auth.google.client-id=",
                    "--app.auth.google.client-secret=synthetic-secret",
                    "--app.auth.google.public-base-url=https://example.test/private-fixture-path")) {
                throw new AssertionError("Startup unexpectedly accepted invalid Google configuration");
            }
        }).hasStackTraceContaining("Google authentication is enabled but misconfigured")
                .hasStackTraceContaining("GOOGLE_CLIENT_ID")
                .hasStackTraceContaining("GOOGLE_PUBLIC_BASE_URL")
                .satisfies(exception -> {
                    var trace = new java.io.StringWriter();
                    exception.printStackTrace(new java.io.PrintWriter(trace));
                    assertThat(trace.toString()).doesNotContain("synthetic-secret", "private-fixture-path");
                });
    }
}
