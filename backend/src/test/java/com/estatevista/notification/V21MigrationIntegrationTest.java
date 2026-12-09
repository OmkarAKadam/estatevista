package com.estatevista.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Fresh and populated upgrade verification for durable notification event keys. */
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
class V21MigrationIntegrationTest {

    private static final UUID BUYER_ROLE_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private String temporaryDatabaseName;

    @Test
    void v21PreservesHistoricalDuplicatesBackfillsUniqueLegacyKeysAndEnforcesRecipientScopedEventUniqueness() {
        DatabaseUrls urls = DatabaseUrls.parse(System.getenv("TEST_DB_URL"));
        temporaryDatabaseName = "estatevista_v21_" + UUID.randomUUID().toString().replace("-", "");

        JdbcTemplate administration = new JdbcTemplate(dataSource(urls.adminUrl()));
        administration.execute("create database \"" + temporaryDatabaseName + "\"");

        DataSource targetDataSource = dataSource(urls.targetUrl(temporaryDatabaseName));
        JdbcTemplate jdbc = new JdbcTemplate(targetDataSource);

        Flyway.configure().dataSource(targetDataSource).locations("classpath:db/migration").target("20").load().migrate();

        UUID recipientId = UUID.randomUUID();
        UUID otherRecipientId = UUID.randomUUID();
        insertUser(jdbc, recipientId, "v21-a-" + suffix());
        insertUser(jdbc, otherRecipientId, "v21-b-" + suffix());

        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();
        Timestamp createdAt = Timestamp.from(Instant.parse("2025-01-01T00:00:00Z"));
        insertLegacyNotification(jdbc, firstId, recipientId, conversationId, createdAt);
        insertLegacyNotification(jdbc, secondId, recipientId, conversationId, createdAt); // historical duplicate shape preserved

        Flyway.configure().dataSource(targetDataSource).locations("classpath:db/migration").target("21").load().migrate();

        assertThat(jdbc.queryForObject("select count(*) from notifications", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select event_key from notifications where id = ?", String.class, firstId))
                .isEqualTo("legacy:" + firstId);
        assertThat(jdbc.queryForObject("select event_key from notifications where id = ?", String.class, secondId))
                .isEqualTo("legacy:" + secondId);
        assertThat(jdbc.queryForObject("""
                select is_nullable from information_schema.columns
                where table_schema = 'public' and table_name = 'notifications' and column_name = 'event_key'
                """, String.class)).isEqualTo("NO");
        assertThat(constraintExists(jdbc, "uk_notifications_recipient_event")).isTrue();
        List<String> historicalEventKeys = jdbc.queryForList("select event_key from notifications", String.class);
        assertThat(historicalEventKeys).hasSize(2).doesNotHaveDuplicates();

        String sharedEvent = "chat.message:" + UUID.randomUUID();
        insertDeduplicatedNotification(jdbc, recipientId, sharedEvent);
        assertThatThrownBy(() -> insertDeduplicatedNotification(jdbc, recipientId, sharedEvent))
                .isInstanceOf(DataIntegrityViolationException.class);
        insertDeduplicatedNotification(jdbc, otherRecipientId, sharedEvent); // recipient isolation
        insertDeduplicatedNotification(jdbc, recipientId, sharedEvent + "-repeated"); // legitimate repeated event
    }

    @Test
    void freshSchemaCanInitializeThroughV21() {
        DatabaseUrls urls = DatabaseUrls.parse(System.getenv("TEST_DB_URL"));
        temporaryDatabaseName = "estatevista_v21_fresh_" + UUID.randomUUID().toString().replace("-", "");
        JdbcTemplate administration = new JdbcTemplate(dataSource(urls.adminUrl()));
        administration.execute("create database \"" + temporaryDatabaseName + "\"");
        DataSource targetDataSource = dataSource(urls.targetUrl(temporaryDatabaseName));

        Flyway.configure().dataSource(targetDataSource).locations("classpath:db/migration").target("21").load().migrate();

        JdbcTemplate jdbc = new JdbcTemplate(targetDataSource);
        assertThat(jdbc.queryForObject("""
                select version from flyway_schema_history where success = true order by installed_rank desc limit 1
                """, String.class)).isEqualTo("21");
    }

    @AfterEach
    void dropTemporaryDatabase() {
        if (temporaryDatabaseName == null) {
            return;
        }
        JdbcTemplate administration = new JdbcTemplate(
                dataSource(DatabaseUrls.parse(System.getenv("TEST_DB_URL")).adminUrl()));
        administration.queryForList("""
                select pg_terminate_backend(pid) from pg_stat_activity
                where datname = ? and pid <> pg_backend_pid()
                """, Object.class, temporaryDatabaseName);
        administration.execute("drop database if exists \"" + temporaryDatabaseName + "\"");
    }

    private static void insertLegacyNotification(
            JdbcTemplate jdbc, UUID id, UUID recipientId, UUID conversationId, Timestamp createdAt) {
        jdbc.update("""
                insert into notifications
                    (id, recipient_id, type, title, body, resource_type, resource_id, is_read, read_at, created_at)
                values (?, ?, 'NEW_MESSAGE', 'New message', 'Same historical body', 'CONVERSATION', ?, true, ?, ?)
                """, id, recipientId, conversationId, createdAt, createdAt);
    }

    private static void insertDeduplicatedNotification(JdbcTemplate jdbc, UUID recipientId, String eventKey) {
        jdbc.update("""
                insert into notifications
                    (id, recipient_id, type, title, body, resource_type, resource_id, is_read, event_key)
                values (?, ?, 'NEW_MESSAGE', 'New message', 'body', 'CONVERSATION', ?, false, ?)
                """, UUID.randomUUID(), recipientId, UUID.randomUUID(), eventKey);
    }

    private static void insertUser(JdbcTemplate jdbc, UUID id, String emailLocalPart) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                insert into users (id, role_id, first_name, last_name, email, password_hash, account_status, created_at, updated_at)
                values (?, ?, 'V21', 'Migration', ?, 'not-a-real-password-hash', 'ACTIVE', ?, ?)
                """, id, BUYER_ROLE_ID, emailLocalPart + "@example.com", now, now);
    }

    private static boolean constraintExists(JdbcTemplate jdbc, String name) {
        Boolean exists = jdbc.queryForObject("""
                select exists (
                    select 1 from pg_constraint where conname = ? and contype = 'u'
                )
                """, Boolean.class, name);
        return Boolean.TRUE.equals(exists);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private static DriverManagerDataSource dataSource(String url) {
        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setDriverClassName("org.postgresql.Driver");
        dataSource.setUrl(url);
        String username = System.getenv("TEST_DB_USERNAME");
        String password = System.getenv("TEST_DB_PASSWORD");
        if (username != null && !username.isBlank()) {
            dataSource.setUsername(username);
        }
        if (password != null) {
            dataSource.setPassword(password);
        }
        return dataSource;
    }

    /** Same disposable PostgreSQL URL rewriting as the established V19 migration test. */
    private record DatabaseUrls(String adminUrl, String targetPrefix, String query) {

        private static final java.util.regex.Pattern NETWORK_URL =
                java.util.regex.Pattern.compile("^(jdbc:postgresql://[^/]+/)([^?;]+)(\\?.*)?$");
        private static final java.util.regex.Pattern LOCAL_URL =
                java.util.regex.Pattern.compile("^(jdbc:postgresql:)([^?;]+)(\\?.*)?$");

        static DatabaseUrls parse(String url) {
            java.util.regex.Matcher matcher = NETWORK_URL.matcher(url);
            if (!matcher.matches()) {
                matcher = LOCAL_URL.matcher(url);
            }
            if (!matcher.matches()) {
                throw new IllegalArgumentException("Unsupported TEST_DB_URL");
            }
            String query = matcher.group(3) == null ? "" : matcher.group(3);
            return new DatabaseUrls(matcher.group(1) + "postgres" + query, matcher.group(1), query);
        }

        String targetUrl(String databaseName) {
            return targetPrefix + databaseName + query;
        }
    }
}
