package com.estatevista.property;

import java.math.BigDecimal;

import com.estatevista.property.entity.Property;

final class PropertyRelevance {
    private static final BigDecimal PRICE_TOLERANCE = new BigDecimal("0.25");
    private static final BigDecimal AREA_TOLERANCE = new BigDecimal("0.25");

    private PropertyRelevance() {}

    static int score(Property source, Property candidate) {
        boolean sameCity = sameText(source.getCity(), candidate.getCity());
        int score = sameCity ? 30 : 0;
        if (source.getSubtype().getId().equals(candidate.getSubtype().getId())) score += 25;
        if (sameText(source.getCurrencyCode(), candidate.getCurrencyCode())
                && within(source.getPrice(), candidate.getPrice(), PRICE_TOLERANCE)) score += 25;
        if (sameCity && sameText(source.getLocality(), candidate.getLocality())) score += 15;
        if (sameText(source.getAreaUnit(), candidate.getAreaUnit())
                && within(source.getAreaValue(), candidate.getAreaValue(), AREA_TOLERANCE)) score += 5;
        return score;
    }

    private static boolean sameText(String one, String two) {
        return one != null && !one.isBlank() && two != null && one.strip().equalsIgnoreCase(two.strip());
    }

    private static boolean within(BigDecimal base, BigDecimal value, BigDecimal tolerance) {
        return base != null && value != null && base.signum() > 0 && value.signum() > 0
                && value.subtract(base).abs().compareTo(base.multiply(tolerance)) <= 0;
    }
}
