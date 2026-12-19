package com.estatevista.property;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Currency;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.estatevista.audit.AuditEventService;
import com.estatevista.authorization.AccountAuthorizationService;
import com.estatevista.authorization.AuthenticatedAccount;
import com.estatevista.authorization.PlatformRole;
import com.estatevista.authorization.ResourceAuthorizationService;
import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.common.response.ApiErrorResponse.FieldErrorDetail;
import com.estatevista.property.dto.AmenityResponse;
import com.estatevista.property.dto.CommercialDetailsRequest;
import com.estatevista.property.dto.CreatePropertyRequest;
import com.estatevista.property.dto.PagedResponse;
import com.estatevista.property.dto.PropertyAssignmentRequest;
import com.estatevista.property.dto.PropertyDetailResponse;
import com.estatevista.property.dto.PropertyLocationRequest;
import com.estatevista.property.dto.PropertyLocationResponse;
import com.estatevista.property.dto.PropertyStatusChangeRequest;
import com.estatevista.property.dto.PropertySummaryResponse;
import com.estatevista.property.dto.PropertyUpdateRequest;
import com.estatevista.property.dto.PublicAgentResponse;
import com.estatevista.property.dto.ReferenceDataResponse;
import com.estatevista.property.dto.ResidentialDetailsRequest;
import com.estatevista.property.entity.Amenity;
import com.estatevista.property.entity.ListingType;
import com.estatevista.property.entity.Property;
import com.estatevista.property.entity.PropertyAmenity;
import com.estatevista.property.entity.PropertyAmenityId;
import com.estatevista.property.entity.PropertyCategory;
import com.estatevista.property.entity.PropertyCommercialDetails;
import com.estatevista.property.entity.PropertyImage;
import com.estatevista.property.entity.PropertyResidentialDetails;
import com.estatevista.property.entity.PropertyStatus;
import com.estatevista.property.entity.PropertySubtype;
import com.estatevista.property.repository.AmenityRepository;
import com.estatevista.property.repository.PropertyAmenityRepository;
import com.estatevista.property.repository.PropertyCategoryRepository;
import com.estatevista.property.repository.PropertyCommercialDetailsRepository;
import com.estatevista.property.repository.PropertyImageRepository;
import com.estatevista.property.repository.PropertyRepository;
import com.estatevista.property.repository.PropertyResidentialDetailsRepository;
import com.estatevista.property.repository.PropertySubtypeRepository;
import com.estatevista.user.entity.AccountStatus;
import com.estatevista.user.entity.User;
import com.estatevista.user.repository.UserRepository;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stage 4.2 property CRUD service.
 *
 * <p>All DTO mapping and lazy-association access happens inside a transaction
 * because {@code spring.jpa.open-in-view} is disabled. Public reads are filtered
 * to {@code PUBLISHED} in repository specifications before pagination, and no
 * JPA entity is ever returned to a controller.</p>
 */
@Service
@Transactional(readOnly = true)
public class PropertyService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_SLUG_ATTEMPTS = 5;
    private static final int MAX_SLUG_LENGTH = 220;
    private static final int MAX_AMENITY_IDS = 20;
    private static final int MAX_KEYWORD_LENGTH = 100;
    /** Persisted coordinate scale for {@code NUMERIC(10,7)}; extra precision is rejected, never rounded. */
    private static final int COORDINATE_SCALE = 7;
    private static final BigDecimal LATITUDE_MIN = BigDecimal.valueOf(-90);
    private static final BigDecimal LATITUDE_MAX = BigDecimal.valueOf(90);
    private static final BigDecimal LONGITUDE_MIN = BigDecimal.valueOf(-180);
    private static final BigDecimal LONGITUDE_MAX = BigDecimal.valueOf(180);
    private static final String CATEGORY_RESIDENTIAL = "RESIDENTIAL";
    private static final String CATEGORY_COMMERCIAL = "COMMERCIAL";
    private static final String ROLE_AGENT = "AGENT";
    // Java exposes these ISO 4217 fund/metal/test codes as "available", but they
    // are not active payment currencies and must not be accepted by §3.1.
    private static final Set<String> NON_PAYMENT_ISO_CODES =
            Set.of("XAG", "XAU", "XDR", "XPD", "XPT", "XTS", "XXX");
    private static final Map<PropertyStatus, Set<PropertyStatus>> ALLOWED_TRANSITIONS = Map.of(
            PropertyStatus.DRAFT, Set.of(PropertyStatus.PUBLISHED),
            PropertyStatus.PUBLISHED, Set.of(
                    PropertyStatus.UNAVAILABLE, PropertyStatus.SOLD, PropertyStatus.RENTED),
            PropertyStatus.UNAVAILABLE, Set.of(PropertyStatus.PUBLISHED),
            PropertyStatus.SOLD, Set.of(PropertyStatus.PUBLISHED),
            PropertyStatus.RENTED, Set.of(PropertyStatus.PUBLISHED),
            PropertyStatus.ARCHIVED, Set.of());

    private final PropertyRepository propertyRepository;
    private final PropertyCategoryRepository categoryRepository;
    private final PropertySubtypeRepository subtypeRepository;
    private final PropertyResidentialDetailsRepository residentialDetailsRepository;
    private final PropertyCommercialDetailsRepository commercialDetailsRepository;
    private final PropertyAmenityRepository propertyAmenityRepository;
    private final AmenityRepository amenityRepository;
    private final PropertyImageRepository imageRepository;
    private final UserRepository userRepository;
    private final AccountAuthorizationService accounts;
    private final ResourceAuthorizationService resources;
    private final AuditEventService audit;
    private final PropertySummaryMapper summaryMapper;
    private final org.springframework.context.ApplicationEventPublisher events;

    public PropertyService(
            PropertyRepository propertyRepository,
            PropertyCategoryRepository categoryRepository,
            PropertySubtypeRepository subtypeRepository,
            PropertyResidentialDetailsRepository residentialDetailsRepository,
            PropertyCommercialDetailsRepository commercialDetailsRepository,
            PropertyAmenityRepository propertyAmenityRepository,
            AmenityRepository amenityRepository,
            PropertyImageRepository imageRepository,
            UserRepository userRepository,
            AccountAuthorizationService accounts,
            ResourceAuthorizationService resources,
            AuditEventService audit,
            PropertySummaryMapper summaryMapper,
            org.springframework.context.ApplicationEventPublisher events) {
        this.propertyRepository = propertyRepository;
        this.categoryRepository = categoryRepository;
        this.subtypeRepository = subtypeRepository;
        this.residentialDetailsRepository = residentialDetailsRepository;
        this.commercialDetailsRepository = commercialDetailsRepository;
        this.propertyAmenityRepository = propertyAmenityRepository;
        this.amenityRepository = amenityRepository;
        this.imageRepository = imageRepository;
        this.userRepository = userRepository;
        this.accounts = accounts;
        this.resources = resources;
        this.audit = audit;
        this.summaryMapper = summaryMapper;
        this.events = events;
    }

    // ------------------------------------------------------------------
    // Mutations
    // ------------------------------------------------------------------

    @Transactional
    public PropertyDetailResponse create(
            Authentication authentication, CreatePropertyRequest request) {
        AuthenticatedAccount actor = accounts.requireActive(authentication);
        resources.requireAdmin(actor);
        validateCreateRequest(request);

        var category = categoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> notFound("categoryId"));
        var subtype = subtypeRepository
                .findByIdAndCategory_Id(request.getSubtypeId(), request.getCategoryId())
                .orElseThrow(() -> validation("subtypeId", "must belong to the selected category"));
        User agent = requireActiveAgent(request.getPrimaryAgentId());
        validateDetailShape(category.getName(),
                request.getResidentialDetails() != null,
                request.getCommercialDetails() != null,
                true);
        List<Amenity> amenities = resolveAmenities(request.getAmenityIds());

        Property property = new Property();
        property.setTitle(trimRequired(request.getTitle()));
        property.setDescription(trimRequired(request.getDescription()));
        property.setCategory(category);
        property.setSubtype(subtype);
        property.setListingType(request.getListingType());
        property.setPrice(request.getPrice());
        property.setCurrencyCode(request.getCurrencyCode().trim());
        property.setAreaValue(request.getAreaValue());
        property.setAreaUnit(trimToNull(request.getAreaUnit()));
        applyLocation(property, request.getLocation(), true);
        property.setStatus(PropertyStatus.DRAFT);
        property.setPrimaryAgent(agent);
        property.setCreatedBy(referenceUser(actor.id()));
        property.setUpdatedBy(null);
        property.setPublishedAt(null);
        property.setArchivedAt(null);
        property.setSlug(generateSlug(request.getTitle()));

        propertyRepository.saveAndFlush(property);
        saveCategoryDetails(property, category.getName(),
                request.getResidentialDetails(), request.getCommercialDetails(), true);
        saveAmenities(property, amenities);

        audit.recordPropertyCreated(property.getId(), actor.id());
        return toDetail(property, amenities);
    }

    @Transactional
    public PropertyDetailResponse update(
            UUID propertyId, Authentication authentication,
            PropertyUpdateRequest request, boolean fullReplacement) {
        AuthenticatedAccount actor = accounts.requireActive(authentication);
        Property property = propertyRepository.findByIdForUpdate(propertyId)
                .orElseThrow(PropertyService::notFound);
        resources.requirePropertyManagement(actor, propertyId);
        rejectArchived(actor, property);

        if (!fullReplacement && !request.hasAnyUpdate()) {
            throw validation("request", "must contain at least one editable field");
        }

        String categoryName = property.getCategory().getName();
        if (fullReplacement) {
            requireFullUpdateFields(request);
        }
        validateUpdateRequest(request, property);
        removeIncompatibleDetailRows(property.getId(), categoryName);

        if (request.hasField("title")) {
            property.setTitle(trimRequired(request.getTitle()));
        }
        if (request.hasField("description")) {
            property.setDescription(trimRequired(request.getDescription()));
        }
        if (request.hasField("listingType")) {
            property.setListingType(request.getListingType());
        }
        if (request.hasField("price")) {
            property.setPrice(request.getPrice());
        }
        if (request.hasField("currencyCode")) {
            property.setCurrencyCode(request.getCurrencyCode().trim());
        }
        if (request.hasField("areaValue")) {
            property.setAreaValue(request.getAreaValue());
        }
        if (request.hasField("areaUnit")) {
            property.setAreaUnit(trimToNull(request.getAreaUnit()));
        }
        if (request.getLocation() != null) {
            applyLocation(property, request.getLocation(), fullReplacement);
        }
        if (fullReplacement || request.hasField("residentialDetails")
                || request.hasField("commercialDetails")) {
            validateDetailShape(categoryName,
                    request.getResidentialDetails() != null,
                    request.getCommercialDetails() != null,
                    fullReplacement);
            saveCategoryDetails(property, categoryName,
                    request.getResidentialDetails(), request.getCommercialDetails(),
                    fullReplacement);
        }

        List<Amenity> amenities;
        if (request.hasField("amenityIds")) {
            amenities = resolveAmenities(request.getAmenityIds());
            replaceAmenities(property, amenities);
        } else {
            amenities = loadAmenities(property);
        }

        property.setUpdatedBy(referenceUser(actor.id()));
        propertyRepository.saveAndFlush(property);

        audit.recordPropertyUpdated(property.getId(), actor.id());
        return toDetail(property, amenities);
    }

    /**
     * Applies the single authoritative lifecycle matrix from
     * {@code PROPERTY_DOMAIN_DESIGN.md} §4.3. The property row is locked for the
     * whole decision so two concurrent transitions cannot both observe the same
     * source status. Every service-level decision, accepted or rejected, is
     * audited with the server-side status values and actor.
     */
    @Transactional
    public PropertyDetailResponse changeStatus(
            UUID propertyId, Authentication authentication,
            PropertyStatusChangeRequest request) {
        AuthenticatedAccount actor = accounts.requireActive(authentication);
        Property property = propertyRepository.findByIdForUpdate(propertyId)
                .orElseThrow(PropertyService::notFound);
        PropertyStatus from = property.getStatus();
        PropertyStatus target = null;
        try {
            target = parseLifecycleStatus(request);
            resources.requirePropertyManagement(actor, propertyId);
            validateTransition(property, target, actor);
            if (target == PropertyStatus.PUBLISHED) {
                requirePublicationPrerequisites(property);
            }
            applyLifecycleStatus(property, target, actor);
            propertyRepository.saveAndFlush(property);

            if (from == PropertyStatus.PUBLISHED && target != PropertyStatus.PUBLISHED) {
                events.publishEvent(com.estatevista.workflow.WorkflowAvailabilityChanged.property(
                        propertyId, "The property is no longer published"));
            }
            audit.recordPropertyStatusChangeInTransaction(
                    property.getId(), actor.id(), auditStatus(from), auditStatus(target));
            return toDetail(property, loadAmenities(property));
        } catch (ApiException exception) {
            audit.recordPropertyStatusChange(property.getId(), actor.id(),
                    auditStatus(from), auditStatus(target), auditResult(exception), false);
            throw exception;
        }
    }

    /**
     * Applies the approved administrator-only primary-agent reassignment. The
     * actor is resolved from the session principal; the request supplies only a
     * privileged target, never identity, role, ownership, or audit metadata.
     */
    @Transactional
    public PropertyDetailResponse reassign(
            UUID propertyId, Authentication authentication,
            PropertyAssignmentRequest request) {
        AuthenticatedAccount actor = accounts.requireActive(authentication);
        resources.requireAdmin(actor);
        Property property = propertyRepository.findByIdForUpdate(propertyId)
                .orElseThrow(PropertyService::notFound);
        resources.requirePropertyManagement(actor, propertyId);
        if (request == null || request.getPrimaryAgentId() == null) {
            throw validation("primaryAgentId", "is required");
        }

        User agent = requireActiveAgent(request.getPrimaryAgentId());
        UUID previousAgentId = property.getPrimaryAgent() == null
                ? null
                : property.getPrimaryAgent().getId();
        if (Objects.equals(previousAgentId, agent.getId())) {
            throw conflict("Property is already assigned to this agent");
        }

        property.setPrimaryAgent(agent);
        property.setUpdatedBy(referenceUser(actor.id()));
        propertyRepository.saveAndFlush(property);
        events.publishEvent(com.estatevista.workflow.WorkflowAvailabilityChanged.property(
                propertyId, "The property was reassigned"));

        audit.recordPropertyAssignment(property.getId(), actor.id(), previousAgentId, agent.getId());
        return toDetail(property, loadAmenities(property));
    }

    @Transactional
    public PropertyDetailResponse archive(UUID propertyId, Authentication authentication) {
        AuthenticatedAccount actor = accounts.requireActive(authentication);
        resources.requireAdmin(actor);
        Property property = propertyRepository.findByIdForUpdate(propertyId)
                .orElseThrow(PropertyService::notFound);
        if (property.getStatus() == PropertyStatus.ARCHIVED) {
            throw conflict("Property is already archived");
        }

        property.setStatus(PropertyStatus.ARCHIVED);
        property.setArchivedAt(Instant.now());
        property.setUpdatedBy(referenceUser(actor.id()));
        propertyRepository.saveAndFlush(property);
        events.publishEvent(com.estatevista.workflow.WorkflowAvailabilityChanged.property(
                propertyId, "The property was archived"));

        audit.recordPropertyArchived(property.getId(), actor.id());
        return toDetail(property, loadAmenities(property));
    }

    // ------------------------------------------------------------------
    // Public reference-data lookups (Stage 4.4)
    // ------------------------------------------------------------------

    /** Public, read-only category catalog. Ordering is name then id. */
    public List<ReferenceDataResponse> getCategories() {
        return categoryRepository.findAll(Sort.by("name", "id")).stream()
                .map(ReferenceDataResponse::fromCategory)
                .toList();
    }

    /**
     * Public, read-only subtype catalog. An absent filter returns all subtypes;
     * a supplied filter must resolve to an existing category or the request is a
     * client error, as required by PROPERTY_API_DESIGN.md §4.15.
     */
    public List<ReferenceDataResponse> getSubtypes(UUID categoryId) {
        Sort order = Sort.by("name", "id");
        List<PropertySubtype> subtypes;
        if (categoryId == null) {
            subtypes = subtypeRepository.findAll(order);
        } else {
            if (!categoryRepository.existsById(categoryId)) {
                throw validation("categoryId", "must reference an existing property category");
            }
            subtypes = subtypeRepository.findByCategory_Id(categoryId, order);
        }
        return subtypes.stream()
                .map(ReferenceDataResponse::fromSubtype)
                .toList();
    }

    /** Public, read-only amenity catalog. Ordering is name then id. */
    public List<ReferenceDataResponse> getAmenities() {
        return amenityRepository.findAll(Sort.by("name", "id")).stream()
                .map(ReferenceDataResponse::fromAmenity)
                .toList();
    }

    // ------------------------------------------------------------------
    // Reads
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public PropertyDetailResponse get(UUID propertyId, Authentication authentication) {
        var account = accounts.resolve(authentication);
        Property property;
        if (account.isEmpty()) {
            property = propertyRepository
                    .findByIdAndStatus(propertyId, PropertyStatus.PUBLISHED)
                    .orElseThrow(PropertyService::notFound);
        } else {
            property = requireProperty(propertyId);
            AuthenticatedAccount trusted = account.get();
            boolean manager = trusted.role() == PlatformRole.ADMIN
                    || (trusted.role() == PlatformRole.AGENT
                        && isAssigned(property, trusted.id()));
            if (property.getStatus() != PropertyStatus.PUBLISHED && !manager) {
                throw notFound();
            }
        }
        return toDetail(property, loadAmenities(property));
    }

    @Transactional(readOnly = true)
    public PagedResponse<PropertySummaryResponse> search(
            String keyword, UUID categoryId, UUID subtypeId, String listingType,
            BigDecimal minPrice, BigDecimal maxPrice, String city, String locality,
            Integer minBedrooms, Integer maxBedrooms, List<UUID> amenityIds,
            GeographicBounds bounds, String sort, int page, int size) {
        validateQueryAbuseLimits(keyword, amenityIds);
        requireFilterText(city, "city");
        requireFilterText(locality, "locality");
        validatePriceFilter(minPrice, "minPrice");
        validatePriceFilter(maxPrice, "maxPrice");
        validateRange(minPrice, maxPrice, "minPrice", "maxPrice");
        validateRange(minBedrooms, maxBedrooms, "minBedrooms", "maxBedrooms");
        validateBedroomFilter(minBedrooms, "minBedrooms");
        validateBedroomFilter(maxBedrooms, "maxBedrooms");
        validateGeographicBounds(bounds);
        List<UUID> amenities = deduplicateIds(amenityIds);
        ListingType parsedListingType = parseListingType(listingType);
        Pageable pageable = pageable(page, size, publicSort(sort));
        Specification<Property> spec = PropertyDiscoverySpecifications.published(keyword, categoryId, subtypeId,
                parsedListingType, minPrice, maxPrice, city, locality,
                minBedrooms, maxBedrooms, amenities, bounds);
        return PagedResponse.of(summarize(propertyRepository.findAll(spec, pageable)));
    }

    @Transactional(readOnly = true)
    public PagedResponse<PropertySummaryResponse> recent(int page, int size) {
        Pageable pageable = pageable(page, size, Sort.by(Sort.Direction.DESC, "publishedAt")
                .and(Sort.by(Sort.Direction.DESC, "createdAt"))
                .and(Sort.by(Sort.Direction.DESC, "id")));
        Specification<Property> spec = (root, query, cb) -> cb.and(
                cb.equal(root.get("status"), PropertyStatus.PUBLISHED),
                cb.isNotNull(root.get("publishedAt")));
        return PagedResponse.of(summarize(propertyRepository.findAll(spec, pageable)));
    }

    @Transactional(readOnly = true)
    public PagedResponse<PropertySummaryResponse> related(UUID propertyId, int page, int size) {
        Sort newest = Sort.by(Sort.Direction.DESC, "createdAt", "id");
        Pageable pageable = pageable(page, size, newest);
        Property source = propertyRepository
                .findByIdAndStatus(propertyId, PropertyStatus.PUBLISHED)
                .orElseThrow(PropertyService::notFound);
        Specification<Property> spec = PropertyDiscoverySpecifications.related(source);
        List<Property> candidates = propertyRepository.findBy(spec, query -> query.sortBy(newest).limit(96).all());
        // The stable stream sort keeps newest-first order for equal scores.
        List<Property> ranked = candidates.stream()
                .sorted(java.util.Comparator.comparingInt((Property item) -> PropertyRelevance.score(source, item))
                        .reversed())
                .limit(6)
                .toList();
        List<Property> selected = ranked.stream().skip(pageable.getOffset()).limit(size).toList();
        return PagedResponse.of(summarize(new org.springframework.data.domain.PageImpl<>(
                selected, pageable, ranked.size())));
    }

    @Transactional(readOnly = true)
    public PagedResponse<PropertySummaryResponse> listPublicAgent(UUID agentId, int page, int size) {
        Pageable pageable = pageable(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        Specification<Property> spec = (root, query, cb) -> cb.and(
                cb.equal(root.get("status"), PropertyStatus.PUBLISHED),
                cb.equal(root.get("primaryAgent").get("id"), agentId),
                cb.equal(root.get("primaryAgent").get("accountStatus"), com.estatevista.user.entity.AccountStatus.ACTIVE),
                cb.equal(root.get("primaryAgent").get("role").get("name"), ROLE_AGENT));
        return PagedResponse.of(summarize(propertyRepository.findAll(spec, pageable)));
    }

    static UUID publicAgentId(Property property) {
        User agent = property.getPrimaryAgent();
        return property.getStatus() == PropertyStatus.PUBLISHED && agent != null
                && agent.getAccountStatus() == com.estatevista.user.entity.AccountStatus.ACTIVE
                && ROLE_AGENT.equals(agent.getRole().getName()) ? agent.getId() : null;
    }

    @Transactional(readOnly = true)
    public PagedResponse<PropertySummaryResponse> listAgent(
            Authentication authentication, int page, int size, String status) {
        AuthenticatedAccount actor = accounts.requireActive(authentication);
        resources.requireAgent(actor);
        PropertyStatus parsedStatus = parseStatus(status);
        Pageable pageable = pageable(page, size, Sort.by(Sort.Direction.DESC, "createdAt")
                .and(Sort.by(Sort.Direction.DESC, "id")));
        Specification<Property> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("primaryAgent").get("id"), actor.id()));
            if (parsedStatus != null) {
                predicates.add(cb.equal(root.get("status"), parsedStatus));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        return PagedResponse.of(summarize(propertyRepository.findAll(spec, pageable)));
    }

    @Transactional(readOnly = true)
    public PagedResponse<PropertySummaryResponse> listAdmin(
            Authentication authentication, int page, int size, String status,
            UUID primaryAgentId, UUID categoryId, String city, String keyword) {
        AuthenticatedAccount actor = accounts.requireActive(authentication);
        resources.requireAdmin(actor);
        validateKeywordLength(keyword);
        requireFilterText(city, "city");
        PropertyStatus parsedStatus = parseStatus(status);
        Pageable pageable = pageable(page, size, Sort.by(Sort.Direction.DESC, "createdAt")
                .and(Sort.by(Sort.Direction.DESC, "id")));
        Specification<Property> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (parsedStatus != null) {
                predicates.add(cb.equal(root.get("status"), parsedStatus));
            }
            if (primaryAgentId != null) {
                predicates.add(cb.equal(root.get("primaryAgent").get("id"), primaryAgentId));
            }
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (hasText(city)) {
                predicates.add(cb.equal(cb.lower(root.<String>get("city")),
                        city.trim().toLowerCase(Locale.ROOT)));
            }
            if (hasText(keyword)) {
                String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.<String>get("title")), pattern),
                        cb.like(cb.lower(root.<String>get("city")), pattern),
                        cb.like(cb.lower(root.<String>get("locality")), pattern)));
            }
            return predicates.isEmpty()
                    ? cb.conjunction()
                    : cb.and(predicates.toArray(Predicate[]::new));
        };
        return PagedResponse.of(summarize(propertyRepository.findAll(spec, pageable)));
    }

    // ------------------------------------------------------------------
    // Mapping and enrichment
    // ------------------------------------------------------------------

    private Page<PropertySummaryResponse> summarize(Page<Property> properties) {
        Map<UUID, PropertySummaryResponse> summaries =
                summaryMapper.mapById(properties.getContent());
        return properties.map(property -> summaries.get(property.getId()));
    }

    private PropertyDetailResponse toDetail(Property property, List<Amenity> amenities) {
        UUID id = property.getId();
        String categoryName = property.getCategory().getName();
        PropertyResidentialDetails residential = CATEGORY_RESIDENTIAL.equals(categoryName)
                ? residentialDetailsRepository.findById(id).orElse(null)
                : null;
        PropertyCommercialDetails commercial = CATEGORY_COMMERCIAL.equals(categoryName)
                ? commercialDetailsRepository.findById(id).orElse(null)
                : null;
        String primaryImageUrl = imageRepository
                .findByProperty_IdInAndIsPrimaryTrue(List.of(id)).stream()
                .findFirst()
                .map(PropertyImage::getImageUrl)
                .orElse(null);
        User agent = property.getPrimaryAgent();

        return new PropertyDetailResponse(
                id,
                property.getTitle(),
                property.getSlug(),
                property.getDescription(),
                property.getCategory().getName(),
                property.getSubtype().getName(),
                property.getListingType(),
                property.getPrice(),
                property.getCurrencyCode(),
                property.getAreaValue(),
                property.getAreaUnit(),
                new PropertyLocationResponse(
                        property.getAddressLine(),
                        property.getLocality(),
                        property.getCity(),
                        property.getState(),
                        property.getCountry(),
                        property.getPostalCode(),
                        property.getLatitude(),
                        property.getLongitude()),
                residential == null ? null : new com.estatevista.property.dto.ResidentialDetailsResponse(
                        residential.getBedrooms(),
                        residential.getBathrooms(),
                        residential.getBalconies(),
                        residential.getFloorNumber(),
                        residential.getTotalFloors(),
                        residential.getParkingSpaces(),
                        residential.getFurnishingStatus()),
                commercial == null ? null : new com.estatevista.property.dto.CommercialDetailsResponse(
                        commercial.getParkingSpaces(),
                        commercial.getFloorNumber(),
                        commercial.getTotalFloors(),
                        commercial.getWashrooms(),
                        commercial.getPowerBackup(),
                        commercial.getSuitableFor()),
                amenities.stream()
                        .map(amenity -> new AmenityResponse(amenity.getId(), amenity.getName()))
                        .toList(),
                agent == null ? null : new PublicAgentResponse(
                        agent.getId(), agent.getFirstName(), agent.getLastName()),
                primaryImageUrl,
                property.getStatus(),
                property.getPublishedAt(),
                property.getCreatedAt(),
                property.getUpdatedAt(),
                property.getArchivedAt(),
                publicAgentId(property));
    }

    private List<Amenity> loadAmenities(Property property) {
        List<UUID> ids = propertyAmenityRepository.findByProperty_Id(property.getId()).stream()
                .map(link -> link.getAmenity().getId())
                .toList();
        return resolveAmenities(ids);
    }

    private List<Amenity> resolveAmenities(List<UUID> requestedIds) {
        List<UUID> ids = deduplicateIds(requestedIds);
        if (ids.isEmpty()) {
            return List.of();
        }
        List<Amenity> found = amenityRepository.findAllById(ids);
        if (found.size() != ids.size()) {
            throw notFound("amenityIds");
        }
        Map<UUID, Amenity> byId = found.stream()
                .collect(Collectors.toMap(Amenity::getId, Function.identity()));
        return ids.stream().map(byId::get).toList();
    }

    private void saveAmenities(Property property, List<Amenity> amenities) {
        List<PropertyAmenity> links = amenities.stream()
                .map(amenity -> {
                    PropertyAmenity link = new PropertyAmenity();
                    link.setId(new PropertyAmenityId(property.getId(), amenity.getId()));
                    link.setProperty(property);
                    link.setAmenity(amenity);
                    return link;
                })
                .toList();
        propertyAmenityRepository.saveAll(links);
    }

    private void replaceAmenities(Property property, List<Amenity> amenities) {
        propertyAmenityRepository.deleteByPropertyId(property.getId());
        saveAmenities(property, amenities);
    }

    /**
     * Keeps the approved "exactly one detail row matching the category" invariant
     * even if a property was previously corrupted by a direct database write.
     * Category itself is not mutable through PATCH/PUT.
     */
    private void removeIncompatibleDetailRows(UUID propertyId, String categoryName) {
        if (CATEGORY_RESIDENTIAL.equals(categoryName)) {
            commercialDetailsRepository.deleteAllById(List.of(propertyId));
        } else if (CATEGORY_COMMERCIAL.equals(categoryName)) {
            residentialDetailsRepository.deleteAllById(List.of(propertyId));
        }
    }

    private void saveCategoryDetails(
            Property property, String categoryName,
            ResidentialDetailsRequest residentialRequest,
            CommercialDetailsRequest commercialRequest,
            boolean allFields) {
        if (CATEGORY_RESIDENTIAL.equals(categoryName) && residentialRequest != null) {
            PropertyResidentialDetails details = residentialDetailsRepository
                    .findById(property.getId())
                    .orElseGet(() -> {
                        PropertyResidentialDetails created = new PropertyResidentialDetails();
                        created.setProperty(property);
                        return created;
                    });
            if (allFields || residentialRequest.hasField("bedrooms")) {
                details.setBedrooms(residentialRequest.getBedrooms());
            }
            if (allFields || residentialRequest.hasField("bathrooms")) {
                details.setBathrooms(residentialRequest.getBathrooms());
            }
            if (allFields || residentialRequest.hasField("balconies")) {
                details.setBalconies(residentialRequest.getBalconies());
            }
            if (allFields || residentialRequest.hasField("floorNumber")) {
                details.setFloorNumber(residentialRequest.getFloorNumber());
            }
            if (allFields || residentialRequest.hasField("totalFloors")) {
                details.setTotalFloors(residentialRequest.getTotalFloors());
            }
            if (allFields || residentialRequest.hasField("parkingSpaces")) {
                details.setParkingSpaces(residentialRequest.getParkingSpaces());
            }
            if (allFields || residentialRequest.hasField("furnishingStatus")) {
                details.setFurnishingStatus(trimToNull(residentialRequest.getFurnishingStatus()));
            }
            residentialDetailsRepository.save(details);
        } else if (CATEGORY_COMMERCIAL.equals(categoryName) && commercialRequest != null) {
            PropertyCommercialDetails details = commercialDetailsRepository
                    .findById(property.getId())
                    .orElseGet(() -> {
                        PropertyCommercialDetails created = new PropertyCommercialDetails();
                        created.setProperty(property);
                        return created;
                    });
            if (allFields || commercialRequest.hasField("parkingSpaces")) {
                details.setParkingSpaces(commercialRequest.getParkingSpaces());
            }
            if (allFields || commercialRequest.hasField("floorNumber")) {
                details.setFloorNumber(commercialRequest.getFloorNumber());
            }
            if (allFields || commercialRequest.hasField("totalFloors")) {
                details.setTotalFloors(commercialRequest.getTotalFloors());
            }
            if (allFields || commercialRequest.hasField("washrooms")) {
                details.setWashrooms(commercialRequest.getWashrooms());
            }
            if (allFields || commercialRequest.hasField("powerBackup")) {
                details.setPowerBackup(commercialRequest.getPowerBackup());
            }
            if (allFields || commercialRequest.hasField("suitableFor")) {
                details.setSuitableFor(trimToNull(commercialRequest.getSuitableFor()));
            }
            commercialDetailsRepository.save(details);
        }
    }

    private static void applyLocation(
            Property property, PropertyLocationRequest location, boolean allFields) {
        if (allFields || location.hasField("addressLine")) {
            property.setAddressLine(trimToNull(location.getAddressLine()));
        }
        if (allFields || location.hasField("locality")) {
            property.setLocality(trimToNull(location.getLocality()));
        }
        if (allFields || location.hasField("city")) {
            property.setCity(trimRequired(location.getCity()));
        }
        if (allFields || location.hasField("state")) {
            property.setState(trimRequired(location.getState()));
        }
        if (allFields || location.hasField("country")) {
            property.setCountry(trimRequired(location.getCountry()));
        }
        if (allFields || location.hasField("postalCode")) {
            property.setPostalCode(trimToNull(location.getPostalCode()));
        }
        // Coordinates are optional but paired. Only explicitly supplied fields
        // are changed; explicit null clears a value, omission preserves it, and
        // PUT does not erase an unrelated stored location. Pairing is checked
        // against the merged request + stored value before this method runs.
        if (location.hasField("latitude")) {
            property.setLatitude(location.getLatitude());
        }
        if (location.hasField("longitude")) {
            property.setLongitude(location.getLongitude());
        }
    }

    // ------------------------------------------------------------------
    // Validation helpers
    // ------------------------------------------------------------------

    private static void validateCreateRequest(CreatePropertyRequest request) {
        List<FieldErrorDetail> errors = new ArrayList<>();
        validateText(request.getTitle(), "title", 200, errors);
        validateText(request.getDescription(), "description", 10000, errors);
        validatePrice(request.getPrice(), errors);
        validateCurrency(request.getCurrencyCode(), errors);
        validateAreaPair(request.getAreaValue(), trimToNull(request.getAreaUnit()), errors);
        PropertyLocationRequest location = request.getLocation();
        if (location == null) {
            errors.add(fieldError("location", "is required"));
        } else {
            validateRequiredLocation(location, errors);
            validateCoordinatePair(location.getLatitude(), location.getLongitude(), errors);
        }
        validateAmenityIds(request.getAmenityIds(), errors);
        throwIfInvalid(errors);
    }

    private static void validateUpdateRequest(
            PropertyUpdateRequest request, Property property) {
        List<FieldErrorDetail> errors = new ArrayList<>();
        if (request.hasField("title")) {
            validateText(request.getTitle(), "title", 200, errors);
        }
        if (request.hasField("description")) {
            validateText(request.getDescription(), "description", 10000, errors);
        }
        if (request.hasField("listingType") && request.getListingType() == null) {
            errors.add(fieldError("listingType", "is required"));
        }
        if (request.hasField("price")) {
            validatePrice(request.getPrice(), errors);
        }
        if (request.hasField("currencyCode")) {
            validateCurrency(request.getCurrencyCode(), errors);
        }
        BigDecimal areaValue = request.hasField("areaValue")
                ? request.getAreaValue() : property.getAreaValue();
        String areaUnit = request.hasField("areaUnit")
                ? trimToNull(request.getAreaUnit()) : property.getAreaUnit();
        validateAreaPair(areaValue, areaUnit, errors);

        PropertyLocationRequest location = request.getLocation();
        BigDecimal latitude = property.getLatitude();
        BigDecimal longitude = property.getLongitude();
        if (location == null && request.hasField("location")) {
            errors.add(fieldError("location", "is required"));
        } else if (location != null) {
            if (location.hasField("city")) {
                validateText(location.getCity(), "location.city", 100, errors);
            }
            if (location.hasField("state")) {
                validateText(location.getState(), "location.state", 100, errors);
            }
            if (location.hasField("country")) {
                validateText(location.getCountry(), "location.country", 100, errors);
            }
            if (location.hasField("latitude")) {
                latitude = location.getLatitude();
            }
            if (location.hasField("longitude")) {
                longitude = location.getLongitude();
            }
        }
        validateCoordinatePair(latitude, longitude, errors);
        validateAmenityIds(request.getAmenityIds(), errors);
        throwIfInvalid(errors);
    }

    private static void requireFullUpdateFields(PropertyUpdateRequest request) {
        List<FieldErrorDetail> errors = new ArrayList<>();
        requirePresent(request.hasField("title"), "title", errors);
        requirePresent(request.hasField("description"), "description", errors);
        requirePresent(request.hasField("listingType"), "listingType", errors);
        requirePresent(request.hasField("price"), "price", errors);
        requirePresent(request.hasField("currencyCode"), "currencyCode", errors);
        PropertyLocationRequest location = request.getLocation();
        if (location == null) {
            errors.add(fieldError("location", "is required"));
        } else {
            requirePresent(location.hasField("city"), "location.city", errors);
            requirePresent(location.hasField("state"), "location.state", errors);
            requirePresent(location.hasField("country"), "location.country", errors);
        }
        throwIfInvalid(errors);
    }

    private static void validateText(
            String value, String field, int maxLength, List<FieldErrorDetail> errors) {
        if (value == null || value.isBlank()) {
            errors.add(fieldError(field, "must not be blank"));
        } else if (value.trim().length() > maxLength) {
            errors.add(fieldError(field, "must be at most " + maxLength + " characters"));
        }
    }

    private static void validateRequiredLocation(
            PropertyLocationRequest location, List<FieldErrorDetail> errors) {
        validateText(location.getCity(), "location.city", 100, errors);
        validateText(location.getState(), "location.state", 100, errors);
        validateText(location.getCountry(), "location.country", 100, errors);
    }

    private static void validateAreaPair(
            BigDecimal areaValue, String areaUnit, List<FieldErrorDetail> errors) {
        boolean hasValue = areaValue != null;
        boolean hasUnit = hasText(areaUnit);
        if (hasValue && !hasUnit) {
            errors.add(fieldError("areaUnit", "is required when areaValue is present"));
        } else if (!hasValue && hasUnit) {
            errors.add(fieldError("areaValue", "is required when areaUnit is present"));
        }
    }

    private static void validatePrice(BigDecimal price, List<FieldErrorDetail> errors) {
        if (price == null) {
            errors.add(fieldError("price", "is required"));
        } else if (price.signum() <= 0 || (long) price.precision() - price.scale() > 12
                || price.scale() > 2) {
            errors.add(fieldError("price", "must be positive with at most 12 integer and 2 fractional digits"));
        }
    }

    private static void validateCoordinatePair(
            BigDecimal latitude, BigDecimal longitude, List<FieldErrorDetail> errors) {
        boolean hasLatitude = latitude != null;
        boolean hasLongitude = longitude != null;
        if (hasLatitude != hasLongitude) {
            errors.add(fieldError("location", "latitude and longitude must be supplied together"));
            return;
        }
        if (hasLatitude) {
            validateCoordinateValue(latitude, LATITUDE_MIN, LATITUDE_MAX,
                    "location.latitude", "must be between -90 and 90", errors);
            validateCoordinateValue(longitude, LONGITUDE_MIN, LONGITUDE_MAX,
                    "location.longitude", "must be between -180 and 180", errors);
        }
    }

    private static void validateCoordinateValue(
            BigDecimal value, BigDecimal min, BigDecimal max,
            String field, String rangeMessage, List<FieldErrorDetail> errors) {
        if (value.compareTo(min) < 0 || value.compareTo(max) > 0) {
            errors.add(fieldError(field, rangeMessage));
            return;
        }
        // BigDecimal cannot represent NaN/Infinity; malformed and non-finite
        // JSON numbers are rejected by Jackson before service invocation. No
        // silent rounding is performed for excessive fractional precision.
        if (value.scale() > COORDINATE_SCALE || value.scale() < -COORDINATE_SCALE) {
            errors.add(fieldError(field,
                    "must have at most " + COORDINATE_SCALE + " fractional digits without numeric overflow"));
        }
    }

    private static void validateCurrency(String code, List<FieldErrorDetail> errors) {
        if (code == null || !code.matches("[A-Z]{3}")) {
            errors.add(fieldError("currencyCode", "must be an uppercase ISO 4217 alpha-3 code"));
            return;
        }
        if (NON_PAYMENT_ISO_CODES.contains(code)) {
            errors.add(fieldError("currencyCode",
                    "must be an active ISO 4217 alpha-3 code"));
            return;
        }
        try {
            Currency currency = Currency.getInstance(code);
            if (!code.equals(currency.getCurrencyCode())
                    || !Currency.getAvailableCurrencies().contains(currency)) {
                errors.add(fieldError("currencyCode",
                        "must be an active ISO 4217 alpha-3 code"));
            }
        } catch (IllegalArgumentException exception) {
            errors.add(fieldError("currencyCode",
                    "must be an active ISO 4217 alpha-3 code"));
        }
    }

    private static void validateDetailShape(
            String categoryName, boolean hasResidential, boolean hasCommercial,
            boolean required) {
        if (CATEGORY_RESIDENTIAL.equals(categoryName)) {
            if (hasCommercial) {
                throw validation("commercialDetails", "is not valid for a RESIDENTIAL property");
            }
            if (required && !hasResidential) {
                throw validation("residentialDetails", "is required for a RESIDENTIAL property");
            }
        } else if (CATEGORY_COMMERCIAL.equals(categoryName)) {
            if (hasResidential) {
                throw validation("residentialDetails", "is not valid for a COMMERCIAL property");
            }
            if (required && !hasCommercial) {
                throw validation("commercialDetails", "is required for a COMMERCIAL property");
            }
        } else {
            throw validation("categoryId", "is not a supported property category");
        }
    }

    private static void validateAmenityIds(
            List<UUID> amenityIds, List<FieldErrorDetail> errors) {
        if (amenityIds == null) {
            return;
        }
        if (amenityIds.stream().anyMatch(Objects::isNull)) {
            errors.add(fieldError("amenityIds", "must not contain null values"));
        }
        if (amenityIds.size() > MAX_AMENITY_IDS) {
            errors.add(fieldError("amenityIds", "must contain at most " + MAX_AMENITY_IDS + " IDs"));
        }
    }

    /**
     * Applies the approved query-abuse limits from SECURITY_ARCHITECTURE.md §11.10
     * to public discovery. The same keyword cap is applied to the administrative
     * list so both keyword-driven endpoints share one input boundary.
     */
    private static void validateQueryAbuseLimits(String keyword, List<UUID> amenityIds) {
        List<FieldErrorDetail> errors = new ArrayList<>();
        validateKeywordLength(keyword, errors);
        validateAmenityIds(amenityIds, errors);
        throwIfInvalid(errors);
    }

    private static void validateKeywordLength(String keyword) {
        List<FieldErrorDetail> errors = new ArrayList<>();
        validateKeywordLength(keyword, errors);
        throwIfInvalid(errors);
    }

    private static void validateKeywordLength(String keyword, List<FieldErrorDetail> errors) {
        requireFilterText(keyword, "keyword");
        if (keyword != null && keyword.trim().length() > MAX_KEYWORD_LENGTH) {
            errors.add(fieldError("keyword",
                    "must be at most " + MAX_KEYWORD_LENGTH + " characters"));
        }
    }

    private static void validateRange(
            Comparable<?> min, Comparable<?> max, String minField, String maxField) {
        if (min != null && max != null && compare(min, max) > 0) {
            throw validation(minField, "must be less than or equal to " + maxField);
        }
    }

    private static void requireFilterText(String value, String field) {
        if (value != null && value.indexOf('\0') >= 0) {
            throw validation(field, "must not contain a null character");
        }
    }

    private static void validateGeographicBounds(GeographicBounds bounds) {
        if (bounds == null) {
            return; // Ordinary non-geographic discovery remains valid.
        }
        List<FieldErrorDetail> errors = new ArrayList<>();
        BigDecimal minLatitude = bounds.minLatitude();
        BigDecimal maxLatitude = bounds.maxLatitude();
        BigDecimal minLongitude = bounds.minLongitude();
        BigDecimal maxLongitude = bounds.maxLongitude();

        requireGeographicBound(minLatitude, "minLatitude", errors);
        requireGeographicBound(maxLatitude, "maxLatitude", errors);
        requireGeographicBound(minLongitude, "minLongitude", errors);
        requireGeographicBound(maxLongitude, "maxLongitude", errors);

        if (minLatitude != null) {
            checkGeographicRange(minLatitude, LATITUDE_MIN, LATITUDE_MAX, "minLatitude", errors);
        }
        if (maxLatitude != null) {
            checkGeographicRange(maxLatitude, LATITUDE_MIN, LATITUDE_MAX, "maxLatitude", errors);
        }
        if (minLongitude != null) {
            checkGeographicRange(minLongitude, LONGITUDE_MIN, LONGITUDE_MAX, "minLongitude", errors);
        }
        if (maxLongitude != null) {
            checkGeographicRange(maxLongitude, LONGITUDE_MIN, LONGITUDE_MAX, "maxLongitude", errors);
        }
        if (minLatitude != null && maxLatitude != null && minLatitude.compareTo(maxLatitude) > 0) {
            errors.add(fieldError("minLatitude", "must be less than or equal to maxLatitude"));
        }
        if (minLongitude != null && maxLongitude != null && minLongitude.compareTo(maxLongitude) > 0) {
            // Antimeridian-crossing viewports are not supported in Stage 4.1;
            // callers can split a wrapped viewport into two requests.
            errors.add(fieldError("minLongitude", "must be less than or equal to maxLongitude"));
        }
        throwIfInvalid(errors);
    }

    private static void requireGeographicBound(
            BigDecimal value, String field, List<FieldErrorDetail> errors) {
        if (value == null) {
            errors.add(fieldError(field,
                    "is required when any geographic bound is supplied"));
        }
    }

    private static void checkGeographicRange(
            BigDecimal value, BigDecimal min, BigDecimal max,
            String field, List<FieldErrorDetail> errors) {
        if (value.compareTo(min) < 0 || value.compareTo(max) > 0) {
            errors.add(fieldError(field, "must be between " + min + " and " + max));
        }
    }

    private static void validatePriceFilter(BigDecimal value, String field) {
        if (value == null) {
            return;
        }
        // PostgreSQL numeric parameter limits also apply to comparison operands.
        if (value.signum() < 0 || (long) value.precision() - value.scale() > 131_072
                || value.scale() > 16_383) {
            throw validation(field, "must be a nonnegative decimal within the supported range");
        }
    }

    private static void validateBedroomFilter(Integer value, String field) {
        if (value != null && (value < 0 || value > Short.MAX_VALUE)) {
            throw validation(field, "must be between 0 and " + Short.MAX_VALUE);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static int compare(Comparable<?> first, Comparable<?> second) {
        return ((Comparable) first).compareTo(second);
    }

    private static void requirePresent(boolean present, String field,
            List<FieldErrorDetail> errors) {
        if (!present) {
            errors.add(fieldError(field, "is required for a full replacement"));
        }
    }

    private static void throwIfInvalid(List<FieldErrorDetail> errors) {
        if (!errors.isEmpty()) {
            throw new ApiException(
                    ErrorCode.VALIDATION_ERROR,
                    ErrorCode.VALIDATION_ERROR.defaultMessage(),
                    errors);
        }
    }

    private User requireActiveAgent(UUID agentId) {
        // Role transitions use the same row lock before checking assignments.
        User agent = userRepository.findByIdForUpdate(agentId)
                .orElseThrow(() -> notFound("primaryAgentId"));
        if (agent.getRole() == null
                || !ROLE_AGENT.equals(agent.getRole().getName())
                || agent.getAccountStatus() != AccountStatus.ACTIVE) {
            throw validation("primaryAgentId", "must reference an ACTIVE user with the AGENT role");
        }
        return agent;
    }

    private static boolean isAssigned(Property property, UUID accountId) {
        return property.getPrimaryAgent() != null
                && accountId.equals(property.getPrimaryAgent().getId());
    }

    private static PropertyStatus parseLifecycleStatus(PropertyStatusChangeRequest request) {
        if (request == null || request.getStatus() == null || request.getStatus().isBlank()) {
            throw validation("status", "is required");
        }
        String raw = request.getStatus().trim();
        PropertyStatus target;
        try {
            target = PropertyStatus.valueOf(raw);
        } catch (IllegalArgumentException exception) {
            throw validation("status", "must be a supported property status");
        }
        if (target == PropertyStatus.ARCHIVED) {
            throw validation("status", "use the archive endpoint instead");
        }
        return target;
    }

    private static void validateTransition(
            Property property, PropertyStatus target, AuthenticatedAccount actor) {
        PropertyStatus from = property.getStatus();
        if (from == PropertyStatus.ARCHIVED) {
            throw conflict("Archived properties cannot change status");
        }
        if (from == target) {
            throw conflict("Property is already in the requested status");
        }
        boolean reopeningCompleted = (from == PropertyStatus.SOLD || from == PropertyStatus.RENTED)
                && target == PropertyStatus.PUBLISHED;
        if (reopeningCompleted && actor.role() != PlatformRole.ADMIN) {
            throw new ApiException(ErrorCode.FORBIDDEN,
                    "Only an administrator may reopen a completed listing");
        }
        if (!ALLOWED_TRANSITIONS.getOrDefault(from, Set.of()).contains(target)) {
            throw conflict("Illegal property status transition");
        }
        if (target == PropertyStatus.SOLD && property.getListingType() != ListingType.SALE) {
            throw validation("status", "SOLD requires a SALE listing");
        }
        if (target == PropertyStatus.RENTED && property.getListingType() != ListingType.RENT) {
            throw validation("status", "RENTED requires a RENT listing");
        }
    }

    private void requirePublicationPrerequisites(Property property) {
        List<FieldErrorDetail> errors = new ArrayList<>();
        validateText(property.getTitle(), "title", 200, errors);
        validateText(property.getDescription(), "description", 10000, errors);
        if (property.getListingType() != ListingType.SALE
                && property.getListingType() != ListingType.RENT) {
            errors.add(fieldError("listingType", "must be SALE or RENT"));
        }
        if (property.getPrice() == null || property.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
            errors.add(fieldError("price", "must be greater than zero"));
        }
        validateCurrency(property.getCurrencyCode(), errors);
        validateText(property.getCity(), "city", 100, errors);
        validateText(property.getState(), "state", 100, errors);
        validateText(property.getCountry(), "country", 100, errors);
        validateCoordinatePair(property.getLatitude(), property.getLongitude(), errors);

        PropertyCategory category = property.getCategory();
        PropertySubtype subtype = property.getSubtype();
        boolean pairValid = category != null && subtype != null
                && subtypeRepository.findByIdAndCategory_Id(subtype.getId(), category.getId())
                        .isPresent();
        if (!pairValid) {
            errors.add(fieldError("subtypeId", "must belong to the selected category"));
        }
        String categoryName = category == null ? null : category.getName();
        if (CATEGORY_RESIDENTIAL.equals(categoryName)) {
            if (!residentialDetailsRepository.existsById(property.getId())
                    || commercialDetailsRepository.existsById(property.getId())) {
                errors.add(fieldError("residentialDetails",
                        "exactly one matching RESIDENTIAL detail row is required"));
            }
        } else if (CATEGORY_COMMERCIAL.equals(categoryName)) {
            if (!commercialDetailsRepository.existsById(property.getId())
                    || residentialDetailsRepository.existsById(property.getId())) {
                errors.add(fieldError("commercialDetails",
                        "exactly one matching COMMERCIAL detail row is required"));
            }
        } else {
            errors.add(fieldError("categoryId", "is not a supported property category"));
        }

        User agent = property.getPrimaryAgent();
        boolean activeAgent = agent != null && agent.getRole() != null
                && ROLE_AGENT.equals(agent.getRole().getName())
                && agent.getAccountStatus() == AccountStatus.ACTIVE;
        if (!activeAgent) {
            errors.add(fieldError("primaryAgentId", "must reference an ACTIVE AGENT"));
        }

        int imageCount = imageRepository.countByProperty_Id(property.getId());
        int primaryCount = imageRepository.findByProperty_IdAndIsPrimaryTrue(property.getId()).size();
        if (imageCount == 0) {
            errors.add(fieldError("images", "at least one image is required"));
        }
        if (primaryCount != 1) {
            errors.add(fieldError("images", "exactly one primary image is required"));
        }
        if (!errors.isEmpty()) {
            throw new ApiException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Property publication prerequisites are not satisfied",
                    errors);
        }
    }

    private void applyLifecycleStatus(
            Property property, PropertyStatus target, AuthenticatedAccount actor) {
        if (target == PropertyStatus.PUBLISHED) {
            property.setPublishedAt(Instant.now());
        }
        property.setStatus(target);
        property.setUpdatedBy(referenceUser(actor.id()));
    }

    private static String auditStatus(PropertyStatus status) {
        return status == null ? "UNKNOWN" : status.name();
    }

    private static String auditResult(ApiException exception) {
        return switch (exception.getErrorCode()) {
            case FORBIDDEN -> "FORBIDDEN";
            case CONFLICT -> "CONFLICT";
            case VALIDATION_ERROR -> "VALIDATION_ERROR";
            case UNPROCESSABLE_ENTITY -> "UNPROCESSABLE_ENTITY";
            case NOT_FOUND -> "NOT_FOUND";
            default -> "REJECTED";
        };
    }

    private static void rejectArchived(AuthenticatedAccount actor, Property property) {
        if (property.getStatus() != PropertyStatus.ARCHIVED) {
            return;
        }
        if (actor.role() == PlatformRole.AGENT) {
            throw new ApiException(ErrorCode.FORBIDDEN,
                    "Archived properties cannot be modified by agents");
        }
        throw conflict("Archived properties cannot be modified");
    }

    private Property requireProperty(UUID propertyId) {
        return propertyRepository.findById(propertyId).orElseThrow(PropertyService::notFound);
    }

    private User referenceUser(UUID userId) {
        return userRepository.getReferenceById(userId);
    }

    private String generateSlug(String title) {
        String base = title.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (base.isEmpty()) {
            base = "property";
        }
        for (int attempt = 0; attempt < MAX_SLUG_ATTEMPTS; attempt++) {
            String suffix = attempt == 0 ? "" : "-" + attempt;
            String candidate = base;
            if (candidate.length() + suffix.length() > MAX_SLUG_LENGTH) {
                candidate = candidate.substring(0, MAX_SLUG_LENGTH - suffix.length());
                candidate = candidate.replaceAll("-+$", "");
            }
            if (candidate.isEmpty()) {
                candidate = "property";
            }
            candidate = candidate + suffix;
            if (!propertyRepository.existsBySlug(candidate)) {
                return candidate;
            }
        }
        throw conflict("A unique property slug could not be generated");
    }

    private static List<UUID> deduplicateIds(List<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return new ArrayList<>(ids.stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new)));
    }

    private static Pageable pageable(int page, int size, Sort sort) {
        List<FieldErrorDetail> errors = new ArrayList<>();
        if (page < 0) {
            errors.add(fieldError("page", "must be zero or greater"));
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            errors.add(fieldError("size", "must be between 1 and " + MAX_PAGE_SIZE));
        }
        if ((long) page * size > Integer.MAX_VALUE) {
            errors.add(fieldError("page", "offset is too large for the requested size"));
        }
        throwIfInvalid(errors);
        return PageRequest.of(page, size, sort);
    }

    private static Sort publicSort(String sort) {
        String value = sort == null || sort.isBlank() ? "newest" : sort.trim();
        return switch (value) {
            case "newest" -> Sort.by(Sort.Direction.DESC, "createdAt")
                    .and(Sort.by(Sort.Direction.DESC, "id"));
            case "oldest" -> Sort.by(Sort.Direction.ASC, "createdAt")
                    .and(Sort.by(Sort.Direction.ASC, "id"));
            case "price_asc" -> Sort.by(Sort.Direction.ASC, "price")
                    .and(Sort.by(Sort.Direction.ASC, "id"));
            case "price_desc" -> Sort.by(Sort.Direction.DESC, "price")
                    .and(Sort.by(Sort.Direction.DESC, "id"));
            default -> throw validation("sort",
                    "must be one of newest, oldest, price_asc, price_desc");
        };
    }

    private static PropertyStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return PropertyStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw validation("status", "must be a supported property status");
        }
    }

    private static ListingType parseListingType(String listingType) {
        if (listingType == null || listingType.isBlank()) {
            return null;
        }
        try {
            return ListingType.valueOf(listingType.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw validation("listingType", "must be SALE or RENT");
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String trimRequired(String value) {
        return value == null ? null : value.trim();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static FieldErrorDetail fieldError(String field, String message) {
        return new FieldErrorDetail(field, message);
    }

    private static ApiException notFound() {
        return new ApiException(ErrorCode.NOT_FOUND);
    }

    private static ApiException notFound(String field) {
        return new ApiException(
                ErrorCode.NOT_FOUND,
                ErrorCode.NOT_FOUND.defaultMessage(),
                List.of(fieldError(field, "was not found")));
    }

    private static ApiException validation(String field, String message) {
        return new ApiException(
                ErrorCode.VALIDATION_ERROR,
                ErrorCode.VALIDATION_ERROR.defaultMessage(),
                List.of(fieldError(field, message)));
    }

    private static ApiException conflict(String message) {
        return new ApiException(ErrorCode.CONFLICT, message);
    }
}
