package com.estatevista.seeding;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * One deterministic property row in a seed plan.
 *
 * <p>The plan contains only values that can be derived from the property
 * index, the approved subtype catalogue, and a fixed city list. Nothing in the
 * plan is random, so a dry run and a real run describe exactly the same rows.</p>
 */
public record PropertySpec(
        int index,
        String category,
        String subtype,
        String listingType,
        String title,
        String slug,
        String description,
        String city,
        String state,
        String country,
        String locality,
        String addressLine,
        String postalCode,
        BigDecimal latitude,
        BigDecimal longitude,
        BigDecimal price,
        String currencyCode,
        BigDecimal areaValue,
        String areaUnit,
        boolean publishTarget,
        List<UUID> amenityIds,
        Details details) {

    public record Details(Integer bedrooms, Integer bathrooms, Integer balconies, String furnishing,
            int floor, int totalFloors, int parking, Integer washrooms, boolean backup, String suitableFor) {
    }
}
