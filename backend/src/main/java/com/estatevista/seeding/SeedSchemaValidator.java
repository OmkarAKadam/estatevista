package com.estatevista.seeding;

import java.util.LinkedHashSet;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import java.util.List;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Read-only preflight validation for the seeder.
 *
 * <p>The seeder never creates, drops, truncates, or repairs schema objects. It
 * only verifies that the connected database already contains the approved
 * Stage 9 schema and reference data, and that Flyway has no failed migration.</p>
 */
@Component
public class SeedSchemaValidator {

    private static final Set<String> REQUIRED_TABLES = Set.of(
            "flyway_schema_history",
            "roles",
            "users",
            "agent_profiles",
            "owner_authorizations",
            "account_action_tokens",
            "property_categories",
            "property_subtypes",
            "properties",
            "property_residential_details",
            "property_commercial_details",
            "property_images",
            "amenities",
            "property_amenities",
            "favorites",
            "inquiries",
            "conversations",
            "messages",
            "conversation_read_states",
            "notifications", "property_visits", "property_reports");

    private static final Set<String> REQUIRED_COLUMNS = Set.of(
            "users.id", "users.role_id", "users.email", "users.password_hash",
            "users.account_status",
            "agent_profiles.id", "agent_profiles.user_id", "agent_profiles.specialization",
            "agent_profiles.publish_business_contacts", "property_visits.status", "property_reports.status",
            "owner_authorizations.id", "owner_authorizations.user_id",
            "properties.id", "properties.title", "properties.slug",
            "properties.description", "properties.category_id", "properties.subtype_id",
            "properties.listing_type", "properties.price", "properties.currency_code",
            "properties.city", "properties.state", "properties.country",
            "properties.latitude", "properties.longitude", "properties.status",
            "properties.primary_agent_id", "properties.created_by",
            "properties.published_at",
            "property_images.id", "property_images.property_id",
            "property_images.storage_provider", "property_images.storage_public_id",
            "property_images.image_url", "property_images.sort_order",
            "property_images.is_primary",
            "favorites.id", "favorites.buyer_id", "favorites.property_id",
            "inquiries.id", "inquiries.buyer_id", "inquiries.property_id",
            "inquiries.assigned_agent_id", "inquiries.status",
            "conversations.id", "conversations.buyer_id", "conversations.property_id",
            "conversations.assigned_agent_id", "conversations.status",
            "messages.id", "messages.conversation_id", "messages.sender_id",
            "messages.message_type", "messages.content", "messages.sent_at",
            "messages.idempotency_key",
            "conversation_read_states.conversation_id",
            "conversation_read_states.user_id",
            "notifications.id", "notifications.recipient_id", "notifications.type",
            "notifications.title", "notifications.body", "notifications.is_read",
            "property_amenities.property_id", "property_amenities.amenity_id");

    private final JdbcTemplate jdbc;
    private final DataSource dataSource;

    public SeedSchemaValidator(JdbcTemplate jdbc, DataSource dataSource) {
        this.jdbc = jdbc;
        this.dataSource = dataSource;
    }

    public void validate() {
        Set<String> tables = new LinkedHashSet<>(jdbc.queryForList(
                "select table_name from information_schema.tables where table_schema = 'public'",
                String.class));
        Set<String> missingTables = new LinkedHashSet<>(REQUIRED_TABLES);
        missingTables.removeAll(tables);
        if (!missingTables.isEmpty()) {
            throw new IllegalStateException(
                    "The connected database is missing required tables: " + missingTables);
        }

        Set<String> columns = new LinkedHashSet<>();
        for (String table : REQUIRED_TABLES) {
            if (table.equals("flyway_schema_history") || table.equals("account_action_tokens")) {
                continue;
            }
            for (String column : jdbc.queryForList(
                    "select column_name from information_schema.columns "
                            + "where table_schema = 'public' and table_name = ?",
                    String.class,
                    table)) {
                columns.add(table + "." + column);
            }
        }
        Set<String> missingColumns = new LinkedHashSet<>(REQUIRED_COLUMNS);
        missingColumns.removeAll(columns);
        if (!missingColumns.isEmpty()) {
            throw new IllegalStateException(
                    "The connected database is missing required columns: " + missingColumns);
        }

        long failedMigrations = jdbc.queryForObject(
                "select count(*) from flyway_schema_history where success = false", Long.class);
        if (failedMigrations > 0) {
            throw new IllegalStateException(
                    "Flyway reports " + failedMigrations
                            + " failed migration(s). The seeder does not repair Flyway history.");
        }

        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .schemas("public").cleanDisabled(true).load().validate();

        long roles = jdbc.queryForObject(
                "select count(*) from roles where name in ('BUYER', 'AGENT', 'ADMIN')", Long.class);
        if (roles != 3) {
            throw new IllegalStateException(
                    "The approved BUYER/AGENT/ADMIN roles are not present exactly once");
        }

        long categories = jdbc.queryForObject(
                "select count(*) from property_categories where name in ('RESIDENTIAL', 'COMMERCIAL')",
                Long.class);
        if (categories != 2) {
            throw new IllegalStateException(
                    "The approved RESIDENTIAL/COMMERCIAL categories are not present");
        }

        List<String> requiredSubtypes = List.of(
                "Apartment", "Villa", "Independent House", "Penthouse",
                "Office Space", "Retail Shop", "Showroom", "Warehouse", "Commercial Plot");
        for (String subtype : requiredSubtypes) {
            Long count = jdbc.queryForObject(
                    "select count(*) from property_subtypes where name = ?",
                    Long.class,
                    subtype);
            if (count == null || count == 0) {
                throw new IllegalStateException(
                        "Required property subtype is missing: " + subtype);
            }
        }

        Long amenities = jdbc.queryForObject("select count(*) from amenities", Long.class);
        if (amenities == null || amenities < 3) {
            throw new IllegalStateException(
                    "At least three approved amenities are required before seeding");
        }

        // The seeder relies on these database-enforced business rules for its
        // idempotent inserts. Missing indexes are a schema blocker, not a
        // reason to repair the database from this command.
        List<String> requiredIndexes = List.of(
                "uk_users_email",
                "uk_property_images_primary",
                "uk_favorites_buyer_property",
                "uk_inquiries_active_buyer_property",
                "uk_conversations_buyer_property",
                "uk_messages_conversation_sender_idempotency");
        for (String index : requiredIndexes) {
            Long count = jdbc.queryForObject(
                    "select count(*) from pg_indexes "
                            + "where schemaname = 'public' and indexname = ?",
                    Long.class,
                    index);
            if (count == null || count == 0) {
                throw new IllegalStateException(
                        "The connected database is missing the required business index: "
                                + index);
            }
        }
    }
}
