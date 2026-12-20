package com.estatevista.seeding;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class ShowcaseProvisioningTest {
    private static final String HOST = "ep-example.us-east-2.aws.neon.tech";
    private static final String URL = "jdbc:postgresql://" + HOST + ":5432/estatevista_showcase"
            + "?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory&connectTimeout=10";
    private final MockEnvironment env = new MockEnvironment().withProperty("SHOWCASE_HOST", HOST)
            .withProperty("app.storage.cloudinary.enabled", "true").withProperty("app.email.enabled", "false");

    private SeedOptions options(boolean dryRun) {
        return new SeedOptions(SeedMode.FULL, dryRun, 100, 20, 15, 8, 80, 30, true, true,
                "estatevista_showcase", UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                UUID.randomUUID().toString(), null);
    }

    @Test
    void onlyExactDirectEndpointRoleDatabaseAndIsolatedProfileAreAccepted() {
        env.setActiveProfiles("showcase");
        var preview = options(true);
        ShowcaseProvisioning.checkTarget(env, "estatevista_showcase", "estatevista_app", URL, preview, false);
        for (String other : java.util.List.of(URL.replace("example", "wrong"), URL + "&sslmode=disable",
                URL.replace("verify-full", "require"))) {
            assertThatThrownBy(() -> ShowcaseProvisioning.checkTarget(env, "estatevista_showcase",
                    "estatevista_app", other, preview, false)).isInstanceOf(IllegalStateException.class);
        }
        assertThatThrownBy(() -> ShowcaseProvisioning.checkTarget(env, "wrong", "estatevista_app",
                URL, preview, false)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> ShowcaseProvisioning.checkTarget(env, "estatevista_showcase", "postgres",
                URL, preview, false)).isInstanceOf(IllegalStateException.class);
        env.setActiveProfiles("prod");
        assertThatThrownBy(() -> ShowcaseProvisioning.checkTarget(env, "estatevista_showcase", "estatevista_app",
                URL, preview, false)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void applyRequiresSeparateHostConfirmationAndRejectsRefresh() {
        env.setActiveProfiles("showcase");
        var apply = options(false);
        assertThatThrownBy(() -> ShowcaseProvisioning.checkTarget(env, "estatevista_showcase", "estatevista_app",
                URL, apply, false)).isInstanceOf(IllegalStateException.class);
        env.setProperty("SHOWCASE_CONFIRM_HOST", HOST);
        ShowcaseProvisioning.checkTarget(env, "estatevista_showcase", "estatevista_app", URL, apply, false);
        assertThatThrownBy(() -> ShowcaseProvisioning.checkTarget(env, "estatevista_showcase", "estatevista_app",
                URL, apply, true)).isInstanceOf(IllegalStateException.class);
    }
}
