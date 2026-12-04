package com.estatevista.seeding;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import javax.sql.DataSource;

import com.estatevista.admin.service.OwnerAuthorizationService;
import com.estatevista.notification.event.NotificationContract;
import com.estatevista.property.image.StoredImage;
import com.estatevista.user.entity.User;
import com.estatevista.user.repository.UserRepository;

import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Idempotent data seeder shared by the demo and full commands.
 *
 * <p>Writes use explicit stable UUIDs and {@code ON CONFLICT DO NOTHING}, so a
 * rerun resolves existing rows instead of duplicating them. Business invariants
 * are checked before a property is published, and no schema object, Flyway
 * history row, unrelated account, or unrelated business row is modified.</p>
 */
@Service
public class DataSeedService {

    static final String ADMIN_EMAIL = "seed.admin@estatevista.local";
    static final String AGENT_EMAIL = "seed.agent@estatevista.local";
    static final String BUYER_EMAIL = "seed.buyer@estatevista.local";

    private static final String[] INQUIRY_STATUSES =
            {"NEW", "IN_PROGRESS", "RESOLVED", "CLOSED"};
    private static final String[] FURNISHING_STATUSES =
            {"UNFURNISHED", "SEMI_FURNISHED", "FURNISHED"};

    private final NamedParameterJdbcTemplate jdbc;
    private final DataSource dataSource;
    private final Environment environment;
    private final SeedSchemaValidator schemaValidator;
    private final SeedImageWriter imageWriter;
    private final PasswordEncoder passwordEncoder;
    private final OwnerAuthorizationService ownerAuthorizationService;
    private final UserRepository userRepository;

    public DataSeedService(
            NamedParameterJdbcTemplate jdbc,
            DataSource dataSource,
            Environment environment,
            SeedSchemaValidator schemaValidator,
            SeedImageWriter imageWriter,
            PasswordEncoder passwordEncoder,
            OwnerAuthorizationService ownerAuthorizationService,
            UserRepository userRepository) {
        this.jdbc = jdbc;
        this.dataSource = dataSource;
        this.environment = environment;
        this.schemaValidator = schemaValidator;
        this.imageWriter = imageWriter;
        this.passwordEncoder = passwordEncoder;
        this.ownerAuthorizationService = ownerAuthorizationService;
        this.userRepository = userRepository;
    }

    @Transactional
    public SeedSummary run(SeedOptions options) {
        long started = System.currentTimeMillis();
        String catalog = currentCatalog();
        options.validate(environment, catalog);
        schemaValidator.validate();

        SeedPlan plan = SeedPlan.of(options.mode(), options.propertyCount());
        return options.dryRun()
                ? dryRun(options, plan, catalog, started)
                : apply(options, plan, catalog, started);
    }

    private SeedSummary apply(
            SeedOptions options, SeedPlan plan, String catalog, long started) {
        RunState state = new RunState();
        if (options.images()) {
            if (!imageWriter.storageAvailable()) {
                throw new IllegalStateException(
                        "Image seeding was requested but no ImageStorage adapter is configured. "
                                + "Set CLOUDINARY_ENABLED=true with credentials or omit --images.");
            }
            List<String> missing = missingImageDirectories(options, plan);
            if (!missing.isEmpty()) {
                throw new IllegalStateException(
                        "Missing licensed seed image directories (at least 3 files each) for: "
                                + missing + ". Expected SEED_IMAGE_DIR/<subtype> or "
                                + "SEED_IMAGE_DIR/<category>/<subtype>.");
            }
        } else {
            state.warnings.add(
                    "Image seeding is disabled. Properties that target publication remain DRAFT, "
                            + "so the published target cannot be met. Enable --images with licensed "
                            + "files and a configured ImageStorage to publish properties.");
        }

        SeedAccounts accounts = seedAccounts(options, state);
        References references = loadReferences();
        Map<Integer, PropertyRow> properties = new LinkedHashMap<>();
        List<StoredImage> uploaded = new ArrayList<>();
        try {
            for (PropertySpec spec : plan.properties()) {
                properties.put(spec.index(), seedProperty(
                        spec, options, accounts, references, state, uploaded));
            }

            List<PropertyRow> published = properties.values().stream()
                    .filter(property -> "PUBLISHED".equals(property.status()))
                    .toList();
            state.publishedActual = published.size();
            state.draftsActual = properties.size() - published.size();

            if (options.interactions()) {
                if (published.isEmpty()) {
                    state.warnings.add(
                            "Interactions skipped because no plan property is PUBLISHED. "
                                    + "Image seeding is required before favorites, inquiries, "
                                    + "conversations, messages, or notifications can be seeded.");
                } else {
                    seedFavorites(options, published, accounts, state);
                    seedInquiries(options, published, accounts, state);
                    List<ConversationRow> conversations =
                            seedConversations(options, published, accounts, state);
                    seedMessages(options, conversations, accounts, state);
                    seedNotifications(options, conversations, accounts, state);
                }
            } else {
                state.warnings.add("Interactions disabled by --no-interactions.");
            }
        } catch (RuntimeException exception) {
            // The database transaction rolls back, but an external object store
            // does not. Delete every asset uploaded during this attempt.
            imageWriter.cleanup(uploaded);
            throw exception;
        }

        return summary(options, plan, catalog, state, started);
    }

    private SeedSummary dryRun(
            SeedOptions options, SeedPlan plan, String catalog, long started) {
        RunState state = new RunState();
        state.warnings.add("Dry run: counts are projected; no rows were written.");

        boolean imageReady = false;
        if (options.images()) {
            if (!imageWriter.storageAvailable()) {
                state.blockers.add(
                        "No ImageStorage adapter is configured; publication cannot be simulated.");
            } else {
                List<String> missing = missingImageDirectories(options, plan);
                if (!missing.isEmpty()) {
                    state.blockers.add(
                            "Missing licensed seed image directories (at least 3 files each) for: "
                                    + missing);
                } else {
                    imageReady = true;
                }
            }
        } else {
            state.warnings.add(
                    "Image seeding is disabled. A real run would leave every property DRAFT, "
                            + "so the published target cannot be met.");
        }

        List<UUID> accountIds = List.of(
                SeedIds.account("admin"),
                SeedIds.account("agent"),
                SeedIds.account("buyer"));
        long existingAccounts = countByIds("users", accountIds);
        state.accountsReused = (int) existingAccounts;
        state.accountsCreated = 3 - state.accountsReused;

        List<UUID> propertyIds = plan.properties().stream()
                .map(spec -> SeedIds.property(spec.index()))
                .toList();
        long existingProperties = countByIds("properties", propertyIds);
        state.propertiesReused = (int) existingProperties;
        state.propertiesCreated = plan.properties().size() - state.propertiesReused;
        state.publishedActual = imageReady ? plan.publishedTarget() : 0;
        state.draftsActual = plan.properties().size() - state.publishedActual;

        if (imageReady && options.interactions()) {
            state.favoritesCreated = options.favoriteCount();
            state.inquiriesCreated = options.inquiryCount();
            int conversations = SeedPlan.maxConversations(
                    options.conversationCount(), plan.publishedTarget());
            state.conversationsCreated = conversations;
            state.messagesCreated = conversations == 0 ? 0 : options.messageCount();
            state.notificationsCreated = conversations == 0 ? 0 : options.notificationCount();
        }

        return summary(options, plan, catalog, state, started);
    }

    private SeedAccounts seedAccounts(SeedOptions options, RunState state) {
        UUID adminRole = roleId("ADMIN");
        UUID agentRole = roleId("AGENT");
        UUID buyerRole = roleId("BUYER");

        AccountRow admin = ensureAccount(
                SeedIds.account("admin"), ADMIN_EMAIL, "Seed", "Administrator",
                adminRole, options.adminPassword(), state);
        AccountRow agent = ensureAccount(
                SeedIds.account("agent"), AGENT_EMAIL, "Seed", "Agent",
                agentRole, options.agentPassword(), state);
        AccountRow buyer = ensureAccount(
                SeedIds.account("buyer"), BUYER_EMAIL, "Seed", "Buyer",
                buyerRole, options.buyerPassword(), state);

        ensureAgentProfile(agent.id());
        ensureOwner(admin);

        return new SeedAccounts(admin.id(), agent.id(), buyer.id());
    }

    private UUID roleId(String name) {
        List<UUID> ids = jdbc.queryForList(
                "select id from roles where name = :name",
                Map.of("name", name),
                UUID.class);
        if (ids.size() != 1) {
            throw new IllegalStateException("Required role is not present exactly once: " + name);
        }
        return ids.get(0);
    }

    private AccountRow ensureAccount(
            UUID id,
            String email,
            String firstName,
            String lastName,
            UUID roleId,
            String password,
            RunState state) {
        List<Map<String, Object>> byId = jdbc.queryForList(
                "select id, email, role_id, account_status from users where id = :id",
                Map.of("id", id));
        List<Map<String, Object>> byEmail = jdbc.queryForList(
                "select id, email, role_id, account_status from users "
                        + "where lower(email) = lower(:email)",
                Map.of("email", email));

        if (!byEmail.isEmpty() && !byEmail.get(0).get("id").equals(id)) {
            throw new IllegalStateException(
                    "Seed email is already owned by a different account: " + email);
        }
        if (!byId.isEmpty()) {
            Map<String, Object> row = byId.get(0);
            if (!email.equalsIgnoreCase((String) row.get("email"))) {
                throw new IllegalStateException(
                        "Seed account ID is already used by a different email: " + id);
            }
            if (!roleId.equals(row.get("role_id"))) {
                throw new IllegalStateException(
                        "Seed account has a different role than expected: " + email);
            }
            if (!"ACTIVE".equals(row.get("account_status"))) {
                throw new IllegalStateException(
                        "Seed account is not ACTIVE: " + email);
            }
            state.accountsReused++;
            return new AccountRow(id, false);
        }
        if (password == null || password.isBlank()) {
            throw new IllegalStateException(
                    "A password is required to create the seeded account: " + email);
        }

        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                insert into users
                    (id, role_id, first_name, last_name, email, password_hash, phone,
                     account_status, email_verified_at, last_login_at, created_at, updated_at)
                values
                    (:id, :roleId, :firstName, :lastName, :email, :passwordHash, null,
                     'ACTIVE', :now, null, :now, :now)
                """,
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("roleId", roleId)
                        .addValue("firstName", firstName)
                        .addValue("lastName", lastName)
                        .addValue("email", email)
                        .addValue("passwordHash", passwordEncoder.encode(password))
                        .addValue("now", now));
        state.accountsCreated++;
        return new AccountRow(id, true);
    }

    private void ensureAgentProfile(UUID agentId) {
        Long count = jdbc.queryForObject(
                "select count(*) from agent_profiles where user_id = :userId",
                Map.of("userId", agentId),
                Long.class);
        if (count != null && count > 0) {
            return;
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                insert into agent_profiles
                    (id, user_id, agency_name, license_number, bio, profile_image_url,
                     created_at, updated_at)
                values
                    (:id, :userId, :agency, :license, :bio, null, :now, :now)
                on conflict do nothing
                """,
                new MapSqlParameterSource()
                        .addValue("id", SeedIds.agentProfile())
                        .addValue("userId", agentId)
                        .addValue("agency", "EstateVista Seed Realty")
                        .addValue("license", "SEED-AGENT-001")
                        .addValue("bio", "Seeded demonstration agent profile.")
                        .addValue("now", now));
    }

    private void ensureOwner(AccountRow admin) {
        if (ownerAuthorizationService.hasActiveGrant(admin.id())) {
            return;
        }
        if (!admin.created()) {
            throw new IllegalStateException(
                    "The seeded administrator already exists without an active owner grant. "
                            + "Use owner-operator to grant PLATFORM_OWNER explicitly; the seeder "
                            + "does not silently grant owner to an existing account.");
        }
        User user = userRepository.findById(admin.id()).orElseThrow(
                () -> new IllegalStateException("Seeded administrator could not be reloaded"));
        ownerAuthorizationService.grantByOperator(user);
    }

    private References loadReferences() {
        Map<String, UUID> categories = new HashMap<>();
        jdbc.query("select id, name from property_categories",
                (RowCallbackHandler) resultSet -> categories.put(
                        resultSet.getString("name").toUpperCase(Locale.ROOT),
                        resultSet.getObject("id", UUID.class)));

        Map<String, UUID> subtypes = new HashMap<>();
        jdbc.query("""
                select s.id, s.name, c.name as category_name
                from property_subtypes s
                join property_categories c on c.id = s.category_id
                """,
                (RowCallbackHandler) resultSet -> subtypes.put(
                        resultSet.getString("category_name").toUpperCase(Locale.ROOT)
                                + ":" + resultSet.getString("name"),
                        resultSet.getObject("id", UUID.class)));

        Set<UUID> amenities = new HashSet<>(
                jdbc.queryForList("select id from amenities", Map.of(), UUID.class));
        return new References(categories, subtypes, amenities);
    }

    private PropertyRow seedProperty(
            PropertySpec spec,
            SeedOptions options,
            SeedAccounts accounts,
            References references,
            RunState state,
            List<StoredImage> uploaded) {
        UUID id = SeedIds.property(spec.index());
        List<Map<String, Object>> byId = jdbc.queryForList(
                "select id, slug, status from properties where id = :id",
                Map.of("id", id));
        List<Map<String, Object>> bySlug = jdbc.queryForList(
                "select id from properties where slug = :slug",
                Map.of("slug", spec.slug()));

        String status;
        if (!bySlug.isEmpty() && !bySlug.get(0).get("id").equals(id)) {
            throw new IllegalStateException(
                    "Seed property slug is already owned by a different row: " + spec.slug());
        }
        if (!byId.isEmpty()) {
            Map<String, Object> row = byId.get(0);
            String slug = (String) row.get("slug");
            if (slug == null || !slug.startsWith("seed-")) {
                throw new IllegalStateException(
                        "Seed property ID is already used by a non-seed row: " + id);
            }
            status = (String) row.get("status");
            state.propertiesReused++;
        } else {
            Timestamp now = Timestamp.from(Instant.now());
            jdbc.update("""
                    insert into properties
                        (id, title, slug, description, category_id, subtype_id, listing_type,
                         price, currency_code, area_value, area_unit, address_line, locality,
                         city, state, country, postal_code, latitude, longitude, status,
                         primary_agent_id, created_by, updated_by, published_at,
                         created_at, updated_at, archived_at)
                    values
                        (:id, :title, :slug, :description, :categoryId, :subtypeId, :listingType,
                         :price, :currencyCode, :areaValue, :areaUnit, :addressLine, :locality,
                         :city, :state, :country, :postalCode, :latitude, :longitude, 'DRAFT',
                         :agentId, :adminId, :adminId, null, :now, :now, null)
                    """,
                    new MapSqlParameterSource()
                            .addValue("id", id)
                            .addValue("title", spec.title())
                            .addValue("slug", spec.slug())
                            .addValue("description", spec.description())
                            .addValue("categoryId", categoryId(references, spec.category()))
                            .addValue("subtypeId", subtypeId(references, spec))
                            .addValue("listingType", spec.listingType())
                            .addValue("price", spec.price())
                            .addValue("currencyCode", spec.currencyCode())
                            .addValue("areaValue", spec.areaValue())
                            .addValue("areaUnit", spec.areaUnit())
                            .addValue("addressLine", spec.addressLine())
                            .addValue("locality", spec.locality())
                            .addValue("city", spec.city())
                            .addValue("state", spec.state())
                            .addValue("country", spec.country())
                            .addValue("postalCode", spec.postalCode())
                            .addValue("latitude", spec.latitude())
                            .addValue("longitude", spec.longitude())
                            .addValue("agentId", accounts.agentId())
                            .addValue("adminId", accounts.adminId())
                            .addValue("now", now));
            status = "DRAFT";
            state.propertiesCreated++;
        }

        ensureDetails(spec, id);
        ensureAmenities(spec, id, references);

        if (spec.publishTarget()) {
            if ("PUBLISHED".equals(status)) {
                return new PropertyRow(id, "PUBLISHED");
            }
            if (!options.images()) {
                return new PropertyRow(id, "DRAFT");
            }
            long imageCount = count("select count(*) from property_images where property_id = :id",
                    Map.of("id", id));
            if (imageCount == 0) {
                state.imagesUploaded += imageWriter.write(
                        id, spec.title(), spec.index(), spec.category(), spec.subtype(),
                        options.imageDirectory(), uploaded);
            }
            requirePublicationPrerequisites(id, spec, accounts);
            jdbc.update("""
                    update properties
                    set status = 'PUBLISHED', published_at = :publishedAt,
                        updated_by = :adminId, updated_at = :now
                    where id = :id and status <> 'PUBLISHED'
                    """,
                    new MapSqlParameterSource()
                            .addValue("id", id)
                            .addValue("publishedAt", Timestamp.from(
                                    Instant.now().minusSeconds(3600L * (spec.index() + 1))))
                            .addValue("adminId", accounts.adminId())
                            .addValue("now", Timestamp.from(Instant.now())));
            status = "PUBLISHED";
        }
        return new PropertyRow(id, status);
    }

    private void ensureDetails(PropertySpec spec, UUID propertyId) {
        if (SeedPlan.CATEGORY_RESIDENTIAL.equals(spec.category())) {
            jdbc.update("""
                    insert into property_residential_details
                        (property_id, bedrooms, bathrooms, balconies, furnishing_status,
                         floor_number, total_floors, parking_spaces)
                    values
                        (:propertyId, :bedrooms, :bathrooms, :balconies, :furnishing,
                         :floor, :totalFloors, :parking)
                    on conflict (property_id) do nothing
                    """,
                    new MapSqlParameterSource()
                            .addValue("propertyId", propertyId)
                            .addValue("bedrooms", (short) (1 + spec.index() % 4))
                            .addValue("bathrooms", (short) (1 + spec.index() % 3))
                            .addValue("balconies", (short) (spec.index() % 2))
                            .addValue("furnishing",
                                    FURNISHING_STATUSES[spec.index() % FURNISHING_STATUSES.length])
                            .addValue("floor", (short) (spec.index() % 10))
                            .addValue("totalFloors", (short) (5 + spec.index() % 10))
                            .addValue("parking", (short) (1 + spec.index() % 2)));
        } else {
            jdbc.update("""
                    insert into property_commercial_details
                        (property_id, parking_spaces, floor_number, total_floors,
                         washrooms, power_backup, suitable_for)
                    values
                        (:propertyId, :parking, :floor, :totalFloors,
                         :washrooms, :powerBackup, :suitableFor)
                    on conflict (property_id) do nothing
                    """,
                    new MapSqlParameterSource()
                            .addValue("propertyId", propertyId)
                            .addValue("parking", (short) (1 + spec.index() % 3))
                            .addValue("floor", (short) (spec.index() % 10))
                            .addValue("totalFloors", (short) (5 + spec.index() % 10))
                            .addValue("washrooms", (short) (1 + spec.index() % 3))
                            .addValue("powerBackup", spec.index() % 2 == 0)
                            .addValue("suitableFor", "Retail, Office, Storage"));
        }
    }

    private void ensureAmenities(PropertySpec spec, UUID propertyId, References references) {
        for (UUID amenityId : spec.amenityIds()) {
            if (!references.amenities().contains(amenityId)) {
                throw new IllegalStateException(
                        "Seed amenity reference is missing from the database: " + amenityId);
            }
            jdbc.update("""
                    insert into property_amenities (property_id, amenity_id)
                    values (:propertyId, :amenityId)
                    on conflict (property_id, amenity_id) do nothing
                    """,
                    new MapSqlParameterSource()
                            .addValue("propertyId", propertyId)
                            .addValue("amenityId", amenityId));
        }
    }

    private void requirePublicationPrerequisites(
            UUID propertyId, PropertySpec spec, SeedAccounts accounts) {
        List<String> missing = new ArrayList<>();
        if (spec.title() == null || spec.title().isBlank()) {
            missing.add("title");
        }
        if (spec.description() == null || spec.description().isBlank()) {
            missing.add("description");
        }
        if (spec.price() == null || spec.price().signum() <= 0) {
            missing.add("positive price");
        }
        if (spec.currencyCode() == null || !spec.currencyCode().matches("[A-Z]{3}")) {
            missing.add("currency");
        }
        if (spec.city() == null || spec.city().isBlank()
                || spec.state() == null || spec.state().isBlank()
                || spec.country() == null || spec.country().isBlank()) {
            missing.add("location");
        }
        if (spec.latitude() == null || spec.longitude() == null) {
            missing.add("coordinates");
        }
        long primaryImages = count(
                "select count(*) from property_images "
                        + "where property_id = :id and is_primary = true",
                Map.of("id", propertyId));
        if (primaryImages != 1) {
            missing.add("exactly one primary image");
        }
        long detailRows = count("""
                select (select count(*) from property_residential_details
                        where property_id = :id)
                     + (select count(*) from property_commercial_details
                        where property_id = :id)
                """, Map.of("id", propertyId));
        if (detailRows != 1) {
            missing.add("exactly one category detail row");
        }
        Long activeAgent = jdbc.queryForObject("""
                select count(*) from users u
                join roles r on r.id = u.role_id
                where u.id = :agentId and u.account_status = 'ACTIVE' and r.name = 'AGENT'
                """, Map.of("agentId", accounts.agentId()), Long.class);
        if (activeAgent == null || activeAgent != 1) {
            missing.add("active agent assignee");
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException(
                    "Refusing to publish seeded property " + propertyId
                            + " because these prerequisites are missing: " + missing);
        }
    }

    private void seedFavorites(
            SeedOptions options,
            List<PropertyRow> published,
            SeedAccounts accounts,
            RunState state) {
        if (options.favoriteCount() > published.size()) {
            state.warnings.add(
                    "Requested " + options.favoriteCount() + " favorites but only "
                            + published.size() + " published seed properties exist. "
                            + "Duplicate favorites are ignored by the database.");
        }
        Timestamp now = Timestamp.from(Instant.now());
        for (int i = 0; i < options.favoriteCount(); i++) {
            PropertyRow property = published.get(i % published.size());
            int inserted = jdbc.update("""
                    insert into favorites (id, buyer_id, property_id, created_at)
                    values (:id, :buyerId, :propertyId, :now)
                    on conflict do nothing
                    """,
                    new MapSqlParameterSource()
                            .addValue("id", SeedIds.favorite(i))
                            .addValue("buyerId", accounts.buyerId())
                            .addValue("propertyId", property.id())
                            .addValue("now", now));
            state.favoritesCreated += inserted;
        }
    }

    private void seedInquiries(
            SeedOptions options,
            List<PropertyRow> published,
            SeedAccounts accounts,
            RunState state) {
        if (options.inquiryCount() > published.size()) {
            state.warnings.add(
                    "Requested " + options.inquiryCount() + " inquiries but only "
                            + published.size() + " published seed properties exist. "
                            + "The active-inquiry uniqueness rule may suppress duplicates.");
        }
        Timestamp now = Timestamp.from(Instant.now());
        for (int i = 0; i < options.inquiryCount(); i++) {
            PropertyRow property = published.get(i % published.size());
            String status = INQUIRY_STATUSES[i % INQUIRY_STATUSES.length];
            Timestamp resolvedAt = "RESOLVED".equals(status) || "CLOSED".equals(status)
                    ? Timestamp.from(Instant.now().minusSeconds(3600L * (i + 1)))
                    : null;
            int inserted = jdbc.update("""
                    insert into inquiries
                        (id, buyer_id, property_id, assigned_agent_id, subject, message,
                         status, created_at, updated_at, resolved_at)
                    values
                        (:id, :buyerId, :propertyId, :agentId, :subject, :message,
                         :status, :now, :now, :resolvedAt)
                    on conflict do nothing
                    """,
                    new MapSqlParameterSource()
                            .addValue("id", SeedIds.inquiry(i))
                            .addValue("buyerId", accounts.buyerId())
                            .addValue("propertyId", property.id())
                            .addValue("agentId", accounts.agentId())
                            .addValue("subject", "Seeded inquiry #" + (i + 1))
                            .addValue("message",
                                    "Seeded inquiry used to exercise buyer and agent views.")
                            .addValue("status", status)
                            .addValue("now", now)
                            .addValue("resolvedAt", resolvedAt));
            state.inquiriesCreated += inserted;
        }
    }

    private List<ConversationRow> seedConversations(
            SeedOptions options,
            List<PropertyRow> published,
            SeedAccounts accounts,
            RunState state) {
        int cap = SeedPlan.maxConversations(options.conversationCount(), published.size());
        List<ConversationRow> conversations = new ArrayList<>();
        Timestamp now = Timestamp.from(Instant.now());

        for (int i = 0; i < cap; i++) {
            PropertyRow property = published.get(i);
            List<Map<String, Object>> existing = jdbc.queryForList("""
                    select id, status from conversations
                    where buyer_id = :buyerId and property_id = :propertyId
                    """,
                    new MapSqlParameterSource()
                            .addValue("buyerId", accounts.buyerId())
                            .addValue("propertyId", property.id()));
            UUID conversationId;
            if (!existing.isEmpty()) {
                if (!"ACTIVE".equals(existing.get(0).get("status"))) {
                    throw new IllegalStateException(
                            "Seed conversation " + existing.get(0).get("id")
                                    + " is not ACTIVE; the seeder refuses to append seed messages "
                                    + "to a conversation that was closed or changed.");
                }
                conversationId = (UUID) existing.get(0).get("id");
            } else {
                conversationId = SeedIds.conversation(i);
                int inserted = jdbc.update("""
                        insert into conversations
                            (id, buyer_id, property_id, assigned_agent_id, status,
                             created_at, updated_at, closed_at)
                        values
                            (:id, :buyerId, :propertyId, :agentId, 'ACTIVE',
                             :now, :now, null)
                        on conflict do nothing
                        """,
                        new MapSqlParameterSource()
                                .addValue("id", conversationId)
                                .addValue("buyerId", accounts.buyerId())
                                .addValue("propertyId", property.id())
                                .addValue("agentId", accounts.agentId())
                                .addValue("now", now));
                state.conversationsCreated += inserted;
                if (inserted == 0) {
                    List<Map<String, Object>> raced = jdbc.queryForList("""
                            select id from conversations
                            where buyer_id = :buyerId and property_id = :propertyId
                            """,
                            new MapSqlParameterSource()
                                    .addValue("buyerId", accounts.buyerId())
                                    .addValue("propertyId", property.id()));
                    if (raced.isEmpty()) {
                        throw new IllegalStateException(
                                "Conversation insert was skipped but no row could be found");
                    }
                    conversationId = (UUID) raced.get(0).get("id");
                }
            }
            ensureReadState(conversationId, accounts.buyerId());
            ensureReadState(conversationId, accounts.agentId());
            conversations.add(new ConversationRow(conversationId, property.id()));
        }

        if (options.conversationCount() > cap) {
            state.warnings.add(
                    "Requested " + options.conversationCount() + " conversations; created/verified "
                            + cap + " because a single seeded buyer can have at most one "
                            + "conversation per property (unique buyer_id/property_id). "
                            + "No extra buyer accounts were added.");
        }
        return conversations;
    }

    private void ensureReadState(UUID conversationId, UUID userId) {
        jdbc.update("""
                insert into conversation_read_states
                    (conversation_id, user_id, last_read_message_id, last_read_at)
                values (:conversationId, :userId, null, null)
                on conflict do nothing
                """,
                new MapSqlParameterSource()
                        .addValue("conversationId", conversationId)
                        .addValue("userId", userId));
    }

    private void seedMessages(
            SeedOptions options,
            List<ConversationRow> conversations,
            SeedAccounts accounts,
            RunState state) {
        if (conversations.isEmpty()) {
            return;
        }
        Instant base = Instant.now().minusSeconds(3600L * 24);
        for (int i = 0; i < options.messageCount(); i++) {
            ConversationRow conversation = conversations.get(i % conversations.size());
            UUID senderId = i % 2 == 0 ? accounts.buyerId() : accounts.agentId();
            int inserted = jdbc.update("""
                    insert into messages
                        (id, conversation_id, sender_id, message_type, content,
                         sent_at, idempotency_key, edited_at, deleted_at)
                    values
                        (:id, :conversationId, :senderId, 'TEXT', :content,
                         :sentAt, :idempotencyKey, null, null)
                    on conflict do nothing
                    """,
                    new MapSqlParameterSource()
                            .addValue("id", SeedIds.message(i))
                            .addValue("conversationId", conversation.id())
                            .addValue("senderId", senderId)
                            .addValue("content", "Seeded conversation message #" + (i + 1) + ".")
                            .addValue("sentAt", Timestamp.from(base.plusSeconds(i * 60L)))
                            .addValue("idempotencyKey", SeedIds.messageKey(i)));
            state.messagesCreated += inserted;
        }
    }

    private void seedNotifications(
            SeedOptions options,
            List<ConversationRow> conversations,
            SeedAccounts accounts,
            RunState state) {
        if (conversations.isEmpty()) {
            return;
        }
        UUID[] recipients = {accounts.buyerId(), accounts.agentId()};
        Instant base = Instant.now().minusSeconds(3600L * 12);
        for (int i = 0; i < options.notificationCount(); i++) {
            ConversationRow conversation = conversations.get(i % conversations.size());
            boolean read = i % 3 != 0;
            Timestamp createdAt = Timestamp.from(base.plusSeconds(i * 60L));
            Timestamp readAt = read
                    ? Timestamp.from(createdAt.toInstant().plusSeconds(60))
                    : null;
            int inserted = jdbc.update("""
                    insert into notifications
                        (id, recipient_id, type, title, body, resource_type, resource_id,
                         is_read, read_at, created_at)
                    values
                        (:id, :recipientId, :type, :title, :body, :resourceType, :resourceId,
                         :isRead, :readAt, :createdAt)
                    on conflict do nothing
                    """,
                    new MapSqlParameterSource()
                            .addValue("id", SeedIds.notification(i))
                            .addValue("recipientId", recipients[i % recipients.length])
                            .addValue("type", NotificationContract.NEW_MESSAGE)
                            .addValue("title", NotificationContract.NEW_MESSAGE_TITLE)
                            .addValue("body", "Seeded message notification for conversation "
                                    + conversation.id() + ".")
                            .addValue("resourceType", NotificationContract.CONVERSATION_RESOURCE)
                            .addValue("resourceId", conversation.id())
                            .addValue("isRead", read)
                            .addValue("readAt", readAt)
                            .addValue("createdAt", createdAt));
            state.notificationsCreated += inserted;
        }
    }

    private List<String> missingImageDirectories(SeedOptions options, SeedPlan plan) {
        List<String> missing = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (PropertySpec spec : plan.properties()) {
            if (!spec.publishTarget()) {
                continue;
            }
            String key = spec.category() + "/" + spec.subtype();
            if (!seen.add(key)) {
                continue;
            }
            if (!imageWriter.hasImages(
                    options.imageDirectory(), spec.category(), spec.subtype())) {
                missing.add(key);
            }
        }
        return missing;
    }

    private long countByIds(String table, List<UUID> ids) {
        if (ids.isEmpty()) {
            return 0;
        }
        Long count = jdbc.queryForObject(
                "select count(*) from " + table + " where id in (:ids)",
                new MapSqlParameterSource().addValue("ids", ids),
                Long.class);
        return count == null ? 0 : count;
    }

    private long count(String sql, Map<String, ?> parameters) {
        Long value = jdbc.queryForObject(sql, parameters, Long.class);
        return value == null ? 0 : value;
    }

    private String currentCatalog() {
        try (Connection connection = dataSource.getConnection()) {
            return connection.getCatalog();
        } catch (SQLException exception) {
            throw new IllegalStateException(
                    "Could not resolve the connected database catalog", exception);
        }
    }

    private SeedSummary summary(
            SeedOptions options,
            SeedPlan plan,
            String catalog,
            RunState state,
            long started) {
        return new SeedSummary(
                options.mode(),
                options.dryRun(),
                catalog,
                plan.requestedCount(),
                plan.publishedTarget(),
                state.propertiesCreated,
                state.propertiesReused,
                state.publishedActual,
                state.draftsActual,
                state.accountsCreated,
                state.accountsReused,
                state.imagesUploaded,
                state.favoritesCreated,
                state.inquiriesCreated,
                state.conversationsCreated,
                state.messagesCreated,
                state.notificationsCreated,
                state.warnings,
                state.blockers,
                System.currentTimeMillis() - started);
    }

    private static UUID categoryId(References references, String category) {
        UUID id = references.categories().get(category);
        if (id == null) {
            throw new IllegalStateException("Missing property category: " + category);
        }
        return id;
    }

    private static UUID subtypeId(References references, PropertySpec spec) {
        UUID id = references.subtypes().get(spec.category() + ":" + spec.subtype());
        if (id == null) {
            throw new IllegalStateException(
                    "Missing property subtype: " + spec.category() + " / " + spec.subtype());
        }
        return id;
    }

    private record SeedAccounts(UUID adminId, UUID agentId, UUID buyerId) {
    }

    private record AccountRow(UUID id, boolean created) {
    }

    private record PropertyRow(UUID id, String status) {
    }

    private record ConversationRow(UUID id, UUID propertyId) {
    }

    private record References(
            Map<String, UUID> categories,
            Map<String, UUID> subtypes,
            Set<UUID> amenities) {
    }

    private static final class RunState {
        private int propertiesCreated;
        private int propertiesReused;
        private int publishedActual;
        private int draftsActual;
        private int accountsCreated;
        private int accountsReused;
        private int imagesUploaded;
        private int favoritesCreated;
        private int inquiriesCreated;
        private int conversationsCreated;
        private int messagesCreated;
        private int notificationsCreated;
        private final List<String> warnings = new ArrayList<>();
        private final List<String> blockers = new ArrayList<>();
    }
}
