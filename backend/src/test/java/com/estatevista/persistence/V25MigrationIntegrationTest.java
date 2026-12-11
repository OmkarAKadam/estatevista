package com.estatevista.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * Real PostgreSQL verification for V25 on fresh and representative populated
 * V24 schemas. All work uses a disposable scratch schema and never touches the
 * shared application schema.
 */
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
class V25MigrationIntegrationTest {

    private static final UUID AGENT_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID CATEGORY_RESIDENTIAL = UUID.fromString("00000000-0000-0000-0000-000000000101");
    private static final UUID APARTMENT = UUID.fromString("00000000-0000-0000-0000-000000002001");
    private static final UUID AGENT_ROLE = UUID.fromString("00000000-0000-0000-0000-000000000002");

    private String scratchSchema;

    @AfterEach
    void dropScratchSchema() {
        if (scratchSchema == null) {
            return;
        }
        jdbc().execute("drop schema if exists " + scratchSchema + " cascade");
    }

    @Test
    void freshDatabaseMigratesAndEveryCoordinateInvariantHasADatabaseBackstop() {
        JdbcTemplate db = scratchAtV24("fresh");
        migrate(scratchSchema, null);

        assertThat(db.queryForObject("select count(*) from " + scratchSchema + ".properties", Integer.class)).isZero();
        assertThat(checkConstraints(db, scratchSchema))
                .contains(
                        "ck_properties_coordinates_paired",
                        "ck_properties_latitude_range",
                        "ck_properties_longitude_range");

        UUID noCoordinates = insertProperty(db, scratchSchema, null, null);
        UUID validCoordinates = insertProperty(db, scratchSchema, new BigDecimal("12.3456789"), new BigDecimal("77.1234567"));
        UUID boundaryCoordinates = insertProperty(db, scratchSchema, new BigDecimal("-90"), new BigDecimal("-180"));
        assertThat(db.queryForObject("select latitude from " + scratchSchema + ".properties where id = ?",
                BigDecimal.class, noCoordinates)).isNull();
        assertThat(db.queryForObject("select latitude from " + scratchSchema + ".properties where id = ?",
                BigDecimal.class, validCoordinates)).isEqualByComparingTo("12.3456789");
        assertThat(db.queryForObject("select longitude from " + scratchSchema + ".properties where id = ?",
                BigDecimal.class, boundaryCoordinates)).isEqualByComparingTo("-180");

        assertRejected(db, scratchSchema, insertStatement(scratchSchema, new BigDecimal("1"), null));
        assertRejected(db, scratchSchema, insertStatement(scratchSchema, null, new BigDecimal("1")));
        assertRejected(db, scratchSchema, insertStatement(scratchSchema, new BigDecimal("-90.0000001"), BigDecimal.ZERO));
        assertRejected(db, scratchSchema, insertStatement(scratchSchema, new BigDecimal("90.0000001"), BigDecimal.ZERO));
        assertRejected(db, scratchSchema, insertStatement(scratchSchema, BigDecimal.ZERO, new BigDecimal("-180.0000001")));
        assertRejected(db, scratchSchema, insertStatement(scratchSchema, BigDecimal.ZERO, new BigDecimal("180.0000001")));
        assertRejected(db, scratchSchema, rawInsertStatement(scratchSchema, "'NaN'", "0"));
        assertRejected(db, scratchSchema, rawInsertStatement(scratchSchema, "'Infinity'", "0"));
        assertRejected(db, scratchSchema, rawInsertStatement(scratchSchema, "'-Infinity'", "0"));
        assertRejected(db, scratchSchema, rawInsertStatement(scratchSchema, "'not-a-number'::numeric", "0"));

        // A half-set value cannot be introduced after V25 either.
        UUID id = insertProperty(db, scratchSchema, BigDecimal.ONE, BigDecimal.ONE);
        assertRejected(db, scratchSchema,
                "update " + scratchSchema + ".properties set latitude = null where id = '" + id + "'");
    }

    @Test
    void populatedV24PropertiesSurviveV25WithoutInventedOrDiscardedCoordinates() {
        JdbcTemplate db = scratchAtV24("populated");
        UUID noCoordinates = insertProperty(db, scratchSchema, null, null);
        UUID validCoordinates = insertProperty(db, scratchSchema, new BigDecimal("22.3072"), new BigDecimal("73.1812"));
        db.update("update " + scratchSchema + ".properties set address_line = ?, locality = ?, city = ?, "
                        + "state = ?, postal_code = ? where id = ?",
                "1 Test Road", "Satellite", "Ahmedabad", "Gujarat", "380015", validCoordinates);

        Map<String, Integer> checksumsBefore = checksums(db, scratchSchema);
        migrate(scratchSchema, null);
        Map<String, Integer> checksumsAfter = checksums(db, scratchSchema);

        for (Map.Entry<String, Integer> entry : checksumsBefore.entrySet()) {
            assertThat(checksumsAfter.get(entry.getKey()))
                    .as("checksum for applied migration " + entry.getKey())
                    .isEqualTo(entry.getValue());
        }
        assertThat(checksumsAfter.keySet()).containsAll(checksumsBefore.keySet());
        assertThat(checksumsAfter).containsKey("25");
        assertThat(db.queryForObject("select count(*) from " + scratchSchema + ".properties", Integer.class)).isEqualTo(2);
        assertThat(db.queryForObject("select latitude from " + scratchSchema + ".properties where id = ?",
                BigDecimal.class, noCoordinates)).isNull();
        assertThat(db.queryForObject("select longitude from " + scratchSchema + ".properties where id = ?",
                BigDecimal.class, noCoordinates)).isNull();
        assertThat(db.queryForObject("select latitude from " + scratchSchema + ".properties where id = ?",
                BigDecimal.class, validCoordinates)).isEqualByComparingTo("22.3072");
        assertThat(db.queryForObject("select longitude from " + scratchSchema + ".properties where id = ?",
                BigDecimal.class, validCoordinates)).isEqualByComparingTo("73.1812");
        assertThat(db.queryForObject("select address_line from " + scratchSchema + ".properties where id = ?",
                String.class, validCoordinates)).isEqualTo("1 Test Road");
        assertThat(db.queryForObject("select locality from " + scratchSchema + ".properties where id = ?",
                String.class, validCoordinates)).isEqualTo("Satellite");
        assertThat(db.queryForObject("select postal_code from " + scratchSchema + ".properties where id = ?",
                String.class, validCoordinates)).isEqualTo("380015");
    }

    @Test
    void populatedV24WithHalfSetHistoricalCoordinateFailsConservativelyWithoutRepairOrLoss() {
        JdbcTemplate db = scratchAtV24("partial");
        UUID id = insertProperty(db, scratchSchema, new BigDecimal("22.3"), null);

        assertThatThrownBy(() -> migrate(scratchSchema, null))
                .rootCause()
                .hasMessageContaining("V25 cannot enforce paired coordinates")
                .hasMessageContaining("Remediate")
                .hasMessageContaining("no value is invented or discarded");

        assertThat(db.queryForObject("select latitude from " + scratchSchema + ".properties where id = ?",
                BigDecimal.class, id)).isEqualByComparingTo("22.3");
        assertThat(db.queryForObject("select longitude from " + scratchSchema + ".properties where id = ?",
                BigDecimal.class, id)).isNull();
    }

    @Test
    void stageFourDataAndChecksumsSurviveStage51Upgrade() {
        JdbcTemplate db = scratchAtV24("stage51");
        migrate(scratchSchema, "25");
        UUID property = insertProperty(db, scratchSchema, new BigDecimal("18.5204"), new BigDecimal("73.8567"));
        UUID profile = UUID.randomUUID();
        UUID audit = UUID.randomUUID();
        db.update("insert into " + scratchSchema + ".agent_profiles (id, user_id, bio) values (?, ?, ?)",
                profile, AGENT_ID, "Existing biography");
        db.update("insert into " + scratchSchema + ".audit_logs (id, actor_id, action, entity_type, entity_id) "
                + "values (?, ?, 'PROPERTY_CREATE', 'PROPERTY', ?)", audit, AGENT_ID, property);

        Map<String, Integer> previous = checksums(db, scratchSchema);
        migrate(scratchSchema, null);

        assertThat(checksums(db, scratchSchema)).containsAllEntriesOf(previous).containsKeys("26", "27", "28");
        assertThat(db.queryForObject("select bio from " + scratchSchema + ".agent_profiles where id = ?",
                String.class, profile)).isEqualTo("Existing biography");
        assertThat(db.queryForObject("select publish_business_contacts from " + scratchSchema
                + ".agent_profiles where id = ?", Boolean.class, profile)).isFalse();
        assertThat(db.queryForObject("select longitude from " + scratchSchema + ".properties where id = ?",
                BigDecimal.class, property)).isEqualByComparingTo("73.8567");
        assertThat(db.queryForObject("select entity_id from " + scratchSchema + ".audit_logs where id = ?",
                UUID.class, audit)).isEqualTo(property);
        assertThat(db.queryForObject("select count(*) from " + scratchSchema + ".property_visits", Long.class)).isZero();
        assertThat(db.queryForObject("select count(*) from " + scratchSchema + ".property_reports", Long.class)).isZero();
    }

    private JdbcTemplate scratchAtV24(String label) {
        scratchSchema = "v25_" + label + "_" + UUID.randomUUID().toString().replace("-", "");
        JdbcTemplate db = jdbc();
        db.execute("create schema " + scratchSchema);
        migrate(scratchSchema, "24");
        insertAgent(db, scratchSchema);
        return db;
    }

    private static void insertAgent(JdbcTemplate db, String schema) {
        db.update("insert into " + schema + ".users "
                        + "(id, role_id, first_name, last_name, email, password_hash, account_status) "
                        + "values (?, ?, 'Migration', 'Check', ?, 'disposable-test-only', 'ACTIVE')",
                AGENT_ID, AGENT_ROLE, "v25-" + UUID.randomUUID() + "@example.invalid");
    }

    private static UUID insertProperty(JdbcTemplate db, String schema, BigDecimal latitude, BigDecimal longitude) {
        UUID id = UUID.randomUUID();
        db.update(insertStatement(schema, latitude, longitude).replace("__ID__", id.toString()));
        return id;
    }

    private static String insertStatement(String schema, BigDecimal latitude, BigDecimal longitude) {
        return rawInsertStatement(schema,
                latitude == null ? "null" : latitude.toPlainString(),
                longitude == null ? "null" : longitude.toPlainString());
    }

    private static String rawInsertStatement(String schema, String latitude, String longitude) {
        return "insert into " + schema + ".properties "
                + "(id, title, description, category_id, subtype_id, listing_type, price, currency_code, "
                + "city, state, country, status, primary_agent_id, created_by, latitude, longitude) values ("
                + "'__ID__', 'Migration check', 'Disposable migration verification', "
                + "'" + CATEGORY_RESIDENTIAL + "', '" + APARTMENT + "', 'SALE', 1, 'INR', "
                + "'City', 'State', 'India', 'DRAFT', '" + AGENT_ID + "', '" + AGENT_ID + "', "
                + latitude + ", " + longitude + ")";
    }

    private static void assertRejected(JdbcTemplate db, String schema, String statement) {
        String executable = statement.contains("__ID__")
                ? statement.replace("__ID__", UUID.randomUUID().toString()) : statement;
        assertThatThrownBy(() -> db.update(executable)).isInstanceOf(RuntimeException.class);
    }

    private static java.util.List<String> checkConstraints(JdbcTemplate db, String schema) {
        return db.queryForList("""
                select con.conname
                from pg_constraint con
                join pg_class rel on rel.oid = con.conrelid
                join pg_namespace nsp on nsp.oid = rel.relnamespace
                where nsp.nspname = ? and rel.relname = 'properties' and con.contype = 'c'
                """, String.class, schema);
    }

    private static Map<String, Integer> checksums(JdbcTemplate db, String schema) {
        Map<String, Integer> result = new LinkedHashMap<>();
        db.query("select version, checksum from " + schema + ".flyway_schema_history "
                        + "where success = true and checksum is not null order by installed_rank",
                rs -> {
                    result.put(rs.getString("version"), rs.getInt("checksum"));
                });
        return result;
    }

    private static void migrate(String schema, String target) {
        var configuration = Flyway.configure()
                .dataSource(System.getenv("TEST_DB_URL"), username(), password())
                .locations("classpath:db/migration")
                .schemas(schema)
                .cleanDisabled(true);
        if (target != null) {
            configuration.target(target);
        }
        configuration.load().migrate();
    }

    private static JdbcTemplate jdbc() {
        return new JdbcTemplate(dataSource());
    }

    private static DataSource dataSource() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setUrl(System.getenv("TEST_DB_URL"));
        dataSource.setUsername(username());
        dataSource.setPassword(password());
        return dataSource;
    }

    private static String username() {
        String username = System.getenv("TEST_DB_USERNAME");
        return username == null || username.isBlank() ? "postgres" : username;
    }

    private static String password() {
        String password = System.getenv("TEST_DB_PASSWORD");
        return password == null ? "" : password;
    }
}
