package com.estatevista.seeding;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.estatevista.EstateVistaApplication;

import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Explicit, non-web command entry point for the data seeders.
 *
 * <p>The command validates the existing schema and Flyway history without migrating it.</p>
 */
public final class SeedCommand {

    private SeedCommand() {
    }

    public static void run(String[] args) {
        if (args.length >= 2 && (args[1].equals("--help") || args[1].equals("-h"))) {
            System.out.print(SeedArguments.usage());
            return;
        }

        SeedArguments arguments;
        try {
            arguments = SeedArguments.parse(args);
        } catch (IllegalArgumentException exception) {
            System.err.println(exception.getMessage());
            System.exit(2);
            return;
        }

        String imageDirectory = environment("SEED_IMAGE_DIR");
        Path imagePath = arguments.imageDirectory() != null
                ? arguments.imageDirectory()
                : (imageDirectory == null || imageDirectory.isBlank()
                        ? null
                        : Path.of(imageDirectory));

        SeedOptions options = new SeedOptions(
                arguments.mode(),
                arguments.dryRun(),
                arguments.propertyCount(),
                arguments.favoriteCount(),
                arguments.inquiryCount(),
                arguments.conversationCount(),
                arguments.messageCount(),
                arguments.notificationCount(),
                arguments.images(),
                arguments.interactions(),
                arguments.confirmDatabase(),
                environment("SEED_ADMIN_PASSWORD"),
                environment("SEED_AGENT_PASSWORD"),
                environment("SEED_BUYER_PASSWORD"),
                imagePath);

        SpringApplication application = new SpringApplication(EstateVistaApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.setBannerMode(Banner.Mode.OFF);

        List<String> startup = new ArrayList<>(List.of(
                "--spring.main.web-application-type=none",
                "--spring.flyway.enabled=false",
                "--spring.jpa.hibernate.ddl-auto=none",
                "--app.email.enabled=false",
                "--app.rate-limit.retention.enabled=false",
                "--app.notification-retention.enabled=false",
                "--app.image-cleanup.enabled=false"));
        boolean showcase = environment("SHOWCASE_HOST") != null;
        if (showcase) {
            startup.add("--logging.level.org.hibernate.orm.connections.pooling=WARN");
            startup.add("--logging.level.org.flywaydb=WARN");
        }
        if (arguments.dryRun()) {
            startup.add("--spring.datasource.hikari.read-only=true");
        }

        int exitCode = 0;
        try (ConfigurableApplicationContext context = application.run(startup.toArray(String[]::new))) {
            DataSeedService service = context.getBean(DataSeedService.class);
            SeedSummary summary = service.run(options, arguments.refresh());
            System.out.print(summary.toConsole());
            if (summary.hasBlockers()) {
                exitCode = 3;
            }
        } catch (RuntimeException exception) {
            // Never print the options object or a stack trace that could carry
            // credentials. The message is sufficient for operator diagnosis.
            System.err.println("Seeding failed: " + (showcase
                    ? "check target, migrations, credentials, media inventory and database state"
                    : rootMessage(exception)));
            exitCode = 1;
        }
        if (exitCode != 0) {
            System.exit(exitCode);
        }
    }

    private static String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        String message = current.getMessage();
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
            if (current.getMessage() != null && !current.getMessage().isBlank()) {
                message = current.getMessage();
            }
        }
        return message == null || message.isBlank()
                ? throwable.getClass().getSimpleName()
                : message;
    }

    private static String environment(String name) {
        return System.getenv(name);
    }
}
