package com.estatevista.seeding;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Stable identifiers for every row owned by the data seeders.
 *
 * <p>Identifiers are derived from a fixed namespace and a logical key, so the
 * same logical record always receives the same UUID. Re-running a seeder
 * therefore resolves the existing row instead of creating a duplicate. The
 * account identifiers deliberately do not include the mode: the demo and full
 * seeders share the same three accounts, which is what makes a demo-to-full
 * run an expansion rather than a second dataset.</p>
 */
public final class SeedIds {

    private static final String NAMESPACE = "estatevista-seed-v1:";

    private SeedIds() {
    }

    public static UUID account(String key) {
        return uuid("account:" + key);
    }

    public static UUID agentProfile() {
        return uuid("agent-profile:primary");
    }

    public static UUID property(int index) {
        return uuid("property:" + index);
    }

    public static UUID propertyImage(UUID propertyId, int index) {
        return uuid("property-image:" + propertyId + ":" + index);
    }

    public static UUID propertyImageRow(UUID propertyId, int index) {
        return uuid("property-image-row:" + propertyId + ":" + index);
    }

    public static UUID favorite(int index) {
        return uuid("favorite:" + index);
    }

    public static UUID inquiry(int index) {
        return uuid("inquiry:" + index);
    }

    public static UUID conversation(int index) {
        return uuid("conversation:" + index);
    }

    public static UUID message(int index) {
        return uuid("message:" + index);
    }

    public static UUID messageKey(int index) {
        return uuid("message-key:" + index);
    }

    public static UUID notification(int index) {
        return uuid("notification:" + index);
    }

    public static UUID uuid(String logicalKey) {
        return UUID.nameUUIDFromBytes(
                (NAMESPACE + logicalKey).getBytes(StandardCharsets.UTF_8));
    }
}
