package com.estatevista.seeding;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Fictional listings situated in real neighborhoods. Coordinates are locality anchors. */
final class SeedCatalogue {

    private static final Map<String, Location> LOCATIONS = Map.ofEntries(
            location("Powai", "Mumbai", "Maharashtra", "400076", 19.1176, 72.9060, 24500, 78),
            location("Andheri East", "Mumbai", "Maharashtra", "400069", 19.1155, 72.8659, 21900, 74),
            location("Chembur", "Mumbai", "Maharashtra", "400071", 19.0522, 72.9005, 20300, 64),
            location("Baner", "Pune", "Maharashtra", "411045", 18.5590, 73.7868, 11800, 34),
            location("Wakad", "Pune", "Maharashtra", "411057", 18.5988, 73.7626, 9600, 29),
            location("Koregaon Park", "Pune", "Maharashtra", "411001", 18.5362, 73.8940, 16400, 49),
            location("Whitefield", "Bengaluru", "Karnataka", "560066", 12.9698, 77.7499, 12400, 39),
            location("Indiranagar", "Bengaluru", "Karnataka", "560038", 12.9784, 77.6408, 20600, 62),
            location("Electronic City", "Bengaluru", "Karnataka", "560100", 12.8399, 77.6770, 8300, 27),
            location("Gachibowli", "Hyderabad", "Telangana", "500032", 17.4401, 78.3489, 11700, 36),
            location("Kondapur", "Hyderabad", "Telangana", "500084", 17.4654, 78.3579, 10600, 32),
            location("Jubilee Hills", "Hyderabad", "Telangana", "500033", 17.4312, 78.4070, 17800, 54),
            location("Adyar", "Chennai", "Tamil Nadu", "600020", 13.0063, 80.2574, 15500, 44),
            location("Velachery", "Chennai", "Tamil Nadu", "600042", 12.9786, 80.2186, 9700, 28),
            location("Anna Nagar", "Chennai", "Tamil Nadu", "600040", 13.0884, 80.2101, 13900, 40),
            location("Cyber City", "Gurugram", "Haryana", "122002", 28.4949, 77.0887, 20000, 90),
            location("Bodakdev", "Ahmedabad", "Gujarat", "380054", 23.0400, 72.5118, 10100, 31),
            location("Satellite", "Ahmedabad", "Gujarat", "380015", 23.0275, 72.5100, 9300, 29),
            location("South Bopal", "Ahmedabad", "Gujarat", "380057", 23.0209, 72.4609, 7100, 23),
            location("Prahlad Nagar", "Ahmedabad", "Gujarat", "380015", 23.0125, 72.5115, 9900, 33),
            location("Changodar", "Ahmedabad", "Gujarat", "382213", 22.9235, 72.4457, 3400, 18),
            location("Sargasan", "Gandhinagar", "Gujarat", "382421", 23.1925, 72.6158, 8200, 25),
            location("Malviya Nagar", "Jaipur", "Rajasthan", "302017", 26.8549, 75.8147, 7900, 24),
            location("Vaishali Nagar", "Jaipur", "Rajasthan", "302021", 26.9125, 75.7395, 7200, 22));

    private static final List<String> BUILDINGS = List.of(
            "Copperleaf", "Rainwood", "Amber Finch", "West Acacia", "Blue Courtyard",
            "Sandal Court", "River Fig", "Silver Loom", "Palm Lantern", "Cedar Verandah",
            "Fern Crossing", "Opal Grove", "Terra Finch", "Jasmine Court", "East Banyan",
            "Ochre Gate", "Garden Loom", "White Cassia", "Cobalt Square", "Moonstone Court",
            "Olive Walk", "Aster Yard", "Sienna Park", "Rosewood Quay", "Willow Lantern");

    private static final List<Listing> LISTINGS = loadListings();

    private SeedCatalogue() {
    }

    static PropertySpec property(int index, int catalogueIndex, String category, String subtype, boolean publishTarget) {
        // Custom counts continue the same catalogue using distinct fictional developments.
        boolean curated = index == catalogueIndex;
        Listing listing = LISTINGS.get(catalogueIndex);
        Location location = Objects.requireNonNull(LOCATIONS.get(listing.locality()));
        String building = BUILDINGS.get((index * 7 + index / 25) % BUILDINGS.size());
        boolean rent = !subtype.equals("Commercial Plot") && index % 4 == 0;
        int variation = Math.floorMod(index * 37 + 11, 13);
        Features features = features(subtype, variation, rent);
        if (!curated) {
            int count = BUILDINGS.size();
            building = BUILDINGS.get(index % count) + " " + BUILDINGS.get(index / count % count)
                    + " " + BUILDINGS.get(index / (count * count));
        }
        String title = curated ? listing.title() : subtype + " at " + building + " in " + listing.locality();
        String description = description(listing, features, curated);
        double rate = (rent ? location.rentRate() : location.saleRate()) * features.rateFactor()
                * (0.88 + variation * 0.02);
        int priceStep = rent ? 500 : 50_000;
        long price = Math.round(features.area() * rate / priceStep) * (long) priceStep;
        return new PropertySpec(index, category, subtype, rent ? "RENT" : "SALE", title,
                SeedPlan.slugify(title),
                description, location.city(), location.state(), "India", listing.locality(),
                building + " " + features.addressSuffix() + ", " + listing.locality(), location.postalCode(),
                BigDecimal.valueOf(location.latitude()), BigDecimal.valueOf(location.longitude()),
                BigDecimal.valueOf(price), "INR", BigDecimal.valueOf(features.area()), "sqft", publishTarget,
                features.amenities().stream().map(SeedCatalogue::amenity).toList(), features.details());
    }

    private static String description(Listing listing, Features features, boolean curated) {
        PropertySpec.Details details = features.details();
        String layout;
        if (details.bedrooms() != null) {
            String furnishing = switch (details.furnishing()) {
                case "FURNISHED" -> "Furniture is included in the main living spaces and bedrooms.";
                case "SEMI_FURNISHED" -> "Built-in wardrobes and kitchen cabinetry are included.";
                default -> "The rooms are offered unfurnished, with space to plan your own storage.";
            };
            layout = "The " + features.area() + " sq ft layout has " + details.bedrooms()
                    + " bedrooms and " + details.bathrooms() + " bathrooms. " + furnishing
                    + " " + details.parking() + (details.parking() == 1
                            ? " parking space is part of the layout." : " parking spaces are part of the layout.");
        } else if (details.suitableFor().equals("Commercial development")) {
            layout = "The " + features.area() + " sq ft site is offered as vacant land. A buyer would need to review "
                    + "the survey, permitted use, utility access and local development requirements before planning a build.";
        } else {
            layout = "The " + features.area() + " sq ft premises suit " + details.suitableFor()
                    + ". The plan includes " + details.washrooms() + (details.washrooms() == 1 ? " washroom" : " washrooms")
                    + (details.backup() ? " and backup power." : ".")
                    + " Review visitor and service access for your intended use when comparing floor plans.";
        }
        return (curated ? listing.highlight() : "The premises are in " + listing.locality()
                + ", with access from the surrounding neighborhood roads.") + " " + features.context()
                + " " + layout + " The map pin indicates the surrounding locality. Fictional demonstration listing.";
    }

    private static Features features(String subtype, int variation, boolean rent) {
        return switch (subtype) {
            case "Apartment" -> residential(980 + 65 * variation, 2 + variation % 2, 2, 1,
                    2 + variation, 16, 1, rent, 1.0, "Residences", List.of(3, 4, 6),
                    "The shared lift connects the entrance lobby and the residential floors.");
            case "Villa" -> residential(2400 + 155 * variation, 3 + variation % 2, 3, 1,
                    0, 2, 2, rent, 1.13, "Villas", List.of(3, 5),
                    "Indoor living spaces connect directly to the property's private outdoor area.");
            case "Independent House" -> residential(1850 + 120 * variation, 3 + variation % 2, 3, 1,
                    0, 2, 2, rent, 1.03, "House", List.of(3),
                    "Private access from the street leads to the main entrance and the household utility space.");
            case "Penthouse" -> residential(2200 + 135 * variation, 3 + variation % 2, 3, 2,
                    12 + variation, 12 + variation, 2, rent, 1.27, "Residences", List.of(3, 4, 6),
                    "Lift access leads to the top floor, where the outdoor space extends the main living area.");
            case "Office Space" -> commercial(1500 + 215 * variation, 2, 1 + variation % 5, 8, 2,
                    true, "professional offices", 1.05, "Business Centre", List.of(3, 4, 6, 7),
                    "The common lift lobby provides a clear arrival point for clients and staff.");
            case "Retail Shop" -> commercial(420 + 55 * variation, 0, 0, 3, 1,
                    false, "boutique or neighborhood retail", 1.30, "Shopping Court", List.of(),
                    "The ground-floor entrance gives customers direct access from the shopping frontage.");
            case "Showroom" -> commercial(2000 + 270 * variation, 3, 0, 2, 2,
                    true, "showroom and product displays", 1.15, "Trade Centre", List.of(3, 7),
                    "Display and consultation areas can be laid out separately from the customer entrance.");
            case "Warehouse" -> commercial(6200 + 850 * variation, 4, 0, 1, 2,
                    false, "storage and distribution", 0.55, "Industrial Court", List.of(3),
                    "The ground-level loading layout suits stock movement between the yard and the storage bay.");
            case "Commercial Plot" -> commercial(4400 + 420 * variation, 0, 0, 0, 0,
                    false, "Commercial development", 0.75, "Land Parcel", List.of(),
                    "Access is shown at the roadside edge, with usable frontage subject to the final survey.");
            default -> throw new IllegalArgumentException("Missing catalogue specifications for " + subtype);
        };
    }

    private static Features residential(int area, int beds, int baths, int balconies, int floor, int floors,
            int parking, boolean rent, double rate, String suffix, List<Integer> amenities, String context) {
        String furnishing = rent ? (area % 3 == 0 ? "FURNISHED" : "SEMI_FURNISHED")
                : (area % 3 == 0 ? "UNFURNISHED" : "SEMI_FURNISHED");
        return new Features(area, rate, suffix, amenities, context, new PropertySpec.Details(
                beds, baths, balconies, furnishing, floor, floors, parking, null, false, null));
    }

    private static Features commercial(int area, int parking, int floor, int floors, int washrooms,
            boolean backup, String use, double rate, String suffix, List<Integer> amenities, String context) {
        return new Features(area, rate, suffix, amenities, context, new PropertySpec.Details(
                null, null, null, null, floor, floors, parking, washrooms, backup, use));
    }

    static UUID amenity(int index) {
        return UUID.fromString("00000000-0000-0000-0000-00000000300" + index);
    }

    private static Map.Entry<String, Location> location(String locality, String city, String state, String postal,
            double latitude, double longitude, int saleRate, int rentRate) {
        return Map.entry(locality, new Location(city, state, postal, latitude, longitude, saleRate, rentRate));
    }

    private static List<Listing> loadListings() {
        try (var input = Objects.requireNonNull(SeedCatalogue.class.getResourceAsStream("/seeding/catalogue.txt"));
             var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            return reader.lines().map(line -> line.split("\\|", 3))
                    .map(fields -> new Listing(fields[0], fields[1], fields[2])).toList();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read the fictional property catalogue", exception);
        }
    }

    private record Listing(String locality, String title, String highlight) {
    }

    private record Location(String city, String state, String postalCode, double latitude, double longitude,
            int saleRate, int rentRate) {
    }

    private record Features(int area, double rateFactor, String addressSuffix, List<Integer> amenities,
            String context, PropertySpec.Details details) {
    }
}
