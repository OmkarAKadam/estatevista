package com.estatevista.seeding;

import java.nio.file.Path;

/**
 * Parsed command-line arguments for {@code seed-demo} and {@code seed-full}.
 *
 * <p>The parser deliberately accepts only the documented flags and rejects
 * unknown input, so a typo can never silently change the seed volume. Counts
 * default to the approved mode values and may be overridden explicitly.</p>
 */
public record SeedArguments(
        SeedMode mode,
        boolean dryRun,
        boolean refresh,
        boolean images,
        boolean interactions,
        int propertyCount,
        int favoriteCount,
        int inquiryCount,
        int conversationCount,
        int messageCount,
        int notificationCount,
        String confirmDatabase,
        Path imageDirectory) {

    public static SeedArguments parse(String[] args) {
        if (args == null || args.length == 0) {
            throw new IllegalArgumentException(usage());
        }
        SeedMode mode;
        try {
            mode = SeedMode.fromCommand(args[0]);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(exception.getMessage() + System.lineSeparator() + usage());
        }

        boolean dryRun = false;
        boolean refresh = false;
        boolean images = false;
        boolean interactions = true;
        int propertyCount = mode.defaultPropertyCount();
        int favoriteCount = mode.favoriteCount();
        int inquiryCount = mode.inquiryCount();
        int conversationCount = mode.conversationCount();
        int messageCount = mode.messageCount();
        int notificationCount = mode.notificationCount();
        String confirmDatabase = null;
        Path imageDirectory = null;

        for (int i = 1; i < args.length; i++) {
            String argument = args[i];
            if (argument.equals("--dry-run")) {
                dryRun = true;
            } else if (argument.equals("--refresh")) {
                refresh = true;
            } else if (argument.equals("--images")) {
                images = true;
            } else if (argument.equals("--no-interactions")) {
                interactions = false;
            } else if (argument.startsWith("--count=")) {
                propertyCount = positiveInt(argument, 1, 1000);
            } else if (argument.startsWith("--favorites=")) {
                favoriteCount = nonNegativeInt(argument, 100_000);
            } else if (argument.startsWith("--inquiries=")) {
                inquiryCount = nonNegativeInt(argument, 100_000);
            } else if (argument.startsWith("--conversations=")) {
                conversationCount = nonNegativeInt(argument, 100_000);
            } else if (argument.startsWith("--messages=")) {
                messageCount = nonNegativeInt(argument, 1_000_000);
            } else if (argument.startsWith("--notifications=")) {
                notificationCount = nonNegativeInt(argument, 1_000_000);
            } else if (argument.startsWith("--confirm-database=")) {
                confirmDatabase = value(argument);
            } else if (argument.startsWith("--image-dir=")) {
                imageDirectory = Path.of(value(argument));
            } else {
                throw new IllegalArgumentException(
                        "Unknown seed option: " + argument + System.lineSeparator() + usage());
            }
        }

        return new SeedArguments(
                mode,
                dryRun,
                refresh,
                images,
                interactions,
                propertyCount,
                favoriteCount,
                inquiryCount,
                conversationCount,
                messageCount,
                notificationCount,
                confirmDatabase,
                imageDirectory);
    }

    private static int positiveInt(String argument, int minimum, int maximum) {
        int value = parse(argument);
        if (value < minimum || value > maximum) {
            throw new IllegalArgumentException(
                    optionName(argument) + " must be between " + minimum + " and " + maximum);
        }
        return value;
    }

    private static int nonNegativeInt(String argument, int maximum) {
        int value = parse(argument);
        if (value < 0 || value > maximum) {
            throw new IllegalArgumentException(
                    optionName(argument) + " must be between 0 and " + maximum);
        }
        return value;
    }

    private static int parse(String argument) {
        String raw = value(argument);
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    optionName(argument) + " requires an integer value, received: " + raw);
        }
    }

    private static String value(String argument) {
        int separator = argument.indexOf('=');
        String raw = separator < 0 ? "" : argument.substring(separator + 1).trim();
        if (raw.isEmpty()) {
            throw new IllegalArgumentException(optionName(argument) + " requires a value");
        }
        return raw;
    }

    private static String optionName(String argument) {
        int separator = argument.indexOf('=');
        return separator < 0 ? argument : argument.substring(0, separator);
    }

    public static String usage() {
        return """
                Usage: seed-demo|seed-full [options]

                  --dry-run                 Validate and report projected counts without writing.
                  --refresh                 Refresh existing seeded content only. Combine with --dry-run to preview.
                  --images                  Upload licensed images from --image-dir and publish.
                  --no-interactions         Skip favorites, inquiries, conversations, messages,
                                            and notifications.
                  --count=<1-1000>          Total properties (default: mode value).
                  --favorites=<n>           Favorite target (default: mode value).
                  --inquiries=<n>           Inquiry target (default: mode value).
                  --conversations=<n>       Conversation target (capped by buyer/property uniqueness).
                  --messages=<n>            Message target (default: mode value).
                  --notifications=<n>       Notification target (default: mode value).
                  --confirm-database=<name> Exact connected catalog name; required for a real run.
                  --image-dir=<path>        Licensed image root (or SEED_IMAGE_DIR).

                Account passwords are read only from SEED_ADMIN_PASSWORD,
                SEED_AGENT_PASSWORD, and SEED_BUYER_PASSWORD. They are never logged.
                """;
    }
}
