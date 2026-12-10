package com.estatevista.property;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.estatevista.property.entity.ListingType;
import com.estatevista.property.entity.Property;
import com.estatevista.property.entity.PropertyAmenity;
import com.estatevista.property.entity.PropertyResidentialDetails;
import com.estatevista.property.entity.PropertyStatus;

import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

/** Visibility and filtering predicates for public property queries. */
final class PropertyDiscoverySpecifications {

    private PropertyDiscoverySpecifications() {
    }

    static Specification<Property> published(
            String keyword, UUID categoryId, UUID subtypeId, ListingType listingType,
            BigDecimal minPrice, BigDecimal maxPrice, String city, String locality,
            Integer minBedrooms, Integer maxBedrooms, List<UUID> amenityIds,
            GeographicBounds bounds) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            // Visibility is the first SQL predicate, before pagination and counting.
            predicates.add(cb.equal(root.get("status"), PropertyStatus.PUBLISHED));

            if (StringUtils.hasText(keyword)) {
                String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.<String>get("title")), pattern),
                        cb.like(cb.lower(root.<String>get("description")), pattern),
                        cb.like(cb.lower(root.<String>get("city")), pattern),
                        cb.like(cb.lower(root.<String>get("locality")), pattern)));
            }
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (subtypeId != null) {
                predicates.add(cb.equal(root.get("subtype").get("id"), subtypeId));
            }
            if (listingType != null) {
                predicates.add(cb.equal(root.get("listingType"), listingType));
            }
            if (minPrice != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<BigDecimal>get("price"), minPrice));
            }
            if (maxPrice != null) {
                predicates.add(cb.lessThanOrEqualTo(root.<BigDecimal>get("price"), maxPrice));
            }
            if (StringUtils.hasText(city)) {
                predicates.add(cb.equal(cb.lower(root.<String>get("city")),
                        city.trim().toLowerCase(Locale.ROOT)));
            }
            if (StringUtils.hasText(locality)) {
                predicates.add(cb.equal(cb.lower(root.<String>get("locality")),
                        locality.trim().toLowerCase(Locale.ROOT)));
            }
            if (minBedrooms != null || maxBedrooms != null) {
                Subquery<UUID> bedroomQuery = query.subquery(UUID.class);
                Root<PropertyResidentialDetails> detail =
                        bedroomQuery.from(PropertyResidentialDetails.class);
                List<Predicate> detailPredicates = new ArrayList<>();
                detailPredicates.add(cb.equal(detail.get("propertyId"), root.get("id")));
                if (minBedrooms != null) {
                    detailPredicates.add(cb.ge(detail.<Short>get("bedrooms"),
                            minBedrooms.shortValue()));
                }
                if (maxBedrooms != null) {
                    detailPredicates.add(cb.le(detail.<Short>get("bedrooms"),
                            maxBedrooms.shortValue()));
                }
                bedroomQuery.select(detail.<UUID>get("propertyId"));
                bedroomQuery.where(detailPredicates.toArray(Predicate[]::new));
                predicates.add(cb.exists(bedroomQuery));
            }
            if (bounds != null) {
                // Paired coordinates are nullable for ordinary discovery. A
                // supplied viewport requires complete coordinates; inclusive
                // boundaries match the documented map-search contract.
                predicates.add(cb.isNotNull(root.get("latitude")));
                predicates.add(cb.isNotNull(root.get("longitude")));
                predicates.add(cb.greaterThanOrEqualTo(
                        root.<BigDecimal>get("latitude"), bounds.minLatitude()));
                predicates.add(cb.lessThanOrEqualTo(
                        root.<BigDecimal>get("latitude"), bounds.maxLatitude()));
                predicates.add(cb.greaterThanOrEqualTo(
                        root.<BigDecimal>get("longitude"), bounds.minLongitude()));
                predicates.add(cb.lessThanOrEqualTo(
                        root.<BigDecimal>get("longitude"), bounds.maxLongitude()));
            }
            for (UUID amenityId : amenityIds) {
                Subquery<Integer> amenityQuery = query.subquery(Integer.class);
                Root<PropertyAmenity> link = amenityQuery.from(PropertyAmenity.class);
                amenityQuery.select(cb.literal(1));
                amenityQuery.where(
                        cb.equal(link.get("property").get("id"), root.get("id")),
                        cb.equal(link.get("amenity").get("id"), amenityId));
                predicates.add(cb.exists(amenityQuery));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    static Specification<Property> related(Property source) {
        UUID categoryId = source.getCategory().getId();
        UUID subtypeId = source.getSubtype().getId();
        String locality = source.getLocality();
        String city = source.getCity();
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("status"), PropertyStatus.PUBLISHED));
            predicates.add(cb.notEqual(root.get("id"), source.getId()));
            List<Predicate> matches = new ArrayList<>();
            matches.add(cb.equal(root.get("category").get("id"), categoryId));
            matches.add(cb.equal(root.get("subtype").get("id"), subtypeId));
            if (StringUtils.hasText(locality)) {
                matches.add(cb.equal(cb.lower(root.<String>get("locality")),
                        locality.trim().toLowerCase(Locale.ROOT)));
            }
            if (StringUtils.hasText(city)) {
                matches.add(cb.equal(cb.lower(root.<String>get("city")),
                        city.trim().toLowerCase(Locale.ROOT)));
            }
            predicates.add(cb.or(matches.toArray(Predicate[]::new)));
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
