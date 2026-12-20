package com.estatevista.seeding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import javax.imageio.ImageIO;

import com.estatevista.property.GeographicBounds;
import com.estatevista.property.PropertyService;
import com.estatevista.property.dto.PropertySummaryResponse;
import com.estatevista.property.image.ImageStorage;
import com.estatevista.property.image.SanitizedImage;
import com.estatevista.property.image.StoredImage;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.transaction.annotation.Transactional;

/**
 * Real-PostgreSQL verification of both seeders.
 *
 * <p>Runs only against an isolated database supplied through {@code TEST_DB_URL}.
 * The test transaction is rolled back, so no seed row survives the suite. The
 * external image boundary is replaced with an in-memory adapter; no Cloudinary
 * call and no fabricated production URL is involved.</p>
 */
@SpringBootTest
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
@Transactional
@Import(DataSeederIntegrationTest.FakeStorageConfiguration.class)
class DataSeederIntegrationTest {

    @Autowired
    private DataSeedService seeder;

    @Autowired
    private PropertyService propertyService;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private NamedParameterJdbcTemplate namedJdbc;

    @Autowired
    private FakeImageStorage storage;

    @Autowired
    private SeedImageWriter writer;

    @TempDir
    Path imageRoot;

    @Test
    void demoThenFullExpandsWithoutDuplicatesAndNeverDeletesUnrelatedData() {
        UUID markerUser = insertMarkerUser();
        UUID markerProperty = insertMarkerProperty(markerUser);
        UUID markerFavorite = insertMarkerFavorite(markerUser, markerProperty);
        long flywayRowsBefore = count("select count(*) from flyway_schema_history");

        SeedSummary demo = seeder.run(options(SeedMode.DEMO, false, false, null));
        assertThat(demo.accountsCreated()).isEqualTo(3);
        assertThat(demo.propertiesCreated()).isEqualTo(40);
        assertThat(demo.publishedActual()).isZero();
        assertThat(demo.draftsActual()).isEqualTo(40);
        assertThat(demo.warnings())
                .anyMatch(warning -> warning.contains("Image seeding is disabled"));

        assertThat(countSeedProperties(40)).isEqualTo(40);
        assertThat(countSeedAccounts()).isEqualTo(3);
        assertThat(countSeedAgentProfiles()).isEqualTo(1);
        assertThat(countSeedOwnerGrants()).isEqualTo(1);
        assertThat(count("select count(*) from users where id = ?", markerUser)).isEqualTo(1);

        SeedSummary demoAgain = seeder.run(options(SeedMode.DEMO, false, false, null));
        assertThat(demoAgain.accountsCreated()).isZero();
        assertThat(demoAgain.accountsReused()).isEqualTo(3);
        assertThat(demoAgain.propertiesCreated()).isZero();
        assertThat(demoAgain.propertiesReused()).isEqualTo(40);
        assertThat(countSeedProperties(40)).isEqualTo(40);

        SeedSummary full = seeder.run(options(SeedMode.FULL, false, false, null));
        assertThat(full.propertiesCreated()).isEqualTo(60);
        assertThat(full.propertiesReused()).isEqualTo(40);
        assertThat(countSeedProperties(100)).isEqualTo(100);
        assertThat(countSeedAccounts()).isEqualTo(3);

        SeedSummary fullAgain = seeder.run(options(SeedMode.FULL, false, false, null));
        assertThat(fullAgain.propertiesCreated()).isZero();
        assertThat(fullAgain.propertiesReused()).isEqualTo(100);
        assertThat(countSeedProperties(100)).isEqualTo(100);

        SeedSummary demoAfterFull = seeder.run(options(SeedMode.DEMO, false, false, null));
        assertThat(demoAfterFull.propertiesCreated()).isZero();
        assertThat(demoAfterFull.propertiesReused()).isEqualTo(40);
        assertThat(countSeedProperties(100)).isEqualTo(100);

        assertThat(count("select count(*) from users where id = ?", markerUser)).isEqualTo(1);
        assertThat(count("""
                select count(*) from properties
                where id = ? and title = 'Unrelated Marker Property' and status = 'DRAFT'
                """, markerProperty)).isEqualTo(1);
        assertThat(count("select count(*) from favorites where id = ?", markerFavorite))
                .isEqualTo(1);
        assertThat(count("select count(*) from flyway_schema_history"))
                .isEqualTo(flywayRowsBefore);
        assertThat(count("select count(*) from flyway_schema_history where success = false"))
                .isZero();
    }

    @Test
    void demoSeededPublishedPropertiesHaveCompleteValidCoordinatesAndSupportGeographicDiscovery() throws IOException {
        runPublishedSeeder(SeedMode.DEMO);

        assertSeededCoordinatesCompleteAndDiscoverable(SeedMode.DEMO.defaultPropertyCount());
    }

    @Test
    void fullSeededPublishedPropertiesHaveCompleteValidCoordinatesAndSupportGeographicDiscovery() throws IOException {
        runPublishedSeeder(SeedMode.FULL);

        assertSeededCoordinatesCompleteAndDiscoverable(SeedMode.FULL.defaultPropertyCount());
    }

    private void runPublishedSeeder(SeedMode mode) throws IOException {
        createImages(imageRoot);
        SeedOptions options = new SeedOptions(
                mode, false, mode.defaultPropertyCount(), mode.favoriteCount(), mode.inquiryCount(),
                mode.conversationCount(), mode.messageCount(), mode.notificationCount(),
                true, true, catalog(),
                "test-admin-password", "test-agent-password", "test-buyer-password", imageRoot);
        seeder.run(options);
    }

    private void assertSeededCoordinatesCompleteAndDiscoverable(int propertyCount) {
        assertThat(countSeedProperties(propertyCount)).isEqualTo(propertyCount);
        assertThat(count("""
                select count(*) from properties
                where latitude is null or longitude is null
                   or latitude < -90 or latitude > 90
                   or longitude < -180 or longitude > 180
                """)).isZero();
        assertThat(count("""
                select count(*) from properties
                where latitude is not null and scale(latitude) > 7
                """)).isZero();
        assertThat(count("select count(*) from properties where status = 'PUBLISHED' "
                + "and latitude is not null and longitude is not null")).isGreaterThan(0);

        GeographicBounds powaiViewport = new GeographicBounds(
                new java.math.BigDecimal("19.1100000"), new java.math.BigDecimal("19.1200000"),
                new java.math.BigDecimal("72.9000000"), new java.math.BigDecimal("72.9100000"));
        var result = propertyService.search(
                null, null, null, null, null, null, null, null, null, null,
                List.of(), powaiViewport, "newest", 0, 100);
        List<PropertySummaryResponse> data = result.data();
        assertThat(data.stream().map(PropertySummaryResponse::id)).contains(SeedIds.property(0));
        assertThat(data).allSatisfy(summary -> {
            assertThat(summary.latitude()).isNotNull();
            assertThat(summary.longitude()).isNotNull();
            assertThat(summary.latitude()).isBetween(
                    java.math.BigDecimal.valueOf(-90), java.math.BigDecimal.valueOf(90));
            assertThat(summary.longitude()).isBetween(
                    java.math.BigDecimal.valueOf(-180), java.math.BigDecimal.valueOf(180));
        });
    }

    @Test
    void imageEnabledRunPublishesAndSeedsInteractionsIdempotently() throws IOException {
        useEmptySeederSchema();
        createImages(imageRoot);
        storage.reset();

        SeedOptions options = new SeedOptions(
                SeedMode.DEMO, false, 40, 8, 6, 3, 25, 15,
                true, true, catalog(),
                "test-admin-password", "test-agent-password", "test-buyer-password",
                imageRoot);

        SeedSummary demo = seeder.run(options);
        assertThat(demo.publishedActual()).isEqualTo(35);
        assertThat(demo.draftsActual()).isEqualTo(5);
        assertThat(demo.imagesUploaded()).isEqualTo(139);
        assertThat(demo.favoritesCreated()).isEqualTo(8);
        assertThat(demo.inquiriesCreated()).isEqualTo(6);
        assertThat(demo.conversationsCreated()).isEqualTo(3);
        assertThat(demo.messagesCreated()).isEqualTo(25);
        assertThat(demo.notificationsCreated()).isEqualTo(15);
        assertThat(storage.uploads()).hasSize(139);

        assertThat(countSeedPropertiesByStatus("PUBLISHED")).isEqualTo(35);
        assertThat(countSeedPropertiesByStatus("DRAFT")).isEqualTo(5);
        assertThat(countSeedRows("select count(*) from property_images where property_id in (:ids)"))
                .isEqualTo(139);
        assertThat(countSeedRows("""
                select count(*) from (
                    select property_id
                    from property_images
                    where property_id in (:ids)
                    group by property_id
                    having count(*) between 3 and 5
                ) grouped
                """)).isEqualTo(35);
        assertThat(countSeedRows("""
                select count(*) from (
                    select property_id
                    from property_images
                    where property_id in (:ids)
                    group by property_id
                    having count(*) filter (where is_primary) <> 1
                ) grouped
                """)).isZero();
        assertThat(countSeedRows("select count(*) from favorites where property_id in (:ids)"))
                .isEqualTo(8);
        assertThat(countSeedRows("select count(*) from inquiries where property_id in (:ids)"))
                .isEqualTo(6);
        assertThat(countSeedRows("select count(*) from conversations where property_id in (:ids)"))
                .isEqualTo(3);
        assertThat(countSeedRows("select count(distinct status) from property_visits where property_id in (:ids)"))
                .isEqualTo(4);
        assertThat(countSeedRows("select count(distinct status) from property_reports where property_id in (:ids)"))
                .isEqualTo(4);
        assertThat(countSeedRows("""
                select count(*) from property_reports where property_id in (:ids)
                  and status = 'RESOLVED' and outcome = 'RESOLVED'
                  and created_at <= reviewed_at and reviewed_at <= resolved_at and resolved_at <= updated_at
                  and char_length(resolution_reason) > 0
                """)).isEqualTo(1);
        assertThat(count("""
                select count(*) from agent_profiles where specialization = 'BOTH'
                  and experience_years = 6 and publish_business_contacts = false
                """)).isOne();
        assertThat(countSeedRows("""
                select count(*) from messages
                where conversation_id in (
                    select id from conversations where property_id in (:ids))
                """)).isEqualTo(25);
        assertThat(countSeedRows("""
                select count(*) from notifications
                where resource_type = 'CONVERSATION'
                  and resource_id in (
                      select id from conversations where property_id in (:ids))
                """)).isEqualTo(15);
        assertThat(countSeedRows("""
                select count(*) from conversation_read_states
                where conversation_id in (
                    select id from conversations where property_id in (:ids))
                """)).isEqualTo(6);

        SeedSummary demoAgain = seeder.run(options);
        assertThat(demoAgain.imagesUploaded()).isZero();
        assertThat(demoAgain.propertiesCreated()).isZero();
        assertThat(demoAgain.favoritesCreated()).isZero();
        assertThat(demoAgain.inquiriesCreated()).isZero();
        assertThat(demoAgain.conversationsCreated()).isZero();
        assertThat(demoAgain.messagesCreated()).isZero();
        assertThat(demoAgain.notificationsCreated()).isZero();
        assertThat(storage.uploads()).hasSize(139);
        assertThat(countSeedRows("select count(*) from property_visits where property_id in (:ids)")).isEqualTo(4);
        assertThat(countSeedRows("select count(*) from property_reports where property_id in (:ids)")).isEqualTo(4);

        SeedSummary full = seeder.run(new SeedOptions(
                SeedMode.FULL, false, 100, 20, 15, 8, 80, 30,
                true, true, catalog(),
                "test-admin-password", "test-agent-password", "test-buyer-password",
                imageRoot));
        assertThat(full.propertiesCreated()).isEqualTo(60);
        assertThat(full.publishedActual()).isEqualTo(90);
        assertThat(countSeedRows("select count(*) from property_visits where property_id in (:ids)")).isEqualTo(4);
        assertThat(countSeedRows("select count(*) from property_reports where property_id in (:ids)")).isEqualTo(4);
        assertThat(full.draftsActual()).isEqualTo(10);
        assertThat(full.imagesUploaded()).isEqualTo(221);
        assertThat(full.favoritesCreated()).isEqualTo(12);
        assertThat(full.inquiriesCreated()).isEqualTo(9);
        assertThat(full.conversationsCreated()).isEqualTo(5);
        assertThat(full.messagesCreated()).isEqualTo(55);
        assertThat(full.notificationsCreated()).isEqualTo(15);
        assertThat(storage.uploads()).hasSize(360);

        assertThat(countSeedPropertiesByStatus("PUBLISHED")).isEqualTo(90);
        assertThat(countSeedPropertiesByStatus("DRAFT")).isEqualTo(10);
        assertThat(countSeedRows("select count(*) from favorites where property_id in (:ids)"))
                .isEqualTo(20);
        assertThat(countSeedRows("select count(*) from inquiries where property_id in (:ids)"))
                .isEqualTo(15);
        assertThat(countSeedRows("select count(*) from conversations where property_id in (:ids)"))
                .isEqualTo(8);
        assertThat(countSeedRows("""
                select count(*) from messages
                where conversation_id in (
                    select id from conversations where property_id in (:ids))
                """)).isEqualTo(80);
        assertThat(count("""
                select count(*) from (
                    select sender_id, lag(sender_id) over (partition by conversation_id order by sent_at, id) as previous
                    from messages
                ) turns where sender_id = previous
                """)).isZero();
        assertThat(count("""
                select count(*) from notifications n where not exists (
                    select 1 from messages m where m.conversation_id = n.resource_id
                        and m.sent_at = n.created_at and m.sender_id <> n.recipient_id)
                """)).isZero();
        assertThat(countSeedRows("""
                select count(*) from notifications
                where resource_type = 'CONVERSATION'
                  and resource_id in (
                      select id from conversations where property_id in (:ids))
                """)).isEqualTo(30);

        SeedSummary fullAgain = seeder.run(new SeedOptions(
                SeedMode.FULL, false, 100, 20, 15, 8, 80, 30,
                true, true, catalog(),
                "test-admin-password", "test-agent-password", "test-buyer-password",
                imageRoot));
        assertThat(fullAgain.imagesUploaded()).isZero();
        assertThat(fullAgain.favoritesCreated()).isZero();
        assertThat(fullAgain.inquiriesCreated()).isZero();
        assertThat(fullAgain.conversationsCreated()).isZero();
        assertThat(fullAgain.messagesCreated()).isZero();
        assertThat(fullAgain.notificationsCreated()).isZero();
        assertThat(countSeedRows("select count(*) from property_reports where property_id in (:ids)")).isEqualTo(4);
        assertThat(storage.uploads()).hasSize(360);
    }

    private String seederSchema;

    private void useEmptySeederSchema() {
        // Other suites commit users and notifications in public. Keep the empty-target
        // and whole-catalogue assertions independent of Surefire's class order.
        seederSchema = "seeder_test_" + UUID.randomUUID().toString().replace("-", "");
        Flyway.configure().dataSource(jdbc.getDataSource()).schemas(seederSchema).load().migrate();
        jdbc.execute("set local search_path to " + seederSchema);
        assertThat(jdbc.queryForObject("select current_schema()", String.class)).isEqualTo(seederSchema);
    }

    @AfterTransaction
    void removeSeederSchema() {
        if (seederSchema != null) {
            jdbc.execute("drop schema if exists " + seederSchema + " cascade");
        }
    }

    @Test
    void showcaseInventoryAndFullRetryUseExactlyThreeImagesPerPublishedProperty() throws IOException {
        useEmptySeederSchema();
        createImages(imageRoot, 3);
        storage.reset();
        String prefix = "estatevista/showcase-" + UUID.randomUUID().toString().replace("-", "");
        var manifest = imageRoot.resolve("inventory.txt");
        var plan = SeedPlan.of(SeedMode.FULL, 100);
        var env = new MockEnvironment()
                .withProperty("SHOWCASE_HOST", "ep-example.us-east-2.aws.neon.tech")
                .withProperty("SHOWCASE_MANIFEST", manifest.toString())
                .withProperty("app.storage.cloudinary.enabled", "true")
                .withProperty("app.storage.cloudinary.folder", prefix)
                .withProperty("app.email.enabled", "false");
        env.setActiveProfiles("showcase");
        var hostedPreview = new SeedOptions(SeedMode.FULL, true, 100, 20, 15, 8, 80, 30,
                true, true, ShowcaseProvisioning.DATABASE, null, null, null, imageRoot);
        assertThatThrownBy(() -> ShowcaseProvisioning.prepare(env, jdbc, hostedPreview, false,
                catalog(), plan, writer)).hasMessageContaining("Hosted target");
        assertThat(manifest).doesNotExist();

        // Substitute only endpoint metadata and role. State queries use the disposable database.
        var endpoint = mock(JdbcOperations.class, delegatesTo(jdbc));
        doReturn("estatevista_app").when(endpoint).queryForObject("select current_user", String.class);
        doReturn("jdbc:postgresql://ep-example.us-east-2.aws.neon.tech:5432/estatevista_showcase"
                + "?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory&connectTimeout=10")
                .when(endpoint).execute(any(ConnectionCallback.class));
        ShowcaseProvisioning.prepare(env, endpoint, hostedPreview, false,
                ShowcaseProvisioning.DATABASE, plan, writer);
        var ids = Files.readAllLines(manifest);
        assertThat(ids).hasSize(270).doesNotHaveDuplicates();
        ShowcaseProvisioning.checkState(jdbc, ids);
        var preview = seeder.run(options(SeedMode.FULL, true, true, imageRoot));
        assertThat(preview.publishedActual()).isEqualTo(90);
        assertThat(countSeedAccounts()).isZero();
        assertThat(storage.uploads()).isEmpty();
        storage.prefix = prefix;
        SeedSummary full = seeder.run(options(SeedMode.FULL, false, true, imageRoot));
        assertThat(full.propertiesCreated()).isEqualTo(100);
        assertThat(full.publishedActual()).isEqualTo(90);
        assertThat(full.draftsActual()).isEqualTo(10);
        assertThat(full.imagesUploaded()).isEqualTo(270);
        assertThat(full.favoritesCreated()).isEqualTo(20);
        assertThat(full.inquiriesCreated()).isEqualTo(15);
        assertThat(full.conversationsCreated()).isEqualTo(8);
        assertThat(full.messagesCreated()).isEqualTo(80);
        assertThat(full.notificationsCreated()).isEqualTo(30);
        ShowcaseProvisioning.prepare(env, endpoint, hostedPreview, false,
                ShowcaseProvisioning.DATABASE, plan, writer);
        assertThatThrownBy(() -> ShowcaseProvisioning.checkState(jdbc, List.of()))
                .hasMessageContaining("Reconcile");
        var retry = seeder.run(options(SeedMode.FULL, false, true, imageRoot));
        assertThat(retry.accountsCreated() + retry.propertiesCreated() + retry.imagesUploaded()
                + retry.favoritesCreated() + retry.inquiriesCreated() + retry.conversationsCreated()
                + retry.messagesCreated() + retry.notificationsCreated()).isZero();
        assertThat(storage.uploads()).hasSize(270);
        insertMarkerUser();
        assertThatThrownBy(() -> ShowcaseProvisioning.checkState(jdbc, ids))
                .hasMessageContaining("Reconcile");
        storage.reset();
    }

    @Test
    void fullSeederCanStartFromAnEmptyCatalogue() throws IOException {
        createImages(imageRoot);
        storage.reset();
        SeedSummary full = seeder.run(options(SeedMode.FULL, false, true, imageRoot));
        assertThat(full.propertiesCreated()).isEqualTo(100);
        assertThat(full.publishedActual()).isEqualTo(90);
        assertThat(full.draftsActual()).isEqualTo(10);
        assertThat(full.conversationsCreated()).isEqualTo(8);
        assertThat(full.messagesCreated()).isEqualTo(80);
        assertThat(full.notificationsCreated()).isEqualTo(30);
        assertThat(countSeedRows("""
                select count(*) from properties p join property_categories c on c.id = p.category_id
                where p.id in (:ids) and c.name = 'COMMERCIAL'
                """)).isEqualTo(35);
        assertThat(seeder.run(options(SeedMode.DEMO, false, true, imageRoot)).propertiesCreated()).isZero();
        assertThat(countSeedProperties(100)).isEqualTo(100);
        assertThat(countSeedPropertiesByStatus("PUBLISHED")).isEqualTo(90);
        assertThat(storage.uploads()).hasSize(360);
    }

    @Test
    void refreshUpgradesLegacyContentWithoutTouchingUserDataAssetsOrCredentials() throws IOException {
        createImages(imageRoot);
        storage.reset();
        seeder.run(options(SeedMode.DEMO, false, true, imageRoot));
        UUID buyer = SeedIds.account("buyer");
        UUID property = SeedIds.property(0);
        UUID conversation = SeedIds.conversation(0);
        UUID manualMessage = UUID.randomUUID();
        UUID manualNotification = UUID.randomUUID();
        UUID seedImage = SeedIds.propertyImageRow(property, 0);
        String hash = jdbc.queryForObject("select password_hash from users where id = ?", String.class, buyer);
        Map<String, Object> originalAsset = jdbc.queryForMap("""
                select image_url, storage_public_id, property_id, sort_order, is_primary
                from property_images where id = ?
                """, seedImage);
        jdbc.update("update users set first_name = 'Seed', last_name = 'Buyer' where id = ?", buyer);
        jdbc.update("update properties set title = 'Seed Apartment in Mumbai #1', slug = ? where id = ?",
                SeedPlan.legacySlug(SeedPlan.of(SeedMode.DEMO, 1).properties().getFirst()), property);
        jdbc.update("update property_images set alt_text = 'Seed Apartment in Mumbai #1 image 1' where id = ?", seedImage);
        jdbc.update("update inquiries set subject = 'Seeded inquiry #1' where id = ?", SeedIds.inquiry(0));
        jdbc.update("update messages set content = 'Seeded conversation message #1' where id = ?", SeedIds.message(0));
        jdbc.update("update notifications set body = 'Seeded message notification' where id = ?", SeedIds.notification(0));
        jdbc.update("insert into property_amenities (property_id, amenity_id) values (?, ?)",
                property, SeedCatalogue.amenity(8));
        jdbc.update("""
                insert into messages (id, conversation_id, sender_id, message_type, content, idempotency_key, sent_at)
                values (?, ?, ?, 'TEXT', 'My private scheduling note', ?, now())
                """, manualMessage, conversation, buyer, UUID.randomUUID());
        jdbc.update("""
                insert into notifications (id, recipient_id, type, title, body, resource_type, resource_id, is_read, created_at, event_key)
                values (?, ?, 'NEW_MESSAGE', 'Manual event', 'My private notification', 'CONVERSATION', ?, false, now(), ?)
                """, manualNotification, buyer, conversation, "test:manual:" + manualNotification);
        Map<String, Object> messageIdentity = jdbc.queryForMap("""
                select conversation_id, sender_id, idempotency_key, sent_at from messages where id = ?
                """, SeedIds.message(0));

        SeedSummary preview = seeder.run(options(SeedMode.DEMO, true, false, null), true);
        assertThat(preview.propertiesReused()).isEqualTo(40);
        assertThat(preview.warnings()).anyMatch(warning -> warning.equals("properties: 1 would change"));
        assertThat(count("select count(*) from properties where id = ? and title like 'Seed Apartment%'", property))
                .isEqualTo(1);

        SeedOptions refresh = new SeedOptions(SeedMode.DEMO, false, 40, 8, 6, 3, 25, 15,
                false, true, catalog(), null, null, null, null);
        SeedSummary applied = seeder.run(refresh, true);
        assertThat(applied.propertiesCreated()).isZero();
        assertThat(applied.imagesUploaded()).isZero();
        assertThat(storage.uploads()).hasSize(139);
        assertThat(count("select count(*) from users where id = ? and first_name = 'Aarav' and password_hash = ?",
                buyer, hash)).isEqualTo(1);
        assertThat(count("select count(*) from inquiries where id = ? and subject like '%Powai%'", SeedIds.inquiry(0)))
                .isEqualTo(1);
        assertThat(count("select count(*) from messages where id = ? and content like '%Powai%'", SeedIds.message(0)))
                .isEqualTo(1);
        assertThat(count("select count(*) from notifications where id = ? and body like '%Lakeview%'", SeedIds.notification(0)))
                .isEqualTo(1);
        assertThat(count("select count(*) from messages where id = ? and content = 'My private scheduling note'",
                manualMessage)).isEqualTo(1);
        assertThat(count("select count(*) from notifications where id = ? and body = 'My private notification'",
                manualNotification)).isEqualTo(1);
        assertThat(count("select count(*) from property_amenities where property_id = ? and amenity_id = ?",
                property, SeedCatalogue.amenity(8))).isEqualTo(1);
        assertThat(jdbc.queryForMap("""
                select image_url, storage_public_id, property_id, sort_order, is_primary
                from property_images where id = ?
                """, seedImage)).isEqualTo(originalAsset);
        assertThat(jdbc.queryForMap("""
                select conversation_id, sender_id, idempotency_key, sent_at from messages where id = ?
                """, SeedIds.message(0))).isEqualTo(messageIdentity);
        assertThat(seeder.run(refresh, true).warnings()).contains("No seeded content changes found in the selected scope.");
    }

    @Test
    void existingAdminWithoutOwnerGrantIsRejectedInsteadOfSilentlyGranted() {
        UUID adminId = SeedIds.account("admin");
        UUID adminRole = jdbc.queryForObject(
                "select id from roles where name = 'ADMIN'", UUID.class);
        jdbc.update("""
                insert into users
                    (id, role_id, first_name, last_name, email, password_hash,
                     account_status, created_at, updated_at)
                values (?, ?, 'Existing', 'Admin', 'seed.admin@estatevista.local',
                        'unusable', 'ACTIVE', now(), now())
                """, adminId, adminRole);

        assertThat(count("""
                select count(*) from owner_authorizations
                where user_id = ? and revoked_at is null
                """, adminId)).isZero();
        assertThatThrownBy(() -> seeder.run(options(SeedMode.DEMO, false, false, null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("without an active owner grant");
        assertThat(count("""
                select count(*) from owner_authorizations
                where user_id = ? and revoked_at is null
                """, adminId)).isZero();
    }

    @Test
    void failedImageUploadDeletesEarlierUploadsFromThatAttempt() throws IOException {
        createImages(imageRoot);
        storage.reset();
        storage.failAfter(5);

        assertThatThrownBy(() -> seeder.run(new SeedOptions(
                SeedMode.DEMO, false, 40, 8, 6, 3, 25, 15,
                true, true, catalog(),
                "test-admin-password", "test-agent-password", "test-buyer-password",
                imageRoot)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("simulated image upload failure");

        assertThat(storage.uploads()).isEmpty();
    }

    @Test
    void dryRunAndGuardsWriteNothing() {
        SeedSummary dryRun = seeder.run(options(SeedMode.DEMO, true, false, null));
        assertThat(dryRun.dryRun()).isTrue();
        assertThat(dryRun.propertiesCreated()).isEqualTo(40);
        assertThat(dryRun.accountsCreated()).isEqualTo(3);
        assertThat(countSeedProperties(40)).isZero();
        assertThat(countSeedAccounts()).isZero();

        SeedSummary blockedDryRun = seeder.run(new SeedOptions(
                SeedMode.DEMO, true, 40, 8, 6, 3, 25, 15,
                true, true, null, null, null, null, imageRoot));
        assertThat(blockedDryRun.hasBlockers()).isTrue();
        assertThat(countSeedProperties(40)).isZero();

        assertThatThrownBy(() -> seeder.run(new SeedOptions(
                SeedMode.DEMO, false, 40, 8, 6, 3, 25, 15,
                false, true, "not_the_catalog",
                "test-admin-password", "test-agent-password", "test-buyer-password",
                null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("does not match");
        assertThat(countSeedProperties(40)).isZero();

        assertThatThrownBy(() -> seeder.run(new SeedOptions(
                SeedMode.DEMO, false, 40, 8, 6, 3, 25, 15,
                true, true, catalog(),
                "test-admin-password", "test-agent-password", "test-buyer-password",
                imageRoot)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Missing licensed seed image directories");
        assertThat(countSeedProperties(40)).isZero();
    }

    private SeedOptions options(
            SeedMode mode, boolean dryRun, boolean images, Path imageDirectory) {
        return new SeedOptions(
                mode,
                dryRun,
                mode.defaultPropertyCount(),
                mode.favoriteCount(),
                mode.inquiryCount(),
                mode.conversationCount(),
                mode.messageCount(),
                mode.notificationCount(),
                images,
                true,
                dryRun ? null : catalog(),
                dryRun ? null : "test-admin-password",
                dryRun ? null : "test-agent-password",
                dryRun ? null : "test-buyer-password",
                imageDirectory);
    }

    private String catalog() {
        return jdbc.queryForObject("select current_database()", String.class);
    }

    private UUID insertMarkerUser() {
        UUID marker = UUID.randomUUID();
        UUID roleId = jdbc.queryForObject(
                "select id from roles where name = 'BUYER'", UUID.class);
        jdbc.update("""
                insert into users
                    (id, role_id, first_name, last_name, email, password_hash,
                     account_status, created_at, updated_at)
                values (?, ?, 'Marker', 'User', ?, 'unusable', 'ACTIVE', now(), now())
                """,
                marker, roleId, "marker-" + marker + "@example.invalid");
        return marker;
    }

    private UUID insertMarkerProperty(UUID ownerId) {
        UUID marker = UUID.randomUUID();
        UUID categoryId = jdbc.queryForObject(
                "select id from property_categories where name = 'RESIDENTIAL'", UUID.class);
        UUID subtypeId = jdbc.queryForObject(
                "select id from property_subtypes where category_id = ? and name = 'Apartment'",
                UUID.class, categoryId);
        jdbc.update("""
                insert into properties
                    (id, title, slug, description, category_id, subtype_id, listing_type,
                     price, currency_code, city, state, country, status,
                     primary_agent_id, created_by, created_at, updated_at)
                values
                    (?, 'Unrelated Marker Property', ?, 'Must not be touched by the seeder.',
                     ?, ?, 'SALE', 123456.00, 'INR', 'Marker City', 'Marker State', 'India',
                     'DRAFT', ?, ?, now(), now())
                """,
                marker,
                "unrelated-marker-" + marker,
                categoryId,
                subtypeId,
                ownerId,
                ownerId);
        return marker;
    }

    private UUID insertMarkerFavorite(UUID buyerId, UUID propertyId) {
        UUID marker = UUID.randomUUID();
        jdbc.update("""
                insert into favorites (id, buyer_id, property_id, created_at)
                values (?, ?, ?, now())
                """, marker, buyerId, propertyId);
        return marker;
    }

    private long countSeedProperties(int expectedMaximum) {
        return countSeedRows("""
                select count(*) from properties where id in (:ids)
                """, propertyIds(expectedMaximum));
    }

    private long countSeedPropertiesByStatus(String status) {
        return countSeedRows("""
                select count(*) from properties
                where id in (:ids) and status = :status
                """, propertyIds(100), Map.of("status", status));
    }

    private long countSeedRows(String sql) {
        return countSeedRows(sql, propertyIds(100));
    }

    private long countSeedRows(String sql, List<UUID> ids) {
        return countSeedRows(sql, ids, Map.of());
    }

    private long countSeedRows(String sql, List<UUID> ids, Map<String, ?> extra) {
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("ids", ids);
        extra.forEach(parameters::addValue);
        Long value = namedJdbc.queryForObject(sql, parameters, Long.class);
        return value == null ? 0 : value;
    }

    private static List<UUID> propertyIds(int count) {
        List<UUID> ids = new ArrayList<>(count);
        IntStream.range(0, count).forEach(index -> ids.add(SeedIds.property(index)));
        return ids;
    }

    private long countSeedAccounts() {
        Long value = jdbc.queryForObject("""
                select count(*) from users
                where lower(email) in (
                    'seed.admin@estatevista.local',
                    'seed.agent@estatevista.local',
                    'seed.buyer@estatevista.local')
                """, Long.class);
        return value == null ? 0 : value;
    }

    private long countSeedAgentProfiles() {
        Long value = jdbc.queryForObject("""
                select count(*) from agent_profiles
                where user_id = ?
                """, Long.class, SeedIds.account("agent"));
        return value == null ? 0 : value;
    }

    private long countSeedOwnerGrants() {
        Long value = jdbc.queryForObject("""
                select count(*) from owner_authorizations
                where user_id = ? and revoked_at is null
                """, Long.class, SeedIds.account("admin"));
        return value == null ? 0 : value;
    }

    private long count(String sql, Object... arguments) {
        Long value = jdbc.queryForObject(sql, Long.class, arguments);
        return value == null ? 0 : value;
    }

    private void createImages(Path root) throws IOException {
        createImages(root, 5);
    }

    private void createImages(Path root, int size) throws IOException {
        List<String> subtypes = List.of(
                "Apartment", "Villa", "Independent House", "Penthouse",
                "Office Space", "Retail Shop", "Showroom", "Warehouse", "Commercial Plot");
        for (String subtype : subtypes) {
            Path directory = Files.createDirectories(root.resolve(subtype));
            for (int index = 0; index < size; index++) {
                BufferedImage image = new BufferedImage(
                        320, 240, BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics = image.createGraphics();
                graphics.setColor(new Color(30 + index * 20, 90, 140));
                graphics.fillRect(0, 0, 320, 240);
                graphics.dispose();
                ImageIO.write(image, "png",
                        directory.resolve("image-" + index + ".png").toFile());
            }
        }
    }

    @TestConfiguration
    static class FakeStorageConfiguration {

        @Bean
        FakeImageStorage fakeImageStorage() {
            return new FakeImageStorage();
        }
    }

    static final class FakeImageStorage implements ImageStorage {

        private final List<StoredImage> uploads = new ArrayList<>();
        private String prefix;
        private int uploadCalls;
        private int failAfter = Integer.MAX_VALUE;

        @Override
        public StoredImage upload(
                UUID propertyId, String storagePublicId, SanitizedImage image) {
            uploadCalls++;
            if (uploadCalls > failAfter) {
                throw new IllegalStateException("simulated image upload failure");
            }
            StoredImage stored = new StoredImage(
                    "test", prefix == null ? storagePublicId : prefix + "/" + propertyId + "/" + storagePublicId,
                    "https://images.example.invalid/" + storagePublicId);
            uploads.add(stored);
            return stored;
        }

        @Override
        public void delete(String storageProvider, String storagePublicId) {
            uploads.removeIf(image -> image.storagePublicId().equals(storagePublicId));
        }

        List<StoredImage> uploads() {
            return uploads;
        }

        void reset() {
            prefix = null;
            uploads.clear();
            uploadCalls = 0;
            failAfter = Integer.MAX_VALUE;
        }

        void failAfter(int successfulUploads) {
            failAfter = successfulUploads;
        }
    }
}
