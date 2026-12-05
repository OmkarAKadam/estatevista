package com.estatevista.seeding;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/**
 * Fully resolved, non-secret-bearing seed options.
 *
 * <p>Passwords are carried only long enough to hash a newly created account and
 * are never written to logs, summaries, or exception messages. The record's
 * {@link #toString()} redacts them.</p>
 */
public record SeedOptions(
        SeedMode mode,
        boolean dryRun,
        int propertyCount,
        int favoriteCount,
        int inquiryCount,
        int conversationCount,
        int messageCount,
        int notificationCount,
        boolean images,
        boolean interactions,
        String databaseConfirmation,
        String adminPassword,
        String agentPassword,
        String buyerPassword,
        Path imageDirectory) {

    public static SeedOptions defaults(SeedMode mode) {
        return new SeedOptions(
                mode,
                false,
                mode.defaultPropertyCount(),
                mode.favoriteCount(),
                mode.inquiryCount(),
                mode.conversationCount(),
                mode.messageCount(),
                mode.notificationCount(),
                false,
                true,
                null,
                null,
                null,
                null,
                null);
    }

    /**
     * Applies the safety boundary before any write. Production is rejected by
     * profile and by catalog name. A real run additionally requires the
     * operator to repeat the connected catalog name and to supply every seeded
     * account password explicitly.
     */
    public void validate(Environment environment, String catalog) {
        validate(environment, catalog, false);
    }

    void validate(Environment environment, String catalog, boolean refresh) {
        if (refresh && images) {
            throw new IllegalArgumentException("--refresh cannot be combined with --images");
        }
        if (environment.acceptsProfiles(Profiles.of("prod"))) {
            throw new IllegalStateException("Data seeding is refused under the prod profile");
        }
        if (catalog == null || catalog.isBlank()) {
            throw new IllegalStateException("The connected database catalog could not be resolved");
        }
        if (catalog.toLowerCase(Locale.ROOT).contains("prod")) {
            throw new IllegalStateException(
                    "Data seeding is refused for a production-looking catalog: " + catalog);
        }
        if (propertyCount < 1 || propertyCount > 1000) {
            throw new IllegalArgumentException("Property count must be between 1 and 1000");
        }
        requireNonNegative(favoriteCount, "favorite count");
        requireNonNegative(inquiryCount, "inquiry count");
        requireNonNegative(conversationCount, "conversation count");
        requireNonNegative(messageCount, "message count");
        requireNonNegative(notificationCount, "notification count");

        if (!dryRun || databaseConfirmation != null) {
            if (databaseConfirmation == null || databaseConfirmation.isBlank()) {
                throw new IllegalStateException(
                        "Real seeding requires --confirm-database=<connected catalog>");
            }
            if (!databaseConfirmation.equals(catalog)) {
                throw new IllegalStateException(
                        "Database confirmation does not match the connected catalog: " + catalog);
            }
            if (!dryRun && !refresh) {
                requirePassword(adminPassword, "SEED_ADMIN_PASSWORD");
                requirePassword(agentPassword, "SEED_AGENT_PASSWORD");
                requirePassword(buyerPassword, "SEED_BUYER_PASSWORD");
            }
        }

        if (images) {
            if (imageDirectory == null) {
                throw new IllegalStateException(
                        "Image seeding requires --image-dir or SEED_IMAGE_DIR");
            }
            if (!Files.isDirectory(imageDirectory)) {
                throw new IllegalStateException(
                        "Image directory does not exist or is not a directory: " + imageDirectory);
            }
        }
    }

    private static void requireNonNegative(int value, String label) {
        if (value < 0) {
            throw new IllegalArgumentException("The " + label + " must not be negative");
        }
    }

    private static void requirePassword(String value, String variable) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing required account password: " + variable);
        }
    }

    @Override
    public String toString() {
        return "SeedOptions[mode=" + mode
                + ", dryRun=" + dryRun
                + ", propertyCount=" + propertyCount
                + ", favoriteCount=" + favoriteCount
                + ", inquiryCount=" + inquiryCount
                + ", conversationCount=" + conversationCount
                + ", messageCount=" + messageCount
                + ", notificationCount=" + notificationCount
                + ", images=" + images
                + ", interactions=" + interactions
                + ", databaseConfirmation=" + databaseConfirmation
                + ", adminPassword=REDACTED"
                + ", agentPassword=REDACTED"
                + ", buyerPassword=REDACTED"
                + ", imageDirectory=" + imageDirectory + "]";
    }
}
