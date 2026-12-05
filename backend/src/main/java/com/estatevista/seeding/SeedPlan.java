package com.estatevista.seeding;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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

    private static final List<String> LEGACY_CITIES = List.of(
            "Mumbai", "Pune", "Bengaluru", "Hyderabad", "Chennai",
            "New Delhi", "Gurugram", "Noida", "Ahmedabad", "Jaipur");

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
            Slot slot = slots.get(index);
            int catalogueIndex = index % base.size();
            properties.add(SeedCatalogue.property(
                    index, catalogueIndex, slot.category(), slot.subtype(), index < publishedTarget));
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
        return Math.max(0, Math.min(requested, publishedPropertyCount));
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

    static String legacySlug(PropertySpec spec) {
        return "seed-" + (spec.index() + 1) + "-" + slugify(spec.subtype())
                + "-" + slugify(LEGACY_CITIES.get(spec.index() % LEGACY_CITIES.size()));
    }

    static String slugify(String value) {
        return value.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
    }

    private record Slot(String category, String subtype, int count) {
    }

}
