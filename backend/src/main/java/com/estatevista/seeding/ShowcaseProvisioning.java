package com.estatevista.seeding;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcOperations;

/** Additional restrictions on the reserved hosted catalogue, including retries. */
final class ShowcaseProvisioning {
    static final String DATABASE = "estatevista_showcase";

    private ShowcaseProvisioning() {}

    static boolean required(Environment env, String catalog) {
        return DATABASE.equals(catalog) || env.acceptsProfiles(Profiles.of("showcase"))
                || env.containsProperty("SHOWCASE_HOST");
    }

    static void checkTarget(Environment env, String catalog, String role, String url,
                            SeedOptions options, boolean refresh) {
        String host = env.getRequiredProperty("SHOWCASE_HOST");
        String expected = "jdbc:postgresql://" + host + ":5432/" + DATABASE
                + "?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory&connectTimeout=10";
        if (!List.of(env.getActiveProfiles()).equals(List.of("showcase"))
                || !host.matches("ep-[a-z0-9-]+(?:\\.[a-z0-9-]+)+\\.neon\\.tech")
                || host.contains("-pooler.") || !expected.equals(url)
                || !DATABASE.equals(catalog) || !"estatevista_app".equals(role)
                || !DATABASE.equals(options.databaseConfirmation())
                || !env.getRequiredProperty("app.storage.cloudinary.enabled", Boolean.class)
                || env.getRequiredProperty("app.email.enabled", Boolean.class)) {
            throw new IllegalStateException("Hosted target, profile or provider settings do not match");
        }
        if (refresh || options.mode() != SeedMode.FULL || !options.images() || !options.interactions()
                || options.propertyCount() != 100 || options.favoriteCount() != 20
                || options.inquiryCount() != 15 || options.conversationCount() != 8
                || options.messageCount() != 80 || options.notificationCount() != 30) {
            throw new IllegalStateException("Only the complete image-enabled Full plan is allowed");
        }
        if (!options.dryRun()) {
            List<String> passwords = List.of(options.adminPassword(), options.agentPassword(), options.buyerPassword());
            if (!host.equals(env.getProperty("SHOWCASE_CONFIRM_HOST"))
                    || passwords.stream().distinct().count() != 3
                    || passwords.stream().anyMatch(value -> !value.matches("[!-~]{24,64}"))) {
                throw new IllegalStateException("Confirm the direct host and supply three distinct generated passwords");
            }
        }
    }

    static void prepare(Environment env, JdbcOperations jdbc, SeedOptions options, boolean refresh,
                        String catalog, SeedPlan plan, SeedImageWriter images) {
        String url = jdbc.execute((ConnectionCallback<String>) c -> c.getMetaData().getURL());
        checkTarget(env, catalog, jdbc.queryForObject("select current_user", String.class), url, options, refresh);
        String folder = env.getRequiredProperty("app.storage.cloudinary.folder");
        if (!folder.matches("estatevista/showcase-[a-f0-9]{32}")) {
            throw new IllegalStateException("Use a dedicated showcase media prefix");
        }
        List<String> ids = inventory(plan, images, options.imageDirectory(), folder);
        checkState(jdbc, ids);
        // Save before the first external operation, including for ambiguous commit outcomes.
        Path file = Path.of(env.getRequiredProperty("SHOWCASE_MANIFEST"));
        try {
            if (Files.exists(file)) {
                if (!Files.readAllLines(file).equals(ids)) {
                    throw new IllegalStateException("Media inventory differs from the previous run");
                }
            } else {
                Files.write(file, ids, StandardOpenOption.CREATE_NEW);
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot preserve the media inventory");
        }
    }

    static List<String> inventory(SeedPlan plan, SeedImageWriter images, Path root, String folder) {
        var ids = new java.util.ArrayList<String>();
        for (PropertySpec spec : plan.properties()) {
            if (!spec.publishTarget()) {
                continue;
            }
            if (images.filesFor(root, spec.category(), spec.subtype()).size() != 3) {
                throw new IllegalStateException("Supply exactly three licensed images for " + spec.subtype());
            }
            UUID property = SeedIds.property(spec.index());
            for (int i = 0; i < 3; i++) {
                ids.add(folder + "/" + property + "/" + SeedIds.propertyImage(property, i));
            }
        }
        return List.copyOf(ids);
    }

    static void checkState(JdbcOperations jdbc, List<String> ids) {
        Set<UUID> users = new HashSet<>(jdbc.queryForList("select id from users limit 4", UUID.class));
        int properties = jdbc.queryForObject("select count(*) from properties", Integer.class);
        List<String> stored = jdbc.queryForList("select storage_public_id from property_images limit 271", String.class);
        if (users.isEmpty() && properties == 0 && stored.isEmpty()) {
            return;
        }
        if (!users.equals(Set.of(SeedIds.account("admin"), SeedIds.account("agent"), SeedIds.account("buyer")))
                || properties != 100 || stored.size() != 270 || !new HashSet<>(stored).equals(new HashSet<>(ids))) {
            throw new IllegalStateException("Expected an empty showcase or an exact seed retry. Reconcile before proceeding");
        }
    }
}
