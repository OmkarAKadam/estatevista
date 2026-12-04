package com.estatevista.seeding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;

class SeedOptionsTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void dryRunNeedsNoConfirmationOrPasswords() {
        SeedOptions options = options(true, false, null, null, null, null, null);
        MockEnvironment environment = new MockEnvironment();

        assertThatCode(() -> options.validate(environment, "estatevista_demo"))
                .doesNotThrowAnyException();
    }

    @Test
    void realRunRequiresAnExplicitMatchingDatabaseConfirmation() {
        MockEnvironment environment = new MockEnvironment();
        SeedOptions missing = options(false, false, null, "a", "b", "c", null);
        assertThatThrownBy(() -> missing.validate(environment, "estatevista_demo"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("--confirm-database");

        SeedOptions mismatch = options(false, false, "estatevista", "a", "b", "c", null);
        assertThatThrownBy(() -> mismatch.validate(environment, "estatevista_demo"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("does not match");

        SeedOptions matching = options(false, false, "estatevista_demo", "a", "b", "c", null);
        assertThatCode(() -> matching.validate(environment, "estatevista_demo"))
                .doesNotThrowAnyException();
    }

    @Test
    void realRunRequiresEveryAccountPassword() {
        MockEnvironment environment = new MockEnvironment();
        SeedOptions options = options(false, false, "estatevista_demo", null, "b", "c", null);

        assertThatThrownBy(() -> options.validate(environment, "estatevista_demo"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SEED_ADMIN_PASSWORD");
    }

    @Test
    void productionProfileAndProductionLookingCatalogAreRejected() {
        MockEnvironment production = new MockEnvironment();
        production.setActiveProfiles("prod");
        SeedOptions dryRun = options(true, false, null, null, null, null, null);

        assertThatThrownBy(() -> dryRun.validate(production, "estatevista_demo"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("prod profile");

        MockEnvironment ordinary = new MockEnvironment();
        assertThatThrownBy(() -> dryRun.validate(ordinary, "estatevista_prod"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("production-looking");
    }

    @Test
    void imageSeedingRequiresAnExistingDirectory() {
        MockEnvironment environment = new MockEnvironment();
        SeedOptions missingDirectory = options(true, true, null, null, null, null, null);
        assertThatThrownBy(() -> missingDirectory.validate(environment, "estatevista_demo"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("--image-dir");

        SeedOptions existingDirectory = options(
                true, true, null, null, null, null, temporaryDirectory);
        assertThatCode(() -> existingDirectory.validate(environment, "estatevista_demo"))
                .doesNotThrowAnyException();
    }

    @Test
    void negativeVolumesAreRejected() {
        MockEnvironment environment = new MockEnvironment();
        SeedOptions options = new SeedOptions(
                SeedMode.DEMO, true, 40, -1, 6, 3, 25, 15,
                false, true, null, null, null, null, null);

        assertThatThrownBy(() -> options.validate(environment, "estatevista_demo"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("favorite count");
    }

    @Test
    void toStringNeverContainsThePlaintextPasswords() {
        SeedOptions options = options(
                false, false, "estatevista_demo",
                "super-secret-admin", "super-secret-agent", "super-secret-buyer", null);

        assertThat(options.toString())
                .doesNotContain("super-secret-admin")
                .doesNotContain("super-secret-agent")
                .doesNotContain("super-secret-buyer")
                .contains("REDACTED");
    }

    private static SeedOptions options(
            boolean dryRun,
            boolean images,
            String confirmation,
            String adminPassword,
            String agentPassword,
            String buyerPassword,
            Path imageDirectory) {
        return new SeedOptions(
                SeedMode.DEMO,
                dryRun,
                SeedMode.DEMO.defaultPropertyCount(),
                SeedMode.DEMO.favoriteCount(),
                SeedMode.DEMO.inquiryCount(),
                SeedMode.DEMO.conversationCount(),
                SeedMode.DEMO.messageCount(),
                SeedMode.DEMO.notificationCount(),
                images,
                true,
                confirmation,
                adminPassword,
                agentPassword,
                buyerPassword,
                imageDirectory);
    }
}
