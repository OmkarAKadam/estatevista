package com.estatevista.property;

import java.math.BigDecimal;

/**
 * Inclusive viewport bounding box in WGS84-style latitude/longitude degrees.
 *
 * <p>All four bounds are required together. Longitude is not wrapped at the
 * antimeridian: {@code minLongitude} must be less than or equal to
 * {@code maxLongitude}; antimeridian-crossing viewports must be split into two
 * requests by the caller. No proximity or radius search is implied.</p>
 */
public record GeographicBounds(
        BigDecimal minLatitude,
        BigDecimal maxLatitude,
        BigDecimal minLongitude,
        BigDecimal maxLongitude) {
}
