package com.estatevista.seeding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class SeedPlanTest {

    @Test
    void demoPlanMatchesTheApprovedDistribution() {
        SeedPlan plan = SeedPlan.of(SeedMode.DEMO, 40);

        assertThat(plan.properties()).hasSize(40);
        assertThat(plan.residentialCount()).isEqualTo(25);
        assertThat(plan.commercialCount()).isEqualTo(15);
        assertThat(plan.publishedTarget()).isEqualTo(35);
        assertThat(plan.draftTarget()).isEqualTo(5);
        assertThat(plan.properties().stream()
                .filter(PropertySpec::publishTarget)
                .count()).isEqualTo(35);

        assertThat(plan.subtypeCounts())
                .containsEntry("RESIDENTIAL / Apartment", 10L)
                .containsEntry("RESIDENTIAL / Villa", 6L)
                .containsEntry("RESIDENTIAL / Independent House", 5L)
                .containsEntry("RESIDENTIAL / Penthouse", 4L)
                .containsEntry("COMMERCIAL / Office Space", 6L)
                .containsEntry("COMMERCIAL / Retail Shop", 5L)
                .containsEntry("COMMERCIAL / Showroom", 2L)
                .containsEntry("COMMERCIAL / Warehouse", 1L)
                .containsEntry("COMMERCIAL / Commercial Plot", 1L);
    }

    @Test
    void fullPlanMatchesTheApprovedDistribution() {
        SeedPlan plan = SeedPlan.of(SeedMode.FULL, 100);

        assertThat(plan.properties()).hasSize(100);
        assertThat(plan.residentialCount()).isEqualTo(65);
        assertThat(plan.commercialCount()).isEqualTo(35);
        assertThat(plan.publishedTarget()).isEqualTo(90);
        assertThat(plan.draftTarget()).isEqualTo(10);

        assertThat(plan.subtypeCounts())
                .containsEntry("RESIDENTIAL / Apartment", 25L)
                .containsEntry("RESIDENTIAL / Villa", 15L)
                .containsEntry("RESIDENTIAL / Independent House", 15L)
                .containsEntry("RESIDENTIAL / Penthouse", 10L)
                .containsEntry("COMMERCIAL / Office Space", 15L)
                .containsEntry("COMMERCIAL / Retail Shop", 10L)
                .containsEntry("COMMERCIAL / Showroom", 5L)
                .containsEntry("COMMERCIAL / Warehouse", 3L)
                .containsEntry("COMMERCIAL / Commercial Plot", 2L);
    }

    @Test
    void fullPlanReusesTheDemoPrefixSoDemoToFullIsAnExpansion() {
        List<PropertySpec> demo = SeedPlan.of(SeedMode.DEMO, 40).properties();
        List<PropertySpec> full = SeedPlan.of(SeedMode.FULL, 100).properties();

        for (int index = 0; index < demo.size(); index++) {
            PropertySpec demoSpec = demo.get(index);
            PropertySpec fullSpec = full.get(index);
            assertThat(fullSpec.index()).isEqualTo(demoSpec.index());
            assertThat(fullSpec.title()).isEqualTo(demoSpec.title());
            assertThat(fullSpec.slug()).isEqualTo(demoSpec.slug());
            assertThat(fullSpec.category()).isEqualTo(demoSpec.category());
            assertThat(fullSpec.subtype()).isEqualTo(demoSpec.subtype());
            assertThat(fullSpec.price()).isEqualByComparingTo(demoSpec.price());
        }
    }

    @Test
    void everyPlanPropertyHasUniqueDeterministicIdentity() {
        SeedPlan plan = SeedPlan.of(SeedMode.DEMO, 40);

        assertThat(plan.properties())
                .extracting(PropertySpec::slug)
                .doesNotHaveDuplicates();
        assertThat(plan.properties())
                .extracting(spec -> SeedIds.property(spec.index()))
                .doesNotHaveDuplicates();
        assertThat(SeedIds.property(7)).isEqualTo(SeedIds.property(7));
        assertThat(SeedIds.property(7)).isNotEqualTo(SeedIds.property(8));
    }

    @Test
    void defaultCatalogueHasUniquePlausibleCopyAndValidSpecifications() {
        List<PropertySpec> properties = SeedPlan.of(SeedMode.FULL, 100).properties();
        assertThat(properties).extracting(PropertySpec::title).doesNotHaveDuplicates();
        assertThat(properties).extracting(PropertySpec::description).doesNotHaveDuplicates();
        assertThat(properties).allSatisfy(spec -> {
            assertThat(spec.title()).hasSizeBetween(1, 200).doesNotMatch("(?i)^seed.*|.*#\\d+$");
            assertThat(spec.slug()).doesNotStartWith("seed-");
            assertThat(spec.description().split("\\s+")).hasSizeBetween(53, 120);
            assertThat(spec.description()).contains("Fictional demonstration listing.");
            assertThat(spec.locality()).doesNotMatch(".*Locality \\d+$");
            assertThat(spec.postalCode()).matches("[1-9][0-9]{5}");
            assertThat(spec.details().floor()).isBetween(0, spec.details().totalFloors());
            assertThat(spec.price().intValueExact()).isBetween(
                    spec.listingType().equals("RENT") ? 10_000 : 1_000_000,
                    spec.listingType().equals("RENT") ? 900_000 : 250_000_000);
        });
    }

    @Test
    void demoAndFullSeedersHaveDeterministicLocalityAppropriatePairedCoordinates() {
        for (SeedMode mode : SeedMode.values()) {
            int count = mode.defaultPropertyCount();
            List<PropertySpec> first = SeedPlan.of(mode, count).properties();
            List<PropertySpec> second = SeedPlan.of(mode, count).properties();

            assertThat(first).allSatisfy(spec -> {
                assertThat(spec.latitude()).isNotNull();
                assertThat(spec.longitude()).isNotNull();
                assertThat(spec.latitude()).isBetween(
                        java.math.BigDecimal.valueOf(-90), java.math.BigDecimal.valueOf(90));
                assertThat(spec.longitude()).isBetween(
                        java.math.BigDecimal.valueOf(-180), java.math.BigDecimal.valueOf(180));
                assertThat(spec.latitude().scale()).isLessThanOrEqualTo(7);
                assertThat(spec.longitude().scale()).isLessThanOrEqualTo(7);
                assertThat(spec.city()).isNotBlank();
                assertThat(spec.locality()).isNotBlank();
                assertThat(spec.state()).isNotBlank();
                // Fictional listings sit near, not at, verified real addresses;
                // anchors are deterministic locality-appropriate approximations.
                assertThat(spec.description()).contains("Fictional demonstration listing.");
            });
            assertThat(first.stream().map(spec -> new Coordinates(spec.latitude(), spec.longitude())).distinct().count())
                    .isGreaterThan(15);
            assertThat(first.stream().map(spec -> new Coordinates(spec.latitude(), spec.longitude())).toList())
                    .isEqualTo(second.stream().map(spec -> new Coordinates(spec.latitude(), spec.longitude())).toList());
            assertThat(first.stream().map(PropertySpec::title).toList())
                    .isEqualTo(second.stream().map(PropertySpec::title).toList());
        }

        List<PropertySpec> full = SeedPlan.of(SeedMode.FULL, 100).properties();
        assertThat(full.stream().filter(spec -> "Powai".equals(spec.locality())))
                .allSatisfy(spec -> {
                    assertThat(spec.city()).isEqualTo("Mumbai");
                    assertThat(spec.latitude()).isEqualByComparingTo("19.1176");
                    assertThat(spec.longitude()).isEqualByComparingTo("72.9060");
                });
        assertThat(full.stream().filter(spec -> "Satellite".equals(spec.locality())))
                .allSatisfy(spec -> {
                    assertThat(spec.city()).isEqualTo("Ahmedabad");
                    assertThat(spec.latitude()).isEqualByComparingTo("23.0275");
                    assertThat(spec.longitude()).isEqualByComparingTo("72.5100");
                });
    }

    private record Coordinates(java.math.BigDecimal latitude, java.math.BigDecimal longitude) {
    }

    @Test
    void customCountKeepsTheModePublicationRatio() {
        SeedPlan plan = SeedPlan.of(SeedMode.DEMO, 8);

        assertThat(plan.properties()).hasSize(8);
        assertThat(plan.publishedTarget()).isEqualTo(7);
        assertThat(plan.draftTarget()).isEqualTo(1);
    }

    @Test
    void conversationTargetIsCappedByTheBuyerPropertyUniquenessRule() {
        assertThat(SeedPlan.maxConversations(8, 35)).isEqualTo(8);
        assertThat(SeedPlan.maxConversations(3, 35)).isEqualTo(3);
        assertThat(SeedPlan.maxConversations(2, 35)).isEqualTo(2);
        assertThat(SeedPlan.maxConversations(8, 2)).isEqualTo(2);
        assertThat(SeedPlan.maxConversations(8, 0)).isZero();
    }

    @Test
    void invalidPropertyCountsAreRejected() {
        assertThatThrownBy(() -> SeedPlan.of(SeedMode.DEMO, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SeedPlan.of(SeedMode.DEMO, 1001))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void allSeedIdentifiersAreStableAndNamespaceSeparated() {
        List<UUID> identifiers = List.of(
                SeedIds.account("admin"),
                SeedIds.agentProfile(),
                SeedIds.property(1),
                SeedIds.propertyImage(UUID.fromString(
                        "00000000-0000-0000-0000-000000000001"), 1),
                SeedIds.propertyImageRow(UUID.fromString(
                        "00000000-0000-0000-0000-000000000001"), 1),
                SeedIds.favorite(1),
                SeedIds.inquiry(1),
                SeedIds.conversation(1),
                SeedIds.message(1),
                SeedIds.messageKey(1),
                SeedIds.notification(1));

        assertThat(identifiers).doesNotHaveDuplicates();
        assertThat(SeedIds.account("admin")).isEqualTo(SeedIds.account("admin"));
        assertThat(SeedIds.account("admin")).isNotEqualTo(SeedIds.account("agent"));
    }
}
