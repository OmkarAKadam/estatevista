package com.estatevista.seeding;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/** Uses the same predicates to count preview changes and execute the refresh. */
final class SeedRefreshChanges {

    private final NamedParameterJdbcTemplate jdbc;
    private final boolean preview;
    private final Map<String, Integer> counts = new LinkedHashMap<>();

    SeedRefreshChanges(NamedParameterJdbcTemplate jdbc, boolean preview) {
        this.jdbc = jdbc;
        this.preview = preview;
    }

    boolean set(String table, String condition, Map<String, ?> keys, Map<String, ?> values) {
        Map<String, Object> parameters = new LinkedHashMap<>(keys);
        values.forEach((column, value) -> parameters.put("new_" + column, value));
        String assignments = values.keySet().stream()
                .map(column -> column + " = :new_" + column).collect(Collectors.joining(", "));
        String differences = values.keySet().stream()
                .map(column -> column + " is distinct from :new_" + column).collect(Collectors.joining(" or "));
        String where = " where " + condition + " and (" + differences + ")";
        return count(table, " from " + table + where,
                "update " + table + " set " + assignments + where, parameters);
    }

    void removeAmenity(Map<String, ?> parameters) {
        String selection = " from property_amenities where property_id = :property and amenity_id = :amenity";
        count("property_amenities removed", selection, "delete" + selection, parameters);
    }

    void addAmenity(Map<String, ?> parameters) {
        String selection = " where not exists (select 1 from property_amenities"
                + " where property_id = :property and amenity_id = :amenity)";
        count("property_amenities added", selection, """
                insert into property_amenities (property_id, amenity_id)
                select :property, :amenity
                """ + selection + " on conflict do nothing", parameters);
    }

    private boolean count(String label, String selection, String write, Map<String, ?> parameters) {
        Integer changed = preview ? jdbc.queryForObject("select count(*)" + selection, parameters, Integer.class)
                : jdbc.update(write, parameters);
        counts.merge(label, changed, Integer::sum);
        return changed > 0;
    }

    List<String> report() {
        if (counts.values().stream().allMatch(value -> value == 0)) {
            return List.of("No seeded content changes found in the selected scope.");
        }
        return counts.entrySet().stream().filter(entry -> entry.getValue() != 0)
                .map(entry -> entry.getKey() + ": " + entry.getValue()
                        + (preview ? " would change" : " changed")).toList();
    }
}
