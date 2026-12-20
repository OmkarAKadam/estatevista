package com.estatevista.seeding;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;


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

    private final NamedParameterJdbcTemplate jdbc;
    private final Environment environment;
    private final SeedSchemaValidator schemaValidator;
    private final SeedImageWriter imageWriter;
    private final PasswordEncoder passwordEncoder;
    private final OwnerAuthorizationService ownerAuthorizationService;
    private final UserRepository userRepository;

    public DataSeedService(
            NamedParameterJdbcTemplate jdbc,
            Environment environment,
            SeedSchemaValidator schemaValidator,
            SeedImageWriter imageWriter,
            PasswordEncoder passwordEncoder,
            OwnerAuthorizationService ownerAuthorizationService,
            UserRepository userRepository) {
        this.jdbc = jdbc;
        this.environment = environment;
        this.schemaValidator = schemaValidator;
        this.imageWriter = imageWriter;
        this.passwordEncoder = passwordEncoder;
        this.ownerAuthorizationService = ownerAuthorizationService;
        this.userRepository = userRepository;
    }

    @Transactional
    public SeedSummary run(SeedOptions options) {
        return run(options, false);
    }

    @Transactional
    public SeedSummary run(SeedOptions options, boolean refresh) {
        long started = System.currentTimeMillis();
        String catalog = currentCatalog();
        options.validate(environment, catalog, refresh);
        schemaValidator.validate();

        SeedPlan plan = SeedPlan.of(options.mode(), options.propertyCount());
        if (!options.dryRun()) {
            jdbc.query("select pg_advisory_xact_lock(1458931628)", Map.of(),
                    (RowCallbackHandler) ignored -> { });
        }
        if (ShowcaseProvisioning.required(environment, catalog)) {
            ShowcaseProvisioning.prepare(environment, jdbc.getJdbcOperations(), options, refresh,
                    catalog, plan, imageWriter);
        }
        if (refresh) {
            return refresh(options, plan, catalog, started);
        }
        return options.dryRun() ? dryRun(options, plan, catalog, started)
                : apply(options, plan, catalog, started);
    }

    private SeedSummary refresh(SeedOptions options, SeedPlan plan, String catalog, long started) {
        RunState state = new RunState();
        SeedRefreshChanges changes = new SeedRefreshChanges(jdbc, options.dryRun());
        refreshAccount(changes, state, "admin", ADMIN_EMAIL, SeedInteractions.ADMIN_FIRST, SeedInteractions.ADMIN_LAST);
        refreshAccount(changes, state, "agent", AGENT_EMAIL, SeedInteractions.AGENT_FIRST, SeedInteractions.AGENT_LAST);
        refreshAccount(changes, state, "buyer", BUYER_EMAIL, SeedInteractions.BUYER_FIRST, SeedInteractions.BUYER_LAST);
        Map<String, UUID> agentProfile = Map.of("id", SeedIds.agentProfile(), "agent", SeedIds.account("agent"));
        Map<String, String> profileContent = new LinkedHashMap<>();
        profileContent.put("agency_name", SeedInteractions.AGENCY);
        profileContent.put("bio", SeedInteractions.BIO);
        if (count("""
                select count(*) from agent_profiles
                where id = :id and user_id = :agent and license_number = 'SEED-AGENT-001'
                """, agentProfile) > 0) {
            profileContent.put("license_number", "DEMO-ONLY");
        }
        changes.set("agent_profiles", "id = :id and user_id = :agent", agentProfile, profileContent);

        References references = loadReferences();
        Map<UUID, PropertySpec> properties = new LinkedHashMap<>();
        List<String> examples = new ArrayList<>();
        for (PropertySpec spec : plan.properties()) {
            UUID id = SeedIds.property(spec.index());
            List<Map<String, Object>> rows = jdbc.queryForList("""
                    select id, title, slug, status, created_by, category_id, subtype_id
                    from properties where id = :id
                    """ + (options.dryRun() ? "" : " for update"), Map.of("id", id));
            if (rows.isEmpty()) {
                continue;
            }
            Map<String, Object> row = rows.getFirst();
            requireSeedProperty(row, spec, references);
            requireAvailableSlug(id, spec);
            properties.put(id, spec);
            state.propertiesReused++;
            if ("PUBLISHED".equals(row.get("status"))) {
                state.publishedActual++;
            } else if ("DRAFT".equals(row.get("status"))) {
                state.draftsActual++;
            }
            if (changes.set("properties", "id = :id", Map.of("id", id), propertyContent(spec))
                    && examples.size() < 3 && !spec.title().equals(row.get("title"))) {
                examples.add(row.get("title") + " -> " + spec.title());
            }
            changes.set(detailTable(spec.details().bedrooms() != null),
                    "property_id = :id", Map.of("id", id), detailValues(spec));
            if (SeedPlan.legacySlug(spec).equals(row.get("slug"))) {
                // These three join keys were assigned by the original property plan.
                for (int offset : List.of(0, 2, 5)) {
                    UUID amenity = SeedCatalogue.amenity((spec.index() + offset) % 8 + 1);
                    if (!spec.amenityIds().contains(amenity)) {
                        changes.removeAmenity(Map.of("property", id, "amenity", amenity));
                    }
                }
            }
            for (UUID amenity : spec.amenityIds()) {
                if (!references.amenities().contains(amenity)) {
                    throw new IllegalStateException("Seed amenity reference is missing: " + amenity);
                }
                changes.addAmenity(Map.of("property", id, "amenity", amenity));
            }
            for (int i = 0; i < SeedImageWriter.MAX_IMAGES_PER_PROPERTY; i++) {
                changes.set("property_images", "id = :id and property_id = :property",
                        Map.of("id", SeedIds.propertyImageRow(id, i), "property", id),
                        Map.of("alt_text", SeedImageWriter.altText(spec.title(), i)));
            }
        }
        if (options.interactions() && !properties.isEmpty()) {
            refreshInteractions(options, changes, properties);
        }
        state.warnings.add("Content refresh for existing rows only.");
        state.warnings.addAll(changes.report());
        state.warnings.addAll(examples);
        return summary(options, plan, catalog, state, started);
    }

    private void refreshAccount(SeedRefreshChanges changes, RunState state,
            String role, String email, String first, String last) {
        UUID id = SeedIds.account(role);
        List<Map<String, Object>> rows = jdbc.queryForList("""
                select u.email, r.name from users u join roles r on r.id = u.role_id where u.id = :id
                """, Map.of("id", id));
        if (rows.isEmpty()) {
            if (count("select count(*) from users where lower(email) = :email", Map.of("email", email)) > 0) {
                throw new IllegalStateException("Cannot verify seeded account ID for " + email);
            }
            return;
        }
        Map<String, Object> row = rows.getFirst();
        String expectedRole = role.toUpperCase(Locale.ROOT);
        if (!email.equalsIgnoreCase((String) row.get("email")) || !expectedRole.equals(row.get("name"))) {
            throw new IllegalStateException("Cannot verify seeded account identity for " + id);
        }
        state.accountsReused++;
        changes.set("users", "id = :id and lower(email) = :email and role_id = :role",
                Map.of("id", id, "email", email, "role", roleId(expectedRole)),
                Map.of("first_name", first, "last_name", last));
    }

    private static Map<String, Object> propertyContent(PropertySpec spec) {
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("title", spec.title());
        content.put("slug", spec.slug());
        content.put("description", spec.description());
        content.put("listing_type", spec.listingType());
        content.put("price", spec.price());
        content.put("currency_code", spec.currencyCode());
        content.put("area_value", spec.areaValue());
        content.put("area_unit", spec.areaUnit());
        content.put("address_line", spec.addressLine());
        content.put("locality", spec.locality());
        content.put("city", spec.city());
        content.put("state", spec.state());
        content.put("country", spec.country());
        content.put("postal_code", spec.postalCode());
        content.put("latitude", spec.latitude());
        content.put("longitude", spec.longitude());
        return content;
    }

    private static void requireSeedProperty(Map<String, Object> row, PropertySpec spec, References references) {
        if (!SeedIds.account("admin").equals(row.get("created_by"))
                || !categoryId(references, spec.category()).equals(row.get("category_id"))
                || !subtypeId(references, spec).equals(row.get("subtype_id"))) {
            throw new IllegalStateException("Cannot verify seeded property creator and subtype for " + row.get("id"));
        }
    }

    private void refreshInteractions(SeedOptions options, SeedRefreshChanges changes, Map<UUID, PropertySpec> properties) {
        UUID buyer = SeedIds.account("buyer");
        UUID agent = SeedIds.account("agent");
        Map<String, Object> scope = Map.of("buyer", buyer, "agent", agent, "properties", properties.keySet());
        Map<UUID, Integer> inquiryIds = seedIndexes(options.inquiryCount(), SeedIds::inquiry);
        jdbc.query("""
                select id, property_id from inquiries
                where buyer_id = :buyer and property_id in (:properties)
                """, scope, (RowCallbackHandler) row -> {
                    UUID id = row.getObject("id", UUID.class);
                    Integer index = inquiryIds.get(id);
                    if (index != null) {
                        UUID property = row.getObject("property_id", UUID.class);
                        SeedInteractions.Note note = SeedInteractions.inquiry(properties.get(property), index);
                        changes.set("inquiries", "id = :id and buyer_id = :buyer and property_id = :property",
                                Map.of("id", id, "buyer", buyer, "property", property),
                                Map.of("subject", note.title(), "message", note.body()));
                    }
                });

        Map<UUID, Integer> messageIds = seedIndexes(options.messageCount(), SeedIds::message);
        Map<UUID, ThreadTurns> turnsByConversation = new HashMap<>();
        Map<UUID, Map<UUID, Instant>> firstMessage = new HashMap<>();
        jdbc.query("""
                select m.id, m.conversation_id, m.sender_id, m.idempotency_key, m.sent_at,
                       m.edited_at, m.deleted_at, c.property_id
                from messages m join conversations c on c.id = m.conversation_id
                where c.buyer_id = :buyer and c.property_id in (:properties)
                  and m.sender_id in (:buyer, :agent) and m.message_type = 'TEXT'
                order by m.sent_at, m.id
                """, scope, (RowCallbackHandler) row -> {
                    UUID id = row.getObject("id", UUID.class);
                    Integer index = messageIds.get(id);
                    if (index == null) {
                        return;
                    }
                    UUID key = SeedIds.messageKey(index);
                    if (!key.equals(row.getObject("idempotency_key", UUID.class))) {
                        throw new IllegalStateException("Cannot verify seeded message idempotency key for " + id);
                    }
                    UUID conversation = row.getObject("conversation_id", UUID.class);
                    UUID sender = row.getObject("sender_id", UUID.class);
                    ThreadTurns turns = turnsByConversation.computeIfAbsent(conversation, ignored -> new ThreadTurns());
                    boolean fromBuyer = buyer.equals(sender);
                    PropertySpec spec = properties.get(row.getObject("property_id", UUID.class));
                    String content = turns.nextMessage(spec, fromBuyer);
                    turns.record(fromBuyer);
                    if (row.getTimestamp("deleted_at") != null) {
                        return;
                    }
                    firstMessage.computeIfAbsent(conversation, ignored -> new HashMap<>())
                            .putIfAbsent(sender, row.getTimestamp("sent_at").toInstant());
                    if (row.getTimestamp("edited_at") == null) {
                        changes.set("messages", """
                                id = :id and idempotency_key = :key and conversation_id = :conversation
                                and sender_id = :sender and edited_at is null and deleted_at is null
                                """, Map.of("id", id, "key", key, "conversation", conversation, "sender", sender),
                                Map.of("content", content));
                    }
                });

        Set<UUID> notificationIds = seedIndexes(options.notificationCount(), SeedIds::notification).keySet();
        jdbc.query("""
                select n.id, n.resource_id, n.recipient_id, n.created_at, c.property_id
                from notifications n join conversations c on c.id = n.resource_id
                where n.resource_type = 'CONVERSATION' and n.type = 'NEW_MESSAGE'
                  and n.recipient_id in (:buyer, :agent) and c.buyer_id = :buyer
                  and c.property_id in (:properties)
                """, scope, (RowCallbackHandler) row -> {
                    UUID id = row.getObject("id", UUID.class);
                    if (!notificationIds.contains(id)) {
                        return;
                    }
                    UUID recipient = row.getObject("recipient_id", UUID.class);
                    UUID conversation = row.getObject("resource_id", UUID.class);
                    boolean toBuyer = buyer.equals(recipient);
                    PropertySpec spec = properties.get(row.getObject("property_id", UUID.class));
                    Instant messageAt = firstMessage.getOrDefault(conversation, Map.of()).get(toBuyer ? agent : buyer);
                    SeedInteractions.Note note = messageAt != null
                            && !messageAt.isAfter(row.getTimestamp("created_at").toInstant())
                            ? SeedInteractions.notification(spec, toBuyer)
                            : new SeedInteractions.Note("Property conversation", "Conversation about " + spec.title() + ".");
                    changes.set("notifications", "id = :id and recipient_id = :recipient and resource_id = :conversation",
                            Map.of("id", id, "recipient", recipient, "conversation", conversation),
                            Map.of("title", note.title(), "body", note.body()));
                });
    }

    private static Map<UUID, Integer> seedIndexes(int count, java.util.function.IntFunction<UUID> identity) {
        Map<UUID, Integer> indexes = new HashMap<>();
        for (int i = 0; i < count; i++) {
            indexes.put(identity.apply(i), i);
        }
        return indexes;
    }

    private SeedSummary apply(
            SeedOptions options, SeedPlan plan, String catalog, long started) {
        RunState state = new RunState();
        if (options.images()) {
            List<PropertySpec> uploads = pendingImageUploads(plan);
            if (!uploads.isEmpty() && !imageWriter.storageAvailable()) {
                throw new IllegalStateException(
                        "Image uploads are required but no ImageStorage adapter is configured.");
            }
            List<String> missing = missingImageDirectories(options, uploads);
            if (!missing.isEmpty()) {
                throw new IllegalStateException(
                        "Missing licensed seed image directories (at least 3 files each) for: "
                                + missing + ". Expected SEED_IMAGE_DIR/<subtype> or "
                                + "SEED_IMAGE_DIR/<category>/<subtype>.");
            }
        } else {
            state.warnings.add(
                    "Image seeding is disabled. New properties remain DRAFT until publication with --images.");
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
            state.draftsActual = (int) properties.values().stream()
                    .filter(row -> "DRAFT".equals(row.status())).count();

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
                    seedMessagesAndNotifications(options, conversations, accounts, state);
                    seedBusinessWorkflows(published, accounts);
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

        boolean imageReady = options.images();
        if (options.images()) {
            List<PropertySpec> uploads = pendingImageUploads(plan);
            if (!uploads.isEmpty() && !imageWriter.storageAvailable()) {
                state.blockers.add("Image uploads are required but no ImageStorage adapter is configured.");
            } else {
                List<String> missing = missingImageDirectories(options, uploads);
                if (!missing.isEmpty()) {
                    state.blockers.add("Missing licensed seed image directories (at least 3 files each) for: " + missing);
                }
            }
            imageReady = state.blockers.isEmpty();
        } else {
            state.warnings.add("Image seeding is disabled. New properties would remain DRAFT.");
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
        boolean canPublish = imageReady;
        Set<UUID> publishedIds = new HashSet<>(jdbc.queryForList("""
                select id from properties where id in (:ids) and status = 'PUBLISHED'
                """, Map.of("ids", propertyIds), UUID.class));
        Set<UUID> archivedIds = new HashSet<>(jdbc.queryForList("""
                select id from properties where id in (:ids) and status = 'ARCHIVED'
                """, Map.of("ids", propertyIds), UUID.class));
        state.publishedActual = (int) plan.properties().stream().filter(spec -> {
            UUID id = SeedIds.property(spec.index());
            return publishedIds.contains(id) || (canPublish && spec.publishTarget() && !archivedIds.contains(id));
        }).count();
        state.draftsActual = plan.properties().size() - state.publishedActual - archivedIds.size();

        if (state.publishedActual > 0 && options.interactions()) {
            state.favoritesCreated = Math.min(options.favoriteCount(), state.publishedActual);
            state.inquiriesCreated = options.inquiryCount();
            int conversations = SeedPlan.maxConversations(
                    options.conversationCount(), state.publishedActual);
            state.conversationsCreated = conversations;
            state.messagesCreated = conversations == 0 ? 0 : options.messageCount();
            state.notificationsCreated = conversations == 0 ? 0
                    : Math.min(options.notificationCount(), options.messageCount());
        }

        return summary(options, plan, catalog, state, started);
    }

    private SeedAccounts seedAccounts(SeedOptions options, RunState state) {
        UUID adminRole = roleId("ADMIN");
        UUID agentRole = roleId("AGENT");
        UUID buyerRole = roleId("BUYER");

        AccountRow admin = ensureAccount(
                SeedIds.account("admin"), ADMIN_EMAIL, SeedInteractions.ADMIN_FIRST, SeedInteractions.ADMIN_LAST,
                adminRole, options.adminPassword(), state);
        AccountRow agent = ensureAccount(
                SeedIds.account("agent"), AGENT_EMAIL, SeedInteractions.AGENT_FIRST, SeedInteractions.AGENT_LAST,
                agentRole, options.agentPassword(), state);
        AccountRow buyer = ensureAccount(
                SeedIds.account("buyer"), BUYER_EMAIL, SeedInteractions.BUYER_FIRST, SeedInteractions.BUYER_LAST,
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

    private void seedBusinessWorkflows(List<PropertyRow> published, SeedAccounts accounts) {
        var today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));
        var zone = java.time.ZoneId.of("Asia/Kolkata");
        for (int i = 0; i < Math.min(published.size(), 4); i++) {
            UUID property = published.get(i).id();
            String status = List.of("PENDING", "CONFIRMED", "RESCHEDULE_PROPOSED", "COMPLETED").get(i);
            var date = i == 3 ? today.minusDays(3) : today.plusDays(2 + i);
            var start = Timestamp.from(date.atTime(11, 0).atZone(zone).toInstant());
            var created = Timestamp.from(date.minusDays(i == 3 ? 1 : 2 + i).atStartOfDay(zone).toInstant());
            jdbc.update("""
                    insert into property_visits (id, property_id, buyer_id, agent_id, status,
                        requested_at, proposed_at, scheduled_at, message, created_at, updated_at)
                    select :id, id, :buyer, :agent, :status, :start, :proposed, :scheduled,
                        'Is there a visitor entrance?', :created, :updated
                    from properties where id = :property and primary_agent_id = :agent and status = 'PUBLISHED'
                    on conflict do nothing
                    """, new MapSqlParameterSource().addValue("id", SeedIds.uuid("visit:" + property))
                    .addValue("property", property).addValue("buyer", accounts.buyerId())
                    .addValue("agent", accounts.agentId()).addValue("status", status).addValue("start", start)
                    .addValue("proposed", i == 2 ? Timestamp.from(date.atTime(14, 0).atZone(zone).toInstant()) : null)
                    .addValue("scheduled", i == 1 || i == 3 ? start : null)
                    .addValue("created", created)
                    .addValue("updated", i == 3 ? Timestamp.from(start.toInstant().plusSeconds(1800)) : created));

            String reportStatus = List.of("PENDING", "UNDER_REVIEW", "DISMISSED", "RESOLVED").get(i);
            boolean terminal = i >= 2;
            String reason = switch (reportStatus) {
                case "DISMISSED" -> "The listing locality was verified.";
                case "RESOLVED" -> "The listing locality was corrected.";
                default -> null;
            };
            var submitted = Timestamp.from(today.minusDays(3).atStartOfDay(zone).toInstant());
            var reviewed = Timestamp.from(submitted.toInstant().plusSeconds(3600));
            jdbc.update("""
                        insert into property_reports (id, property_id, buyer_id, category, description,
                            status, outcome, resolution_reason, created_at, reviewed_at, resolved_at, updated_at)
                        values (:id, :property, :buyer, 'INCORRECT_LOCATION', 'Please check the locality shown.',
                            :status, :outcome, :reason, :created, :reviewed, :resolved, :updated)
                        on conflict do nothing
                        """, new MapSqlParameterSource().addValue("id", SeedIds.uuid("report:" + property))
                        .addValue("property", property).addValue("buyer", accounts.buyerId())
                        .addValue("status", reportStatus).addValue("outcome", terminal ? reportStatus : null)
                        .addValue("reason", reason)
                        .addValue("created", submitted).addValue("reviewed", i > 0 ? reviewed : null)
                        .addValue("resolved", terminal ? reviewed : null).addValue("updated", i == 0 ? submitted : reviewed));
        }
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
                     created_at, updated_at, experience_years, service_area, specialization)
                values
                    (:id, :userId, :agency, :license, :bio, null, :now, :now,
                     6, 'Pune and nearby areas', 'BOTH')
                on conflict do nothing
                """,
                new MapSqlParameterSource()
                        .addValue("id", SeedIds.agentProfile())
                        .addValue("userId", agentId)
                        .addValue("agency", SeedInteractions.AGENCY)
                        .addValue("license", "DEMO-ONLY")
                        .addValue("bio", SeedInteractions.BIO)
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
                "select id, slug, status, created_by, category_id, subtype_id from properties where id = :id",
                Map.of("id", id));
        requireAvailableSlug(id, spec);
        String status;
        if (!byId.isEmpty()) {
            Map<String, Object> row = byId.get(0);
            requireSeedProperty(row, spec, references);
            status = (String) row.get("status");
            state.propertiesReused++;
        } else {
            Map<String, Object> content = propertyContent(spec);
            content.put("id", id);
            content.put("category_id", categoryId(references, spec.category()));
            content.put("subtype_id", subtypeId(references, spec));
            content.put("primary_agent_id", accounts.agentId());
            content.put("created_by", accounts.adminId());
            content.put("updated_by", accounts.adminId());
            Timestamp created = Timestamp.from(seedPublicationTime(spec).minusSeconds(3600));
            content.put("created_at", created);
            content.put("updated_at", created);
            String columns = String.join(", ", content.keySet());
            String values = ":" + String.join(", :", content.keySet());
            jdbc.update("insert into properties (" + columns + ", status) values (" + values + ", 'DRAFT')",
                    content);
            status = "DRAFT";
            state.propertiesCreated++;
        }

        if (byId.isEmpty()) {
            ensureDetails(spec, id);
            ensureAmenities(spec, id, references);
        }

        if (spec.publishTarget()) {
            if ("PUBLISHED".equals(status)) {
                return new PropertyRow(id, "PUBLISHED", spec);
            }
            if (!options.images() || !"DRAFT".equals(status)) {
                return new PropertyRow(id, status, spec);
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
                                    seedPublicationTime(spec)))
                            .addValue("adminId", accounts.adminId())
                            .addValue("now", Timestamp.from(Instant.now())));
            status = "PUBLISHED";
        }
        return new PropertyRow(id, status, spec);
    }

    private void requireAvailableSlug(UUID id, PropertySpec spec) {
        if (count("select count(*) from properties where slug = :slug and id <> :id",
                Map.of("slug", spec.slug(), "id", id)) > 0) {
            throw new IllegalStateException("Seed property slug is already owned by a different row: " + spec.slug());
        }
    }

    private static Instant seedPublicationTime(PropertySpec spec) {
        return Instant.now().minusSeconds(3600L * (5 * 24 + spec.index()));
    }

    private void ensureDetails(PropertySpec spec, UUID propertyId) {
        boolean residential = SeedPlan.CATEGORY_RESIDENTIAL.equals(spec.category());
        Map<String, Object> details = detailValues(spec);
        String columns = String.join(", ", details.keySet());
        String values = ":" + String.join(", :", details.keySet());
        details.put("property_id", propertyId);
        jdbc.update("insert into " + detailTable(residential)
                + " (property_id, " + columns + ") values (:property_id, " + values + ")"
                + " on conflict (property_id) do nothing", details);
    }

    private static String detailTable(boolean residential) {
        return residential ? "property_residential_details" : "property_commercial_details";
    }

    private static Map<String, Object> detailValues(PropertySpec spec) {
        PropertySpec.Details detail = spec.details();
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("floor_number", (short) detail.floor());
        values.put("total_floors", (short) detail.totalFloors());
        values.put("parking_spaces", (short) detail.parking());
        if (detail.bedrooms() != null) {
            values.put("bedrooms", detail.bedrooms().shortValue());
            values.put("bathrooms", detail.bathrooms().shortValue());
            values.put("balconies", detail.balconies().shortValue());
            values.put("furnishing_status", detail.furnishing());
        } else {
            values.put("washrooms", detail.washrooms().shortValue());
            values.put("power_backup", detail.backup());
            values.put("suitable_for", detail.suitableFor());
        }
        return values;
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
        List<PropertyRow> ordered = interactionOrder(published);
        for (int i = 0; i < options.inquiryCount(); i++) {
            PropertyRow property = ordered.get(i % published.size());
            SeedInteractions.Note inquiry = SeedInteractions.inquiry(property.spec(), i);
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
                         :status, :createdAt, :now, :resolvedAt)
                    on conflict do nothing
                    """,
                    new MapSqlParameterSource()
                            .addValue("id", SeedIds.inquiry(i))
                            .addValue("buyerId", accounts.buyerId())
                            .addValue("propertyId", property.id())
                            .addValue("agentId", accounts.agentId())
                            .addValue("subject", inquiry.title())
                            .addValue("message", inquiry.body())
                            .addValue("createdAt", Timestamp.from(now.toInstant().minusSeconds(
                                    86400L + 3600L * i)))
                            .addValue("status", status)
                            .addValue("now", now)
                            .addValue("resolvedAt", resolvedAt));
            state.inquiriesCreated += inserted;
        }
    }

    private static List<PropertyRow> interactionOrder(List<PropertyRow> published) {
        List<Integer> preferred = List.of(0, 1, 25, 3, 30, 5, 26, 10, 36, 38);
        return published.stream().sorted(java.util.Comparator.comparingInt(row -> {
            int position = preferred.indexOf(row.spec().index());
            return position >= 0 ? position : preferred.size() + row.spec().index();
        })).toList();
    }

    private List<ConversationRow> seedConversations(
            SeedOptions options, List<PropertyRow> published, SeedAccounts accounts, RunState state) {
        int cap = SeedPlan.maxConversations(options.conversationCount(), published.size());
        List<PropertyRow> candidates = new ArrayList<>(interactionOrder(published));
        Map<UUID, PropertyRow> byId = new HashMap<>();
        published.forEach(row -> byId.put(row.id(), row));
        Map<UUID, Map<String, Object>> existing = new HashMap<>();
        jdbc.query("select id, property_id, status, assigned_agent_id from conversations where buyer_id = :buyer",
                Map.of("buyer", accounts.buyerId()), (RowCallbackHandler) row -> {
                    UUID id = row.getObject("id", UUID.class);
                    UUID propertyId = row.getObject("property_id", UUID.class);
                    candidates.remove(byId.get(propertyId));
                    existing.put(id, Map.of("id", id, "property", propertyId, "status", row.getString("status"),
                            "agent", row.getObject("assigned_agent_id", UUID.class)));
                });
        List<ConversationRow> conversations = new ArrayList<>();
        Timestamp created = Timestamp.from(Instant.now().minusSeconds(4 * 3600L));
        for (int i = 0; i < cap; i++) {
            UUID id = SeedIds.conversation(i);
            PropertyRow property;
            Map<String, Object> current = existing.get(id);
            if (current != null) {
                property = byId.get(current.get("property"));
                if (property == null || !"ACTIVE".equals(current.get("status"))
                        || !accounts.agentId().equals(current.get("agent"))) {
                    conversations.add(null);
                    continue;
                }
            } else {
                if (candidates.isEmpty()) {
                    conversations.add(null);
                    continue;
                }
                property = candidates.removeFirst();
                int inserted = jdbc.update("""
                        insert into conversations
                            (id, buyer_id, property_id, assigned_agent_id, status,
                             created_at, updated_at, closed_at)
                        values (:id, :buyer, :property, :agent, 'ACTIVE', :created, :created, null)
                        on conflict do nothing
                        """, Map.of("id", id, "buyer", accounts.buyerId(), "property", property.id(),
                                "agent", accounts.agentId(), "created", created));
                state.conversationsCreated += inserted;
                if (inserted == 0) {
                    conversations.add(null);
                    continue;
                }
            }
            ensureReadState(id, accounts.buyerId());
            ensureReadState(id, accounts.agentId());
            conversations.add(new ConversationRow(id, property.spec()));
        }
        long usable = conversations.stream().filter(java.util.Objects::nonNull).count();
        if (options.conversationCount() > usable) {
            state.warnings.add("Requested " + options.conversationCount() + " conversations. "
                    + usable + " active seeded conversations are usable on distinct published properties.");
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

    private void seedMessagesAndNotifications(
            SeedOptions options, List<ConversationRow> conversations, SeedAccounts accounts, RunState state) {
        int size = conversations.size();
        if (conversations.stream().noneMatch(java.util.Objects::nonNull)) {
            return;
        }
        int demoSlots = Math.min(size, SeedMode.DEMO.conversationCount());
        int demoMessages = SeedMode.DEMO.messageCount();
        Map<UUID, Integer> messageIndexes = seedIndexes(options.messageCount(), SeedIds::message);
        Set<UUID> existingIds = new HashSet<>();
        Map<UUID, ThreadTurns> threadTurns = new HashMap<>();
        Instant now = Instant.now();
        Instant[] latest = {now.minusSeconds(3 * 3600L)};
        jdbc.query("""
                select id, conversation_id, sender_id, idempotency_key, sent_at
                from messages where conversation_id in (:ids)
                order by sent_at, id
                """, Map.of("ids", conversations.stream().filter(java.util.Objects::nonNull)
                        .map(ConversationRow::id).toList()), (RowCallbackHandler) row -> {
                    Instant sentAt = row.getTimestamp("sent_at").toInstant();
                    if (sentAt.isAfter(latest[0])) {
                        latest[0] = sentAt;
                    }
                    UUID id = row.getObject("id", UUID.class);
                    Integer index = messageIndexes.get(id);
                    if (index != null) {
                        if (!SeedIds.messageKey(index).equals(row.getObject("idempotency_key", UUID.class))) {
                            throw new IllegalStateException("Cannot verify seeded message idempotency key for " + id);
                        }
                        existingIds.add(id);
                        UUID conversation = row.getObject("conversation_id", UUID.class);
                        boolean buyer = accounts.buyerId().equals(row.getObject("sender_id", UUID.class));
                        threadTurns.computeIfAbsent(conversation, ignored -> new ThreadTurns()).record(buyer);
                    }
                });
        Instant base = latest[0];
        long stepMicros = Math.max(1, java.time.Duration.between(base, now).toNanos() / 1_000
                / (options.messageCount() + 1L));
        for (int i = 0; i < options.messageCount(); i++) {
            // Keep the demo message IDs on the original three conversation slots during expansion.
            int slot = i < demoMessages ? i % demoSlots : (i - demoMessages + demoSlots) % size;
            ConversationRow conversation = conversations.get(slot);
            UUID messageId = SeedIds.message(i);
            if (conversation == null || existingIds.contains(messageId)) {
                continue;
            }
            ThreadTurns turns = threadTurns.computeIfAbsent(conversation.id(), ignored -> new ThreadTurns());
            boolean buyer = !turns.lastWasBuyer;
            UUID sender = buyer ? accounts.buyerId() : accounts.agentId();
            Timestamp sent = Timestamp.from(base.plusNanos(stepMicros * (i + 1L) * 1_000));
            int inserted = jdbc.update("""
                    insert into messages
                        (id, conversation_id, sender_id, message_type, content,
                         sent_at, idempotency_key, edited_at, deleted_at)
                    values (:id, :conversation, :sender, 'TEXT', :content, :sent, :key, null, null)
                    on conflict do nothing
                    """, Map.of("id", messageId, "conversation", conversation.id(), "sender", sender,
                    "content", turns.nextMessage(conversation.spec(), buyer),
                    "sent", sent, "key", SeedIds.messageKey(i)));
            state.messagesCreated += inserted;
            if (inserted > 0) {
                turns.record(buyer);
                jdbc.update("""
                        update conversations set updated_at = greatest(updated_at, :sent)
                        where id = :id
                        """, Map.of("id", conversation.id(), "sent", sent));
            }
        }
        int notificationLimit = Math.min(options.notificationCount(), options.messageCount());
        for (int i = 0; i < notificationLimit; i++) {
            List<Map<String, Object>> matches = jdbc.queryForList("""
                    select id, sender_id, conversation_id, sent_at from messages
                    where id = :id and idempotency_key = :key and deleted_at is null
                    """, Map.of("id", SeedIds.message(i), "key", SeedIds.messageKey(i)));
            if (matches.isEmpty()) {
                continue;
            }
            Map<String, Object> message = matches.getFirst();
            ConversationRow conversation = conversations.stream().filter(java.util.Objects::nonNull)
                    .filter(row -> row.id().equals(message.get("conversation_id"))).findFirst().orElse(null);
            if (conversation == null) {
                continue;
            }
            boolean toBuyer = accounts.agentId().equals(message.get("sender_id"));
            boolean read = i % 3 != 0;
            Timestamp sent = (Timestamp) message.get("sent_at");
            SeedInteractions.Note notice = SeedInteractions.notification(conversation.spec(), toBuyer);
            state.notificationsCreated += jdbc.update("""
                    insert into notifications
                        (id, recipient_id, type, title, body, resource_type, resource_id,
                         is_read, read_at, created_at, event_key)
                    values (:id, :recipient, :type, :title, :body, :resource, :conversation,
                            :read, :readAt, :created, :eventKey)
                    on conflict do nothing
                    """, new MapSqlParameterSource("id", SeedIds.notification(i))
                    .addValue("recipient", toBuyer ? accounts.buyerId() : accounts.agentId())
                    .addValue("type", NotificationContract.NEW_MESSAGE)
                    .addValue("title", notice.title()).addValue("body", notice.body())
                    .addValue("resource", NotificationContract.CONVERSATION_RESOURCE)
                    .addValue("conversation", conversation.id()).addValue("read", read)
                    .addValue("readAt", read ? sent : null).addValue("created", sent)
                    .addValue("eventKey", NotificationContract.newMessageEventKey(
                            (UUID) message.get("id"))));
        }
    }

    private List<PropertySpec> pendingImageUploads(SeedPlan plan) {
        Set<UUID> propertiesWithImages = new HashSet<>(jdbc.queryForList("""
                select p.id from properties p
                where p.id in (:ids) and (p.status <> 'DRAFT' or exists
                    (select 1 from property_images i where i.property_id = p.id))
                """, Map.of("ids", plan.properties().stream().map(spec -> SeedIds.property(spec.index())).toList()),
                UUID.class));
        return plan.properties().stream().filter(PropertySpec::publishTarget)
                .filter(spec -> !propertiesWithImages.contains(SeedIds.property(spec.index()))).toList();
    }

    private List<String> missingImageDirectories(SeedOptions options, List<PropertySpec> uploads) {
        List<String> missing = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (PropertySpec spec : uploads) {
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
        return jdbc.queryForObject("select current_database()", Map.of(), String.class);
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

    private static final class ThreadTurns {
        private int buyerMessages;
        private int agentMessages;
        private boolean lastWasBuyer;

        private String nextMessage(PropertySpec spec, boolean buyer) {
            if (buyer) {
                return SeedInteractions.buyerMessage(spec, buyerMessages);
            }
            if (lastWasBuyer) {
                return SeedInteractions.agentReply(spec, buyerMessages - 1);
            }
            return agentMessages == 0 ? SeedInteractions.agentOpening(spec)
                    : "I'll leave any further updates here so you can come back to them when convenient.";
        }

        private void record(boolean buyer) {
            lastWasBuyer = buyer;
            if (buyer) {
                buyerMessages++;
            } else {
                agentMessages++;
            }
        }
    }

    private record SeedAccounts(UUID adminId, UUID agentId, UUID buyerId) {
    }

    private record AccountRow(UUID id, boolean created) {
    }

    private record PropertyRow(UUID id, String status, PropertySpec spec) {
    }

    private record ConversationRow(UUID id, PropertySpec spec) {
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
