package com.estatevista.seeding;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Deterministic property plan shared by the demo and full seeders.
 *
 * <p>The full plan begins with the exact demo plan. A demo run therefore owns
 * property indexes {@code 0..39}; a later full run reuses those rows and adds
 * {@code 40..99}. The full subtype totals are satisfied by the demo prefix plus
 * an additional distribution, so the full plan still matches its documented
 * 65 residential / 35 commercial split.</p>
 *
 * <p>The approved catalogue has no "Row house" subtype. The requested row-house
 * volume is therefore mapped to {@code Independent House} and reported as an
 * explicit adjustment.</p>
 */
public final class SeedPlan {

    public static final String CATEGORY_RESIDENTIAL = "RESIDENTIAL";
    public static final String CATEGORY_COMMERCIAL = "COMMERCIAL";

    private static final List<UUID> AMENITIES = List.of(
            UUID.fromString("00000000-0000-0000-0000-000000003001"),
            UUID.fromString("00000000-0000-0000-0000-000000003002"),
            UUID.fromString("00000000-0000-0000-0000-000000003003"),
            UUID.fromString("00000000-0000-0000-0000-000000003004"),
            UUID.fromString("00000000-0000-0000-0000-000000003005"),
            UUID.fromString("00000000-0000-0000-0000-000000003006"),
            UUID.fromString("00000000-0000-0000-0000-000000003007"),
            UUID.fromString("00000000-0000-0000-0000-000000003008"));

    private static final List<Slot> DEMO_SLOTS = List.of(
            new Slot(CATEGORY_RESIDENTIAL, "Apartment", 10),
            new Slot(CATEGORY_RESIDENTIAL, "Villa", 6),
            new Slot(CATEGORY_RESIDENTIAL, "Independent House", 5),
            new Slot(CATEGORY_RESIDENTIAL, "Penthouse", 4),
            new Slot(CATEGORY_COMMERCIAL, "Office Space", 6),
            new Slot(CATEGORY_COMMERCIAL, "Retail Shop", 5),
            new Slot(CATEGORY_COMMERCIAL, "Showroom", 2),
            new Slot(CATEGORY_COMMERCIAL, "Warehouse", 1),
            new Slot(CATEGORY_COMMERCIAL, "Commercial Plot", 1));

    /**
     * Additional rows needed to reach the full 65 residential / 35 commercial
     * totals after the demo prefix is reused.
     */
    private static final List<Slot> FULL_EXTRA_SLOTS = List.of(
            new Slot(CATEGORY_RESIDENTIAL, "Apartment", 15),
            new Slot(CATEGORY_RESIDENTIAL, "Villa", 9),
            new Slot(CATEGORY_RESIDENTIAL, "Independent House", 10),
            new Slot(CATEGORY_RESIDENTIAL, "Penthouse", 6),
            new Slot(CATEGORY_COMMERCIAL, "Office Space", 9),
            new Slot(CATEGORY_COMMERCIAL, "Retail Shop", 5),
            new Slot(CATEGORY_COMMERCIAL, "Showroom", 3),
            new Slot(CATEGORY_COMMERCIAL, "Warehouse", 2),
            new Slot(CATEGORY_COMMERCIAL, "Commercial Plot", 1));

    private static final List<City> CITIES = List.of(
            new City("Mumbai", "Maharashtra", 19.0760, 72.8777),
            new City("Pune", "Maharashtra", 18.5204, 73.8567),
            new City("Bengaluru", "Karnataka", 12.9716, 77.5946),
            new City("Hyderabad", "Telangana", 17.3850, 78.4867),
            new City("Chennai", "Tamil Nadu", 13.0827, 80.2707),
            new City("New Delhi", "Delhi", 28.6139, 77.2090),
            new City("Gurugram", "Haryana", 28.4595, 77.0266),
            new City("Noida", "Uttar Pradesh", 28.5355, 77.3910),
            new City("Ahmedabad", "Gujarat", 23.0225, 72.5714),
            new City("Jaipur", "Rajasthan", 26.9124, 75.7873));

    private final SeedMode mode;
    private final int requestedCount;
    private final int publishedTarget;
    private final List<PropertySpec> properties;

    private SeedPlan(
            SeedMode mode,
            int requestedCount,
            int publishedTarget,
            List<PropertySpec> properties) {
        this.mode = mode;
        this.requestedCount = requestedCount;
        this.publishedTarget = publishedTarget;
        this.properties = List.copyOf(properties);
    }

    public static SeedPlan of(SeedMode mode, int requestedCount) {
        if (requestedCount < 1) {
            throw new IllegalArgumentException("Property count must be at least 1");
        }
        if (requestedCount > 1000) {
            throw new IllegalArgumentException("Property count must be at most 1000");
        }
        List<Slot> base = mode == SeedMode.DEMO ? expand(DEMO_SLOTS) : fullSlots();
        List<Slot> slots = new ArrayList<>(requestedCount);
        for (int index = 0; index < requestedCount; index++) {
            slots.add(index < base.size()
                    ? base.get(index)
                    : base.get((index - base.size()) % base.size()));
        }

        double ratio = (double) mode.defaultPublishedCount() / mode.defaultPropertyCount();
        int publishedTarget = (int) Math.round(requestedCount * ratio);
        publishedTarget = Math.max(0, Math.min(requestedCount, publishedTarget));

        List<PropertySpec> properties = new ArrayList<>(requestedCount);
        for (int index = 0; index < slots.size(); index++) {
            properties.add(toSpec(index, slots.get(index), index < publishedTarget));
        }
        return new SeedPlan(mode, requestedCount, publishedTarget, properties);
    }

    public SeedMode mode() {
        return mode;
    }

    public int requestedCount() {
        return requestedCount;
    }

    public int publishedTarget() {
        return publishedTarget;
    }

    public int draftTarget() {
        return requestedCount - publishedTarget;
    }

    public List<PropertySpec> properties() {
        return properties;
    }

    public long residentialCount() {
        return properties.stream()
                .filter(spec -> CATEGORY_RESIDENTIAL.equals(spec.category()))
                .count();
    }

    public long commercialCount() {
        return properties.stream()
                .filter(spec -> CATEGORY_COMMERCIAL.equals(spec.category()))
                .count();
    }

    public Map<String, Long> subtypeCounts() {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (PropertySpec spec : properties) {
            counts.merge(spec.category() + " / " + spec.subtype(), 1L, Long::sum);
        }
        return counts;
    }

    /**
     * The maximum achievable conversation count for one buyer. The database
     * enforces uniqueness on {@code (buyer_id, property_id)}, so the seeder
     * never invents extra buyer accounts to reach a higher target.
     */
    public static int maxConversations(int requested, int publishedPropertyCount) {
        return Math.max(0, Math.min(requested, Math.min(3, publishedPropertyCount)));
    }

    private static List<Slot> fullSlots() {
        List<Slot> slots = new ArrayList<>(expand(DEMO_SLOTS));
        slots.addAll(expand(FULL_EXTRA_SLOTS));
        return List.copyOf(slots);
    }

    private static List<Slot> expand(List<Slot> definitions) {
        List<Slot> slots = new ArrayList<>();
        for (Slot definition : definitions) {
            for (int i = 0; i < definition.count(); i++) {
                slots.add(definition);
            }
        }
        return slots;
    }

    private static PropertySpec toSpec(int index, Slot slot, boolean publishTarget) {
        City city = CITIES.get(index % CITIES.size());
        boolean rent = index % 4 == 0;
        boolean residential = CATEGORY_RESIDENTIAL.equals(slot.category());
        BigDecimal price = residential
                ? (rent
                        ? BigDecimal.valueOf(25_000L + index * 500L)
                        : BigDecimal.valueOf(5_000_000L + index * 250_000L))
                : (rent
                        ? BigDecimal.valueOf(75_000L + index * 1_000L)
                        : BigDecimal.valueOf(12_000_000L + index * 500_000L));
        BigDecimal area = BigDecimal.valueOf(
                residential ? 700L + (index % 30) * 50L : 1_000L + (index % 30) * 100L);
        BigDecimal latitude = BigDecimal.valueOf(
                city.latitude() + (index % 100) * 0.0001).setScale(7, RoundingMode.HALF_UP);
        BigDecimal longitude = BigDecimal.valueOf(
                city.longitude() + (index % 100) * 0.0001).setScale(7, RoundingMode.HALF_UP);
        String locality = city.name() + " Locality " + (index % 12 + 1);
        String title = "Seed " + slot.subtype() + " in " + city.name() + " #" + (index + 1);
        String slug = "seed-" + (index + 1) + "-" + slugify(slot.subtype())
                + "-" + slugify(city.name());
        String description = "Seeded " + slot.category().toLowerCase(Locale.ROOT) + " "
                + slot.subtype() + " listing in " + city.name() + ", " + city.state()
                + ". Generated by the EstateVista " + (residential ? "residential" : "commercial")
                + " seed plan; safe to rerun.";
        List<UUID> amenityIds = List.of(
                AMENITIES.get(index % AMENITIES.size()),
                AMENITIES.get((index + 2) % AMENITIES.size()),
                AMENITIES.get((index + 5) % AMENITIES.size()));

        return new PropertySpec(
                index,
                slot.category(),
                slot.subtype(),
                rent ? "RENT" : "SALE",
                title,
                slug,
                description,
                city.name(),
                city.state(),
                "India",
                locality,
                (index + 1) + " Seed Avenue, " + locality,
                String.format(Locale.ROOT, "%06d", 400_001 + index),
                latitude,
                longitude,
                price,
                "INR",
                area,
                "sqft",
                publishTarget,
                amenityIds);
    }

    private static String slugify(String value) {
        return value.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
    }

    private record Slot(String category, String subtype, int count) {
    }

    private record City(String name, String state, double latitude, double longitude) {
    }
}
