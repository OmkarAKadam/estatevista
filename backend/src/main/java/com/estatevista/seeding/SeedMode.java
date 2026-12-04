package com.estatevista.seeding;

/**
 * The two independent, explicitly invoked seeders.
 *
 * <p>The mode owns the approved default volumes. The actual property plan is
 * produced by {@link SeedPlan}; these values are the documented defaults and
 * the interaction counts used when {@code --no-interactions} is not supplied.
 * The conversation count is a requested target: the database uniqueness rule
 * {@code (buyer_id, property_id)} caps the achievable value for a single
 * seeded buyer.</p>
 */
public enum SeedMode {

    DEMO("seed-demo", "estatevista_demo", 40, 35, 8, 6, 3, 25, 15),
    FULL("seed-full", "estatevista", 100, 90, 20, 15, 8, 80, 30);

    private final String command;
    private final String documentedDatabase;
    private final int defaultPropertyCount;
    private final int defaultPublishedCount;
    private final int favoriteCount;
    private final int inquiryCount;
    private final int conversationCount;
    private final int messageCount;
    private final int notificationCount;

    SeedMode(
            String command,
            String documentedDatabase,
            int defaultPropertyCount,
            int defaultPublishedCount,
            int favoriteCount,
            int inquiryCount,
            int conversationCount,
            int messageCount,
            int notificationCount) {
        this.command = command;
        this.documentedDatabase = documentedDatabase;
        this.defaultPropertyCount = defaultPropertyCount;
        this.defaultPublishedCount = defaultPublishedCount;
        this.favoriteCount = favoriteCount;
        this.inquiryCount = inquiryCount;
        this.conversationCount = conversationCount;
        this.messageCount = messageCount;
        this.notificationCount = notificationCount;
    }

    public String command() {
        return command;
    }

    /**
     * Documentation-only default database name. The seeder never assumes this
     * value; the operator must confirm the connected catalog explicitly.
     */
    public String documentedDatabase() {
        return documentedDatabase;
    }

    public int defaultPropertyCount() {
        return defaultPropertyCount;
    }

    public int defaultPublishedCount() {
        return defaultPublishedCount;
    }

    public int favoriteCount() {
        return favoriteCount;
    }

    public int inquiryCount() {
        return inquiryCount;
    }

    public int conversationCount() {
        return conversationCount;
    }

    public int messageCount() {
        return messageCount;
    }

    public int notificationCount() {
        return notificationCount;
    }

    public static SeedMode fromCommand(String value) {
        for (SeedMode mode : values()) {
            if (mode.command.equals(value)) {
                return mode;
            }
        }
        throw new IllegalArgumentException(
                "Unknown seed command: " + value + ". Use seed-demo or seed-full.");
    }
}
