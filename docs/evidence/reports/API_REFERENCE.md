# EstateVista REST and WebSocket reference

**60 explicitly mapped REST operations**. Counts treat each HTTP method and path pair separately. Separately, Actuator exposes health at GET /actuator/health and ApiErrorController maps the configurable error dispatch (default /error). Static document routing and the WebSocket upgrade are excluded.
REST success may use ApiResponse or a dedicated paginated/read model. Failures use ApiErrorResponse through security handlers, exception advice and error dispatch. Treat 401 as missing/invalid session and 403 as a denied authorization or CSRF policy. Other domain failures may include 400, 404, 409 or 429. The controller signatures and DTO constraints below preserve exact parameter names, types, defaults and validation annotations. The SecurityConfig filter chain, resource policies and services govern access together.

## AccountActivationController

Source: `backend/src/main/java/com/estatevista/admin/controller/AccountActivationController.java`.

### POST /api/v1/auth/reset-password

- Handler and purpose: `activate` (near line 34).
- Access: Public activation, valid one-time token.
- Request and server-bound arguments: ` @Valid @RequestBody ResetPasswordRequest request`.
- Response type: `ResponseEntity<ApiResponse<Void>>`.
- Delegation: `activationService.activate`.

## AdminUserController

Source: `backend/src/main/java/com/estatevista/admin/controller/AdminUserController.java`.

### GET /api/v1/admin/users

- Handler and purpose: `list` (near line 54).
- Access: Administrator, with owner checks for privileged actions and target restrictions.
- Request and server-bound arguments: ` Authentication authentication, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String q, @RequestParam(required = false) String role, @RequestParam(required = false) AccountStatus status`.
- Response type: `ResponseEntity<PagedResponse<ManagedAccountResponse>>`.

### POST /api/v1/admin/users

- Handler and purpose: `create` (near line 66).
- Access: Administrator, with owner checks for privileged actions and target restrictions.
- Request and server-bound arguments: ` Authentication authentication, @Valid @RequestBody CreateManagedAccountRequest request`.
- Response type: `ResponseEntity<ApiResponse<ManagedAccountCreatedResponse>>`.

### GET /api/v1/admin/users/{userId}

- Handler and purpose: `get` (near line 77).
- Access: Administrator, with owner checks for privileged actions and target restrictions.
- Request and server-bound arguments: ` Authentication authentication, @PathVariable UUID userId`.
- Response type: `ResponseEntity<ApiResponse<ManagedAccountResponse>>`.

### PATCH /api/v1/admin/users/{userId}

- Handler and purpose: `updateProfile` (near line 86).
- Access: Administrator, with owner checks for privileged actions and target restrictions.
- Request and server-bound arguments: ` Authentication authentication, @PathVariable UUID userId, @Valid @RequestBody UpdateManagedAccountRequest request`.
- Response type: `ResponseEntity<ApiResponse<ManagedAccountResponse>>`.

### PATCH /api/v1/admin/users/{userId}/status

- Handler and purpose: `changeStatus` (near line 99).
- Access: Administrator, with owner checks for privileged actions and target restrictions.
- Request and server-bound arguments: ` Authentication authentication, @PathVariable UUID userId, @Valid @RequestBody ChangeAccountStatusRequest request`.
- Response type: `ResponseEntity<ApiResponse<ManagedAccountResponse>>`.

### PATCH /api/v1/admin/users/{userId}/role

- Handler and purpose: `changeRole` (near line 112).
- Access: Administrator, with owner checks for privileged actions and target restrictions.
- Request and server-bound arguments: ` Authentication authentication, @PathVariable UUID userId, @Valid @RequestBody ChangeAccountRoleRequest request`.
- Response type: `ResponseEntity<ApiResponse<ManagedAccountResponse>>`.

### PATCH /api/v1/admin/users/{userId}/owner

- Handler and purpose: `changeOwner` (near line 124).
- Access: Administrator, with owner checks for privileged actions and target restrictions.
- Request and server-bound arguments: ` Authentication authentication, @PathVariable UUID userId, @Valid @RequestBody ChangeOwnerCapabilityRequest request`.
- Response type: `ResponseEntity<ApiResponse<ManagedAccountResponse>>`.

### POST /api/v1/admin/users/{userId}/activation

- Handler and purpose: `reissueActivation` (near line 136).
- Access: Administrator, with owner checks for privileged actions and target restrictions.
- Request and server-bound arguments: ` Authentication authentication, @PathVariable UUID userId, @Valid @RequestBody com.estatevista.admin.dto.ReissueActivationRequest request`.
- Response type: `ResponseEntity<ApiResponse<ManagedAccountCreatedResponse>>`.

## AuthController

Source: `backend/src/main/java/com/estatevista/auth/AuthController.java`.

### POST /api/v1/auth/register

- Handler and purpose: `register` (near line 106).
- Access: Public.
- Request and server-bound arguments: ` @Valid @RequestBody RegisterRequest request, HttpServletRequest httpRequest`.
- Response type: `ResponseEntity<ApiResponse<RegisteredUserResponse>>`.
- Delegation: `rateLimitService.acquire`, `authService.register`, `auditEventService.recordRegistration`.

### GET /api/v1/auth/csrf

- Handler and purpose: `csrf` (near line 124).
- Access: Public.
- Request and server-bound arguments: `CsrfToken csrfToken`.
- Response type: `ResponseEntity<ApiResponse<Void>>`.

### POST /api/v1/auth/login

- Handler and purpose: `login` (near line 134).
- Access: Public.
- Request and server-bound arguments: ` @Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse, CsrfToken csrfToken`.
- Response type: `ResponseEntity<ApiResponse<AuthenticatedUserResponse>>`.
- Delegation: `rateLimitService.acquire`, `authService.authenticate`, `auditEventService.recordLoginFailure`, `rateLimitService.reset`, `auditEventService.recordLoginSuccess`.

### GET /api/v1/auth/me

- Handler and purpose: `currentUser` (near line 212).
- Access: Signed-in account.
- Request and server-bound arguments: ` Authentication authentication, CsrfToken csrfToken`.
- Response type: `ResponseEntity<ApiResponse<AuthenticatedUserResponse>>`.
- Delegation: `authService.currentUser`.

### POST /api/v1/auth/logout

- Handler and purpose: `logout` (near line 226).
- Access: Signed-in account.
- Request and server-bound arguments: `HttpServletRequest request`.
- Response type: `ResponseEntity<ApiResponse<Object>>`.
- Delegation: `auditEventService.recordLogout`.

## ConversationController

Source: `backend/src/main/java/com/estatevista/chat/controller/ConversationController.java`.

### POST /api/v1/properties/{propertyId}/conversations

- Handler and purpose: `getOrCreate` (near line 50).
- Access: Buyer, eligible listing.
- Request and server-bound arguments: ` Authentication authentication, @PathVariable UUID propertyId, @RequestBody(required = false) ConversationCreateRequest request`.
- Response type: `ResponseEntity<ApiResponse<ConversationResponse>>`.

### GET /api/v1/conversations

- Handler and purpose: `list` (near line 65).
- Access: Buyer/agent participant.
- Request and server-bound arguments: `Authentication authentication`.
- Response type: `ResponseEntity<ApiResponse<List<ConversationResponse>>>`.

### GET /api/v1/conversations/{conversationId}

- Handler and purpose: `detail` (near line 72).
- Access: Buyer/agent participant.
- Request and server-bound arguments: ` Authentication authentication, @PathVariable UUID conversationId`.
- Response type: `ResponseEntity<ApiResponse<ConversationResponse>>`.

### GET /api/v1/conversations/{conversationId}/messages

- Handler and purpose: `history` (near line 81).
- Access: Buyer/agent participant.
- Request and server-bound arguments: ` Authentication authentication, @PathVariable UUID conversationId, @RequestParam(name = "limit", defaultValue = "30") int limit, @RequestParam(name = "before", required = false) String before, @RequestParam(name = "after", required = false) String after`.
- Response type: `ResponseEntity<MessagePageResponse>`.

### PATCH /api/v1/conversations/{conversationId}/read-state

- Handler and purpose: `updateReadState` (near line 93).
- Access: Buyer/agent participant.
- Request and server-bound arguments: ` Authentication authentication, @PathVariable UUID conversationId, @Valid @RequestBody ReadStatePatchRequest request`.
- Response type: `ResponseEntity<ApiResponse<ConversationResponse>>`.

## HealthController

Source: `backend/src/main/java/com/estatevista/common/health/HealthController.java`.

### GET /api/v1/health

- Handler and purpose: `health` (near line 16).
- Access: Public.
- Request and server-bound arguments: `None`.
- Response type: `HealthResponse`.

## DashboardController

Source: `backend/src/main/java/com/estatevista/dashboard/controller/DashboardController.java`.

### GET /api/v1/dashboard/buyer

- Handler and purpose: `buyer` (near line 31).
- Access: Buyer.
- Request and server-bound arguments: `Authentication authentication`.
- Response type: `ResponseEntity<ApiResponse<BuyerDashboardResponse>>`.
- Delegation: `dashboardService.buyerDashboard`.

### GET /api/v1/dashboard/agent

- Handler and purpose: `agent` (near line 38).
- Access: Agent.
- Request and server-bound arguments: `Authentication authentication`.
- Response type: `ResponseEntity<ApiResponse<AgentDashboardResponse>>`.
- Delegation: `dashboardService.agentDashboard`.

### GET /api/v1/dashboard/admin

- Handler and purpose: `admin` (near line 45).
- Access: Admin.
- Request and server-bound arguments: `Authentication authentication`.
- Response type: `ResponseEntity<ApiResponse<AdminDashboardResponse>>`.
- Delegation: `dashboardService.adminDashboard`.

## FavoriteController

Source: `backend/src/main/java/com/estatevista/favorite/controller/FavoriteController.java`.

### POST /api/v1/favorites/{propertyId}

- Handler and purpose: `add` (near line 38).
- Access: Buyer, own favorites.
- Request and server-bound arguments: ` Authentication authentication, @PathVariable UUID propertyId`.
- Response type: `ResponseEntity<ApiResponse<FavoriteMutationResponse>>`.

### DELETE /api/v1/favorites/{propertyId}

- Handler and purpose: `remove` (near line 48).
- Access: Buyer, own favorites.
- Request and server-bound arguments: ` Authentication authentication, @PathVariable UUID propertyId`.
- Response type: `ResponseEntity<Void>`.

### GET /api/v1/favorites

- Handler and purpose: `list` (near line 57).
- Access: Buyer, own favorites.
- Request and server-bound arguments: ` Authentication authentication, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "12") int size, @RequestParam(name = "sort", required = false) String sort`.
- Response type: `ResponseEntity<PagedResponse<FavoriteListResponse>>`.

### GET /api/v1/favorites/status

- Handler and purpose: `batchStatus` (near line 70).
- Access: Buyer, own favorites.
- Request and server-bound arguments: ` Authentication authentication, @RequestParam(name = "propertyIds", required = false) String propertyIds`.
- Response type: `ResponseEntity<ApiResponse<BatchFavoriteStatusResponse>>`.

### GET /api/v1/favorites/{propertyId}/status

- Handler and purpose: `status` (near line 76).
- Access: Buyer, own favorites.
- Request and server-bound arguments: ` Authentication authentication, @PathVariable UUID propertyId`.
- Response type: `ResponseEntity<ApiResponse<FavoriteStatusResponse>>`.

## InquiryController

Source: `backend/src/main/java/com/estatevista/inquiry/controller/InquiryController.java`.

### POST /api/v1/properties/{propertyId}/inquiries

- Handler and purpose: `submit` (near line 40).
- Access: Buyer.
- Request and server-bound arguments: ` Authentication authentication, @PathVariable UUID propertyId, @Valid @RequestBody InquirySubmitRequest request`.
- Response type: `ResponseEntity<ApiResponse<InquirySubmissionResponse>>`.

### GET /api/v1/inquiries/me

- Handler and purpose: `listOwn` (near line 52).
- Access: Buyer.
- Request and server-bound arguments: ` Authentication authentication, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size, @RequestParam(name = "sort", required = false) String sort, @RequestParam(name = "status", required = false) String status`.
- Response type: `ResponseEntity<PagedResponse<InquiryListItemResponse>>`.

### GET /api/v1/inquiries/{inquiryId}

- Handler and purpose: `getDetail` (near line 64).
- Access: Owning buyer, assigned agent or administrator.
- Request and server-bound arguments: ` Authentication authentication, @PathVariable UUID inquiryId`.
- Response type: `ResponseEntity<ApiResponse<InquiryDetailResponse>>`.

### GET /api/v1/agents/me/inquiries

- Handler and purpose: `listAssigned` (near line 75).
- Access: Assigned agent.
- Request and server-bound arguments: ` Authentication authentication, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size, @RequestParam(name = "sort", required = false) String sort, @RequestParam(name = "status", required = false) String status`.
- Response type: `ResponseEntity<PagedResponse<InquiryListItemResponse>>`.

### GET /api/v1/admin/inquiries

- Handler and purpose: `listForAdmin` (near line 88).
- Access: Administrator.
- Request and server-bound arguments: ` Authentication authentication, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size, @RequestParam(name = "sort", required = false) String sort, @RequestParam(name = "status", required = false) String status`.
- Response type: `ResponseEntity<PagedResponse<InquiryListItemResponse>>`.

### PATCH /api/v1/inquiries/{inquiryId}/status

- Handler and purpose: `changeStatus` (near line 101).
- Access: Assigned agent or administrator, transition rules.
- Request and server-bound arguments: ` Authentication authentication, @PathVariable UUID inquiryId, @Valid @RequestBody InquiryStatusPatchRequest request`.
- Response type: `ResponseEntity<ApiResponse<InquiryDetailResponse>>`.

## NotificationController

Source: `backend/src/main/java/com/estatevista/notification/controller/NotificationController.java`.

### GET /api/v1/notifications

- Handler and purpose: `list` (near line 38).
- Access: Signed-in account, own data.
- Request and server-bound arguments: ` Authentication authentication, @RequestParam(name = "page", defaultValue = "0") int page, @RequestParam(name = "size", defaultValue = "20") int size, @RequestParam(name = "isRead", required = false) Boolean isRead`.
- Response type: `ResponseEntity<NotificationPageResponse>`.

### GET /api/v1/notifications/unread-count

- Handler and purpose: `unreadCount` (near line 49).
- Access: Signed-in account, own data.
- Request and server-bound arguments: ` Authentication authentication`.
- Response type: `ResponseEntity<ApiResponse<NotificationCountResponse>>`.

### PATCH /api/v1/notifications/read-all

- Handler and purpose: `markAllRead` (near line 57).
- Access: Signed-in account, own data.
- Request and server-bound arguments: ` Authentication authentication`.
- Response type: `ResponseEntity<ApiResponse<BulkReadResponse>>`.

### PATCH /api/v1/notifications/{notificationId}/read

- Handler and purpose: `markRead` (near line 65).
- Access: Signed-in account, own data.
- Request and server-bound arguments: ` Authentication authentication, @PathVariable UUID notificationId`.
- Response type: `ResponseEntity<ApiResponse<NotificationResponse>>`.

## PropertyImageController

Source: `backend/src/main/java/com/estatevista/property/image/PropertyImageController.java`.

### POST /api/v1/properties/{propertyId}/images

- Handler and purpose: `upload` (near line 52).
- Access: Administrator or assigned agent, property and status rules.
- Request and server-bound arguments: ` @PathVariable UUID propertyId, Authentication authentication, HttpServletRequest request, @RequestPart("file") MultipartFile file, @RequestParam(required = false) String altText, @RequestParam(required = false) Boolean isPrimary, @RequestParam(required = false) Integer sortOrder`.
- Response type: `ResponseEntity<ApiResponse<PropertyImageResponse>>`.

### GET /api/v1/properties/{propertyId}/images

- Handler and purpose: `list` (near line 70).
- Access: Public for visible images, management visibility scoped.
- Request and server-bound arguments: ` @PathVariable UUID propertyId, Authentication authentication`.
- Response type: `ResponseEntity<ApiResponse<List<PropertyImageResponse>>>`.

### PATCH /api/v1/properties/{propertyId}/images/{imageId}

- Handler and purpose: `updateMetadata` (near line 76).
- Access: Administrator or assigned agent, property and status rules.
- Request and server-bound arguments: ` @PathVariable UUID propertyId, @PathVariable UUID imageId, Authentication authentication, @Valid @RequestBody ImageMetadataUpdateRequest request`.
- Response type: `ResponseEntity<ApiResponse<PropertyImageResponse>>`.

### PATCH /api/v1/properties/{propertyId}/images/{imageId}/primary

- Handler and purpose: `setPrimary` (near line 87).
- Access: Administrator or assigned agent, property and status rules.
- Request and server-bound arguments: ` @PathVariable UUID propertyId, @PathVariable UUID imageId, Authentication authentication`.
- Response type: `ResponseEntity<ApiResponse<List<PropertyImageResponse>>>`.

### DELETE /api/v1/properties/{propertyId}/images/{imageId}

- Handler and purpose: `delete` (near line 96).
- Access: Administrator or assigned agent, property and status rules.
- Request and server-bound arguments: ` @PathVariable UUID propertyId, @PathVariable UUID imageId, Authentication authentication`.
- Response type: `ResponseEntity<Void>`.

## PropertyController

Source: `backend/src/main/java/com/estatevista/property/PropertyController.java`.

### POST /api/v1/properties

- Handler and purpose: `create` (near line 52).
- Access: Administrator.
- Request and server-bound arguments: ` Authentication authentication, @Valid @RequestBody CreatePropertyRequest request`.
- Response type: `ResponseEntity<ApiResponse<PropertyDetailResponse>>`.

### GET /api/v1/properties/{propertyId}

- Administrators and assigned agents can also retrieve eligible management details for nonpublished listings. Other callers receive only published detail.
- Handler and purpose: `get` (near line 67).
- Access: Public, published discovery.
- Request and server-bound arguments: ` @PathVariable UUID propertyId, Authentication authentication`.
- Response type: `ResponseEntity<ApiResponse<PropertyDetailResponse>>`.

### GET /api/v1/properties

- Handler and purpose: `search` (near line 74).
- Access: Public, published discovery.
- Request and server-bound arguments: ` @RequestParam(required = false) String keyword, @RequestParam(required = false) UUID categoryId, @RequestParam(required = false) UUID subtypeId, @RequestParam(required = false) String listingType, @RequestParam(required = false) BigDecimal minPrice, @RequestParam(required = false) BigDecimal maxPrice, @RequestParam(required = false) String city, @RequestParam(required = false) String locality, @RequestParam(required = false) Integer minBedrooms, @RequestParam(required = false) Integer maxBedrooms, @RequestParam(required = false) List<UUID> amenityIds, @RequestParam(required = false) String sort, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = PUBLIC_DEFAULT_SIZE) int size`.
- Response type: `ResponseEntity<PagedResponse<PropertySummaryResponse>>`.

### GET /api/v1/properties/recent

- Handler and purpose: `recent` (near line 95).
- Access: Public, published discovery.
- Request and server-bound arguments: ` @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = PUBLIC_DEFAULT_SIZE) int size`.
- Response type: `ResponseEntity<PagedResponse<PropertySummaryResponse>>`.

### GET /api/v1/properties/{propertyId}/related

- Handler and purpose: `related` (near line 102).
- Access: Public, published discovery.
- Request and server-bound arguments: ` @PathVariable UUID propertyId, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = PUBLIC_DEFAULT_SIZE) int size`.
- Response type: `ResponseEntity<PagedResponse<PropertySummaryResponse>>`.

### GET /api/v1/agents/me/properties

- Handler and purpose: `agentProperties` (near line 110).
- Access: Agent, assigned listings.
- Request and server-bound arguments: ` Authentication authentication, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = MANAGEMENT_DEFAULT_SIZE) int size, @RequestParam(required = false) String status`.
- Response type: `ResponseEntity<PagedResponse<PropertySummaryResponse>>`.

### GET /api/v1/admin/properties

- Handler and purpose: `adminProperties` (near line 119).
- Access: Administrator.
- Request and server-bound arguments: ` Authentication authentication, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = MANAGEMENT_DEFAULT_SIZE) int size, @RequestParam(required = false) String status, @RequestParam(required = false) UUID primaryAgentId, @RequestParam(required = false) UUID categoryId, @RequestParam(required = false) String city, @RequestParam(required = false) String keyword`.
- Response type: `ResponseEntity<PagedResponse<PropertySummaryResponse>>`.

### PATCH /api/v1/properties/{propertyId}

- Handler and purpose: `patch` (near line 133).
- Access: Administrator or assigned agent, field and lifecycle restrictions.
- Request and server-bound arguments: ` @PathVariable UUID propertyId, Authentication authentication, @Valid @RequestBody PropertyUpdateRequest request`.
- Response type: `ResponseEntity<ApiResponse<PropertyDetailResponse>>`.

### PUT /api/v1/properties/{propertyId}

- Handler and purpose: `put` (near line 143).
- Access: Administrator or assigned agent, field and lifecycle restrictions.
- Request and server-bound arguments: ` @PathVariable UUID propertyId, Authentication authentication, @Valid @RequestBody PropertyUpdateRequest request`.
- Response type: `ResponseEntity<ApiResponse<PropertyDetailResponse>>`.

### PATCH /api/v1/properties/{propertyId}/status

- Handler and purpose: `changeStatus` (near line 153).
- Access: Administrator or assigned agent, field and lifecycle restrictions.
- Request and server-bound arguments: ` @PathVariable UUID propertyId, Authentication authentication, @Valid @RequestBody PropertyStatusChangeRequest request`.
- Response type: `ResponseEntity<ApiResponse<PropertyDetailResponse>>`.

### DELETE /api/v1/properties/{propertyId}

- Handler and purpose: `archive` (near line 163).
- Access: Administrator.
- Request and server-bound arguments: ` @PathVariable UUID propertyId, Authentication authentication`.
- Response type: `ResponseEntity<ApiResponse<PropertyDetailResponse>>`.

### PATCH /api/v1/admin/properties/{propertyId}/assignment

- Handler and purpose: `reassign` (near line 170).
- Access: Administrator.
- Request and server-bound arguments: ` @PathVariable UUID propertyId, Authentication authentication, @Valid @RequestBody PropertyAssignmentRequest request`.
- Response type: `ResponseEntity<ApiResponse<PropertyDetailResponse>>`.

### GET /api/v1/property-categories

- Handler and purpose: `categories` (near line 180).
- Access: Public, published discovery.
- Request and server-bound arguments: `None`.
- Response type: `ResponseEntity<ApiResponse<List<ReferenceDataResponse>>>`.

### GET /api/v1/property-subtypes

- Handler and purpose: `subtypes` (near line 185).
- Access: Public, published discovery.
- Request and server-bound arguments: ` @RequestParam(required = false) UUID categoryId`.
- Response type: `ResponseEntity<ApiResponse<List<ReferenceDataResponse>>>`.

### GET /api/v1/amenities

- Handler and purpose: `amenities` (near line 191).
- Access: Public, published discovery.
- Request and server-bound arguments: `None`.
- Response type: `ResponseEntity<ApiResponse<List<ReferenceDataResponse>>>`.

## UserController

Source: `backend/src/main/java/com/estatevista/user/UserController.java`.

### GET /api/v1/users/me

- Handler and purpose: `currentUser` (near line 33).
- Access: Signed-in account, own data.
- Request and server-bound arguments: ` Authentication authentication`.
- Response type: `ResponseEntity<ApiResponse<UserProfileResponse>>`.
- Delegation: `userService.getProfile`.

### PATCH /api/v1/users/me

- Handler and purpose: `updateCurrentUser` (near line 41).
- Access: Signed-in account, own data.
- Request and server-bound arguments: ` Authentication authentication, @RequestBody UpdateProfileRequest request`.
- Response type: `ResponseEntity<ApiResponse<UserProfileResponse>>`.
- Delegation: `userService.updateProfile`.

## Payload definitions and validation

Controller annotations apply basic checks. Services also validate lifecycle eligibility and cross-field consistency. DTO excerpts show the serialized contracts and field constraints used by the handlers.

### ChangeAccountRoleRequest

`backend/src/main/java/com/estatevista/admin/dto/ChangeAccountRoleRequest.java`

~~~java
public class ChangeAccountRoleRequest {

    @NotBlank(message = "must not be blank")
    @Size(max = 30, message = "must be at most 30 characters")
    private String role;

    @NotBlank(message = "must not be blank")
    @Size(max = 200, message = "must be at most 200 characters")
    private String currentPassword;

    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public ChangeAccountRoleRequest() {
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getCurrentPassword() {
        return currentPassword;
    }

    public void setCurrentPassword(String currentPassword) {
        this.currentPassword = currentPassword;
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public Map<String, Object> unknownFields() {
        return java.util.Collections.unmodifiableMap(unknownFields);
    }
}
~~~

### ChangeAccountStatusRequest

`backend/src/main/java/com/estatevista/admin/dto/ChangeAccountStatusRequest.java`

~~~java
public class ChangeAccountStatusRequest {

    @NotBlank(message = "must not be blank")
    @Size(max = 30, message = "must be at most 30 characters")
    private String status;

    @NotBlank(message = "must not be blank")
    @Size(max = 200, message = "must be at most 200 characters")
    private String currentPassword;

    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public ChangeAccountStatusRequest() {
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getCurrentPassword() {
        return currentPassword;
    }

    public void setCurrentPassword(String currentPassword) {
        this.currentPassword = currentPassword;
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public Map<String, Object> unknownFields() {
        return java.util.Collections.unmodifiableMap(unknownFields);
    }
}
~~~

### ChangeOwnerCapabilityRequest

`backend/src/main/java/com/estatevista/admin/dto/ChangeOwnerCapabilityRequest.java`

~~~java
public class ChangeOwnerCapabilityRequest {

    @NotNull(message = "must not be null")
    private Boolean owner;

    @NotBlank(message = "must not be blank")
    @Size(max = 200, message = "must be at most 200 characters")
    private String currentPassword;

    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public ChangeOwnerCapabilityRequest() {
    }

    public Boolean getOwner() {
        return owner;
    }

    public void setOwner(Boolean owner) {
        this.owner = owner;
    }

    public String getCurrentPassword() {
        return currentPassword;
    }

    public void setCurrentPassword(String currentPassword) {
        this.currentPassword = currentPassword;
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public Map<String, Object> unknownFields() {
        return java.util.Collections.unmodifiableMap(unknownFields);
    }
}
~~~

### CreateManagedAccountRequest

`backend/src/main/java/com/estatevista/admin/dto/CreateManagedAccountRequest.java`

~~~java
public class CreateManagedAccountRequest {

    @NotBlank(message = "must not be blank")
    @Size(max = 30, message = "must be at most 30 characters")
    private String role;

    @NotBlank(message = "must not be blank")
    @Size(max = 100, message = "must be at most 100 characters")
    private String firstName;

    @NotBlank(message = "must not be blank")
    @Size(max = 100, message = "must be at most 100 characters")
    private String lastName;

    @NotBlank(message = "must not be blank")
    @Email(message = "must be a valid email address")
    @Size(max = 255, message = "must be at most 255 characters")
    private String email;

    @Size(max = 20, message = "must be at most 20 characters")
    private String phone;

    @Size(max = 150, message = "must be at most 150 characters")
    private String agencyName;

    @Size(max = 2000, message = "must be at most 2000 characters")
    private String bio;

    @NotBlank(message = "must not be blank")
    @Size(max = 200, message = "must be at most 200 characters")
    private String currentPassword;

    private final Set<String> presentFields = new LinkedHashSet<>();
    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public CreateManagedAccountRequest() {
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
        presentFields.add("role");
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
        presentFields.add("firstName");
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
        presentFields.add("lastName");
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email == null ? null : email.trim();
        presentFields.add("email");
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
        presentFields.add("phone");
    }

    public String getAgencyName() {
        return agencyName;
    }

    public void setAgencyName(String agencyName) {
        this.agencyName = agencyName;
        presentFields.add("agencyName");
    }

    public String getBio() {
        return bio;
    }

    public void setBio(String bio) {
        this.bio = bio;
        presentFields.add("bio");
    }

    public String getCurrentPassword() {
        return currentPassword;
    }

    public void setCurrentPassword(String currentPassword) {
        this.currentPassword = currentPassword;
        presentFields.add("currentPassword");
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public boolean hasField(String field) {
        return presentFields.contains(field);
    }

    public Map<String, Object> unknownFields() {
        return java.util.Collections.unmodifiableMap(unknownFields);
    }
}
~~~

### ManagedAccountCreatedResponse

`backend/src/main/java/com/estatevista/admin/dto/ManagedAccountCreatedResponse.java`

~~~java
public record ManagedAccountCreatedResponse(
        ManagedAccountResponse account,
        String activationToken,
        Instant activationExpiresAt) {

    @Override
    public String toString() {
        return "ManagedAccountCreatedResponse[accountId=" + account.id()
                + ", activationToken=[redacted], activationExpiresAt=" + activationExpiresAt + "]";
    }
}
~~~

### ManagedAccountResponse

`backend/src/main/java/com/estatevista/admin/dto/ManagedAccountResponse.java`

~~~java
public record ManagedAccountResponse(
        UUID id,
        String role,
        String firstName,
        String lastName,
        String email,
        String phone,
        String accountStatus,
        boolean owner,
        String agencyName,
        String bio,
        Instant lastLoginAt,
        Instant createdAt) {
}
~~~

### ReissueActivationRequest

`backend/src/main/java/com/estatevista/admin/dto/ReissueActivationRequest.java`

~~~java
public final class ReissueActivationRequest {

    @NotBlank
    @Size(max = 200)
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String currentPassword;

    @JsonAnySetter
    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public String currentPassword() {
        return currentPassword;
    }

    public Map<String, Object> unknownFields() {
        return unknownFields;
    }
}
~~~

### ResetPasswordRequest

`backend/src/main/java/com/estatevista/admin/dto/ResetPasswordRequest.java`

~~~java
public class ResetPasswordRequest {

    @NotBlank(message = "must not be blank")
    @Size(max = 200, message = "must be at most 200 characters")
    private String token;

    @NotEmpty(message = "must not be empty")
    @ValidPassword
    private String newPassword;

    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public ResetPasswordRequest() {
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token == null ? null : token.trim();
    }

    public String getNewPassword() {
        return newPassword;
    }

    public void setNewPassword(String newPassword) {
        this.newPassword = newPassword;
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public Map<String, Object> unknownFields() {
        return java.util.Collections.unmodifiableMap(unknownFields);
    }
}
~~~

### UpdateManagedAccountRequest

`backend/src/main/java/com/estatevista/admin/dto/UpdateManagedAccountRequest.java`

~~~java
public class UpdateManagedAccountRequest {

    @Size(max = 100, message = "must be at most 100 characters")
    private String firstName;

    @Size(max = 100, message = "must be at most 100 characters")
    private String lastName;

    @Size(max = 20, message = "must be at most 20 characters")
    private String phone;

    @NotBlank(message = "must not be blank")
    @Size(max = 200, message = "must be at most 200 characters")
    private String currentPassword;

    private final Set<String> presentFields = new LinkedHashSet<>();
    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public UpdateManagedAccountRequest() {
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
        presentFields.add("firstName");
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
        presentFields.add("lastName");
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
        presentFields.add("phone");
    }

    public String getCurrentPassword() {
        return currentPassword;
    }

    public void setCurrentPassword(String currentPassword) {
        this.currentPassword = currentPassword;
        presentFields.add("currentPassword");
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public boolean hasField(String field) {
        return presentFields.contains(field);
    }

    public boolean hasAnyProfileUpdate() {
        return presentFields.contains("firstName")
                || presentFields.contains("lastName")
                || presentFields.contains("phone");
    }

    public Map<String, Object> unknownFields() {
        return java.util.Collections.unmodifiableMap(unknownFields);
    }
}
~~~

### AuthenticatedUserResponse

`backend/src/main/java/com/estatevista/auth/dto/AuthenticatedUserResponse.java`

~~~java
public record AuthenticatedUserResponse(
        UUID id,
        String firstName,
        String lastName,
        String email,
        String role,
        String accountStatus,
        @com.fasterxml.jackson.annotation.JsonIgnore long lifecycleRevision) {

    public AuthenticatedUserResponse(UUID id, String firstName, String lastName,
            String email, String role, String accountStatus) {
        this(id, firstName, lastName, email, role, accountStatus, 0);
    }
}
~~~

### LoginRequest

`backend/src/main/java/com/estatevista/auth/dto/LoginRequest.java`

~~~java
public class LoginRequest {

    @NotBlank(message = "must not be blank")
    @Email(message = "must be a valid email address")
    @Size(max = 255, message = "must be at most 255 characters")
    private String email;

    @NotBlank(message = "must not be blank")
    private String password;

    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public LoginRequest() {
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email == null ? null : email.trim();
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public Map<String, Object> unknownFields() {
        return Map.copyOf(unknownFields);
    }
}
~~~

### RegisteredUserResponse

`backend/src/main/java/com/estatevista/auth/dto/RegisteredUserResponse.java`

~~~java
public record RegisteredUserResponse(
        UUID id,
        String firstName,
        String lastName,
        String email,
        String role,
        String accountStatus) {
}
~~~

### RegisterRequest

`backend/src/main/java/com/estatevista/auth/dto/RegisterRequest.java`

~~~java
public class RegisterRequest {

    @NotBlank(message = "must not be blank")
    @Size(max = 100, message = "must be at most 100 characters")
    private String firstName;

    @NotBlank(message = "must not be blank")
    @Size(max = 100, message = "must be at most 100 characters")
    private String lastName;

    @NotBlank(message = "must not be blank")
    @Email(message = "must be a valid email address")
    @Size(max = 255, message = "must be at most 255 characters")
    private String email;

    @NotEmpty(message = "must not be empty")
    @ValidPassword
    private String password;

    @Size(max = 20, message = "must be at most 20 characters")
    private String phone;

    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public RegisterRequest() {
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {




        this.email = email == null ? null : email.trim();
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public Map<String, Object> unknownFields() {
        return Map.copyOf(unknownFields);
    }
}
~~~

### ChatEvent

`backend/src/main/java/com/estatevista/chat/dto/ChatEvent.java`

~~~java
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ChatEvent(
        String type,
        UUID id,
        UUID conversationId,
        UUID senderId,
        String messageType,
        String content,
        UUID idempotencyKey,
        Instant sentAt,
        String reason) {

    public static ChatEvent messageCreated(MessageResponse message) {
        return new ChatEvent(
                "MESSAGE_CREATED",
                message.id(),
                message.conversationId(),
                message.senderId(),
                message.messageType(),
                message.content(),
                message.idempotencyKey(),
                message.sentAt(),
                null);
    }

    public static ChatEvent persistenceAck(MessageResponse message) {


        return new ChatEvent(
                "PERSISTENCE_ACK",
                message.id(),
                message.conversationId(),
                null,
                null,
                null,
                message.idempotencyKey(),
                message.sentAt(),
                null);
    }

    public static ChatEvent error(UUID conversationId, UUID idempotencyKey, String reason) {
        return new ChatEvent(
                "MESSAGE_ERROR",
                null,
                conversationId,
                null,
                null,
                null,
                idempotencyKey,
                null,
                reason);
    }
}
~~~

### ChatSendRequest

`backend/src/main/java/com/estatevista/chat/dto/ChatSendRequest.java`

~~~java
public class ChatSendRequest {

    @NotNull(message = "conversationId must not be null")
    private UUID conversationId;

    @NotBlank(message = "content must not be blank")
    @Size(max = 2000, message = "content must be at most 2000 characters")
    private String content;

    @NotNull(message = "idempotencyKey must not be null")
    private UUID idempotencyKey;

    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public UUID getConversationId() {
        return conversationId;
    }

    public void setConversationId(UUID conversationId) {
        this.conversationId = conversationId;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public UUID getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(UUID idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public Map<String, Object> unknownFields() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(unknownFields));
    }
}
~~~

### ConversationCreateRequest

`backend/src/main/java/com/estatevista/chat/dto/ConversationCreateRequest.java`

~~~java
public class ConversationCreateRequest {

    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public Map<String, Object> unknownFields() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(unknownFields));
    }
}
~~~

### ConversationResponse

`backend/src/main/java/com/estatevista/chat/dto/ConversationResponse.java`

~~~java
public record ConversationResponse(
        UUID conversationId,
        UUID propertyId,
        String propertyTitle,
        String propertyStatus,
        UUID buyerId,
        UUID assignedAgentId,
        long unreadCount,
        UUID lastMessageId,
        Instant lastMessageAt,
        Instant createdAt) {
}
~~~

### MessagePageResponse

`backend/src/main/java/com/estatevista/chat/dto/MessagePageResponse.java`

~~~java
public record MessagePageResponse(boolean success, List<MessageResponse> data, MessagePageMeta meta) {

    public record MessagePageMeta(int limit, String nextCursor, boolean hasMore) {
    }

    public static MessagePageResponse of(
            List<MessageResponse> messages, int limit, String nextCursor, boolean hasMore) {
        return new MessagePageResponse(true, List.copyOf(messages), new MessagePageMeta(limit, nextCursor, hasMore));
    }
}
~~~

### MessageResponse

`backend/src/main/java/com/estatevista/chat/dto/MessageResponse.java`

~~~java
public record MessageResponse(
        UUID id,
        UUID conversationId,
        UUID senderId,
        String messageType,
        String content,
        UUID idempotencyKey,
        Instant sentAt) {
}
~~~

### ReadStatePatchRequest

`backend/src/main/java/com/estatevista/chat/dto/ReadStatePatchRequest.java`

~~~java
public class ReadStatePatchRequest {

    @NotNull(message = "lastReadMessageId must not be null")
    private UUID lastReadMessageId;

    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public UUID getLastReadMessageId() {
        return lastReadMessageId;
    }

    public void setLastReadMessageId(UUID lastReadMessageId) {
        this.lastReadMessageId = lastReadMessageId;
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public Map<String, Object> unknownFields() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(unknownFields));
    }
}
~~~

### ApiResponse

`backend/src/main/java/com/estatevista/common/response/ApiResponse.java`

~~~java
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(boolean success, String message, T data) {

    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(true, null, data);
    }

    public static <T> ApiResponse<T> success(String message, T data) {
        return new ApiResponse<>(true, message, data);
    }
}
~~~

### AdminDashboardResponse

`backend/src/main/java/com/estatevista/dashboard/dto/AdminDashboardResponse.java`

~~~java
public record AdminDashboardResponse(
        AccountSummary accounts,
        PropertySummary properties,
        AdminInquirySummary inquiries,
        List<RecentAuditActivity> recentActivity) {

    
    public record AccountSummary(
            long total,
            Map<String, Long> byRole,
            Map<String, Long> byStatus,
            Map<String, Map<String, Long>> byRoleAndStatus) {
    }

    
    public record PropertySummary(long total, Map<String, Long> byStatus) {
    }
}
~~~

### AdminInquirySummary

`backend/src/main/java/com/estatevista/dashboard/dto/AdminInquirySummary.java`

~~~java
public record AdminInquirySummary(long total, Map<String, Long> byStatus) {
}
~~~

### AgentDashboardResponse

`backend/src/main/java/com/estatevista/dashboard/dto/AgentDashboardResponse.java`

~~~java
public record AgentDashboardResponse(
        AssignedPropertiesSummary assignedProperties,
        InquirySummary inquiries,
        ConversationSummary conversations,
        List<RecentNotificationActivity> recentActivity) {

    
    public record AssignedPropertiesSummary(
            long total, long published, Map<String, Long> byStatus) {
    }
}
~~~

### BuyerDashboardResponse

`backend/src/main/java/com/estatevista/dashboard/dto/BuyerDashboardResponse.java`

~~~java
public record BuyerDashboardResponse(
        SavedPropertiesSummary savedProperties,
        InquirySummary inquiries,
        ConversationSummary conversations,
        List<RecentNotificationActivity> recentActivity) {

    
    public record SavedPropertiesSummary(long total, long published) {
    }
}
~~~

### ConversationSummary

`backend/src/main/java/com/estatevista/dashboard/dto/ConversationSummary.java`

~~~java
public record ConversationSummary(long total, long unreadMessages) {
}
~~~

### InquirySummary

`backend/src/main/java/com/estatevista/dashboard/dto/InquirySummary.java`

~~~java
public record InquirySummary(long total, long active, Map<String, Long> byStatus) {
}
~~~

### RecentAuditActivity

`backend/src/main/java/com/estatevista/dashboard/dto/RecentAuditActivity.java`

~~~java
public record RecentAuditActivity(
        UUID id,
        String action,
        String entityType,
        UUID entityId,
        Instant occurredAt) {
}
~~~

### RecentNotificationActivity

`backend/src/main/java/com/estatevista/dashboard/dto/RecentNotificationActivity.java`

~~~java
public record RecentNotificationActivity(
        UUID id,
        String type,
        String title,
        String resourceType,
        UUID resourceId,
        Instant occurredAt,
        Boolean isRead) {
}
~~~

### BatchFavoriteStatusResponse

`backend/src/main/java/com/estatevista/favorite/dto/BatchFavoriteStatusResponse.java`

~~~java
public record BatchFavoriteStatusResponse(List<FavoriteStatusResponse> favorites) {
}
~~~

### FavoriteListResponse

`backend/src/main/java/com/estatevista/favorite/dto/FavoriteListResponse.java`

~~~java
public record FavoriteListResponse(
        UUID propertyId,
        Instant createdAt,
        Object property) {
}
~~~

### FavoriteMutationResponse

`backend/src/main/java/com/estatevista/favorite/dto/FavoriteMutationResponse.java`

~~~java
public record FavoriteMutationResponse(UUID propertyId, boolean isFavorite) {
}
~~~

### FavoriteStatusResponse

`backend/src/main/java/com/estatevista/favorite/dto/FavoriteStatusResponse.java`

~~~java
public record FavoriteStatusResponse(UUID propertyId, boolean isFavorite) {
}
~~~

### RestrictedFavoritePropertyResponse

`backend/src/main/java/com/estatevista/favorite/dto/RestrictedFavoritePropertyResponse.java`

~~~java
public record RestrictedFavoritePropertyResponse(
        String availability,
        String placeholder) {

    public static RestrictedFavoritePropertyResponse unavailable() {
        return new RestrictedFavoritePropertyResponse(
                "UNAVAILABLE", "Property no longer available");
    }
}
~~~

### InquiryDetailResponse

`backend/src/main/java/com/estatevista/inquiry/dto/InquiryDetailResponse.java`

~~~java
public record InquiryDetailResponse(
        UUID id,
        UUID propertyId,
        String propertyTitle,
        UUID buyerId,
        UUID assignedAgentId,
        String subject,
        String message,
        String status,
        Instant resolvedAt,
        Instant createdAt,
        Instant updatedAt) {
}
~~~

### InquiryListItemResponse

`backend/src/main/java/com/estatevista/inquiry/dto/InquiryListItemResponse.java`

~~~java
public record InquiryListItemResponse(
        UUID id,
        UUID propertyId,
        String propertyTitle,
        UUID buyerId,
        UUID assignedAgentId,
        String subject,
        String status,
        Instant resolvedAt,
        Instant createdAt,
        Instant updatedAt) {
}
~~~

### InquiryStatusPatchRequest

`backend/src/main/java/com/estatevista/inquiry/dto/InquiryStatusPatchRequest.java`

~~~java
public class InquiryStatusPatchRequest {

    @NotBlank(message = "must not be blank")
    @Pattern(
            regexp = "NEW|IN_PROGRESS|RESOLVED|CLOSED",
            message = "must be a supported inquiry status")
    private String status;

    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public Map<String, Object> unknownFields() {


        return Collections.unmodifiableMap(new LinkedHashMap<>(unknownFields));
    }
}
~~~

### InquirySubmissionResponse

`backend/src/main/java/com/estatevista/inquiry/dto/InquirySubmissionResponse.java`

~~~java
public record InquirySubmissionResponse(
        UUID id,
        UUID propertyId,
        String status,
        Instant createdAt) {
}
~~~

### InquirySubmitRequest

`backend/src/main/java/com/estatevista/inquiry/dto/InquirySubmitRequest.java`

~~~java
public class InquirySubmitRequest {

    @Size(max = 200, message = "must be at most 200 characters")
    private String subject;

    @NotBlank(message = "must not be blank")
    @Size(max = 5000, message = "must be at most 5000 characters")
    private String message;

    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        if (subject == null) {
            this.subject = null;
            return;
        }
        String trimmed = subject.trim();
        this.subject = trimmed.isEmpty() ? null : trimmed;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message == null ? null : message.trim();
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public Map<String, Object> unknownFields() {


        return Collections.unmodifiableMap(new LinkedHashMap<>(unknownFields));
    }
}
~~~

### BulkReadResponse

`backend/src/main/java/com/estatevista/notification/dto/BulkReadResponse.java`

~~~java
public record BulkReadResponse(int updatedCount) {
}
~~~

### NotificationCountResponse

`backend/src/main/java/com/estatevista/notification/dto/NotificationCountResponse.java`

~~~java
public record NotificationCountResponse(long count) {
}
~~~

### NotificationPageResponse

`backend/src/main/java/com/estatevista/notification/dto/NotificationPageResponse.java`

~~~java
public record NotificationPageResponse(
        boolean success,
        List<NotificationResponse> data,
        NotificationPageMeta meta) {

    public static NotificationPageResponse of(Page<Notification> page) {
        List<NotificationResponse> data = page.getContent().stream()
                .map(NotificationResponseMapper::toResponse)
                .toList();
        return new NotificationPageResponse(true, data, NotificationPageMeta.from(page));
    }
}
~~~

### NotificationResponse

`backend/src/main/java/com/estatevista/notification/dto/NotificationResponse.java`

~~~java
public record NotificationResponse(
        UUID id,
        String type,
        String title,
        String body,
        String resourceType,
        UUID resourceId,
        Boolean isRead,
        Instant readAt,
        Instant createdAt) {
}
~~~

### AmenityResponse

`backend/src/main/java/com/estatevista/property/dto/AmenityResponse.java`

~~~java
public record AmenityResponse(UUID id, String name) {
}
~~~

### CommercialDetailsRequest

`backend/src/main/java/com/estatevista/property/dto/CommercialDetailsRequest.java`

~~~java
public class CommercialDetailsRequest {

    @Min(0)
    private Short parkingSpaces;

    @Min(0)
    private Short floorNumber;

    @Min(0)
    private Short totalFloors;

    @Min(0)
    private Short washrooms;

    private Boolean powerBackup;

    @Size(max = 255)
    private String suitableFor;

    private final Set<String> presentFields = new LinkedHashSet<>();
    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public CommercialDetailsRequest() {
    }

    public Short getParkingSpaces() {
        return parkingSpaces;
    }

    public void setParkingSpaces(Short parkingSpaces) {
        this.parkingSpaces = parkingSpaces;
        presentFields.add("parkingSpaces");
    }

    public Short getFloorNumber() {
        return floorNumber;
    }

    public void setFloorNumber(Short floorNumber) {
        this.floorNumber = floorNumber;
        presentFields.add("floorNumber");
    }

    public Short getTotalFloors() {
        return totalFloors;
    }

    public void setTotalFloors(Short totalFloors) {
        this.totalFloors = totalFloors;
        presentFields.add("totalFloors");
    }

    public Short getWashrooms() {
        return washrooms;
    }

    public void setWashrooms(Short washrooms) {
        this.washrooms = washrooms;
        presentFields.add("washrooms");
    }

    public Boolean getPowerBackup() {
        return powerBackup;
    }

    public void setPowerBackup(Boolean powerBackup) {
        this.powerBackup = powerBackup;
        presentFields.add("powerBackup");
    }

    public String getSuitableFor() {
        return suitableFor;
    }

    public void setSuitableFor(String suitableFor) {
        this.suitableFor = suitableFor;
        presentFields.add("suitableFor");
    }

    public boolean hasField(String field) {
        return presentFields.contains(field);
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public Map<String, Object> unknownFields() {
        return Map.copyOf(unknownFields);
    }
}
~~~

### CommercialDetailsResponse

`backend/src/main/java/com/estatevista/property/dto/CommercialDetailsResponse.java`

~~~java
public record CommercialDetailsResponse(
        Short parkingSpaces,
        Short floorNumber,
        Short totalFloors,
        Short washrooms,
        Boolean powerBackup,
        String suitableFor) {
}
~~~

### CreatePropertyRequest

`backend/src/main/java/com/estatevista/property/dto/CreatePropertyRequest.java`

~~~java
public class CreatePropertyRequest {

    @NotBlank
    @Size(max = 200)
    private String title;

    @NotBlank
    @Size(max = 10000)
    private String description;

    @NotNull
    private UUID categoryId;

    @NotNull
    private UUID subtypeId;

    @NotNull
    private ListingType listingType;

    @NotNull
    private UUID primaryAgentId;

    @NotNull
    @DecimalMin(value = "0", inclusive = false)
    @Digits(integer = 12, fraction = 2)
    private BigDecimal price;

    @NotBlank
    @Pattern(regexp = "[A-Z]{3}")
    private String currencyCode;

    @DecimalMin(value = "0", inclusive = false)
    @Digits(integer = 10, fraction = 2)
    private BigDecimal areaValue;

    @Size(max = 20)
    private String areaUnit;

    @Valid
    @NotNull
    private PropertyLocationRequest location;

    @Valid
    private ResidentialDetailsRequest residentialDetails;

    @Valid
    private CommercialDetailsRequest commercialDetails;

    private List<UUID> amenityIds;

    private final Set<String> presentFields = new LinkedHashSet<>();
    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public CreatePropertyRequest() {
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
        presentFields.add("title");
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
        presentFields.add("description");
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(UUID categoryId) {
        this.categoryId = categoryId;
        presentFields.add("categoryId");
    }

    public UUID getSubtypeId() {
        return subtypeId;
    }

    public void setSubtypeId(UUID subtypeId) {
        this.subtypeId = subtypeId;
        presentFields.add("subtypeId");
    }

    public ListingType getListingType() {
        return listingType;
    }

    public void setListingType(ListingType listingType) {
        this.listingType = listingType;
        presentFields.add("listingType");
    }

    public UUID getPrimaryAgentId() {
        return primaryAgentId;
    }

    public void setPrimaryAgentId(UUID primaryAgentId) {
        this.primaryAgentId = primaryAgentId;
        presentFields.add("primaryAgentId");
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
        presentFields.add("price");
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public void setCurrencyCode(String currencyCode) {
        this.currencyCode = currencyCode;
        presentFields.add("currencyCode");
    }

    public BigDecimal getAreaValue() {
        return areaValue;
    }

    public void setAreaValue(BigDecimal areaValue) {
        this.areaValue = areaValue;
        presentFields.add("areaValue");
    }

    public String getAreaUnit() {
        return areaUnit;
    }

    public void setAreaUnit(String areaUnit) {
        this.areaUnit = areaUnit;
        presentFields.add("areaUnit");
    }

    public PropertyLocationRequest getLocation() {
        return location;
    }

    public void setLocation(PropertyLocationRequest location) {
        this.location = location;
        presentFields.add("location");
    }

    public ResidentialDetailsRequest getResidentialDetails() {
        return residentialDetails;
    }

    public void setResidentialDetails(ResidentialDetailsRequest residentialDetails) {
        this.residentialDetails = residentialDetails;
        presentFields.add("residentialDetails");
    }

    public CommercialDetailsRequest getCommercialDetails() {
        return commercialDetails;
    }

    public void setCommercialDetails(CommercialDetailsRequest commercialDetails) {
        this.commercialDetails = commercialDetails;
        presentFields.add("commercialDetails");
    }

    public List<UUID> getAmenityIds() {
        return amenityIds;
    }

    public void setAmenityIds(List<UUID> amenityIds) {
        this.amenityIds = amenityIds;
        presentFields.add("amenityIds");
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public boolean hasField(String field) {
        return presentFields.contains(field);
    }

    public Map<String, Object> unknownFields() {
        return Map.copyOf(unknownFields);
    }
}
~~~

### ImageMetadataUpdateRequest

`backend/src/main/java/com/estatevista/property/dto/ImageMetadataUpdateRequest.java`

~~~java
public class ImageMetadataUpdateRequest {

    @Size(max = 255)
    private String altText;

    @Min(0)
    private Integer sortOrder;

    private final Set<String> presentFields = new LinkedHashSet<>();
    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public String getAltText() {
        return altText;
    }

    public void setAltText(String altText) {
        this.altText = altText;
        presentFields.add("altText");
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
        presentFields.add("sortOrder");
    }

    public boolean hasField(String field) {
        return presentFields.contains(field);
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public Map<String, Object> unknownFields() {
        return Map.copyOf(unknownFields);
    }
}
~~~

### PagedResponse

`backend/src/main/java/com/estatevista/property/dto/PagedResponse.java`

~~~java
public record PagedResponse<T>(boolean success, List<T> data, PageMeta meta) {

    public static <T> PagedResponse<T> of(Page<T> page) {
        return new PagedResponse<>(true, page.getContent(), PageMeta.from(page));
    }
}
~~~

### PropertyAssignmentRequest

`backend/src/main/java/com/estatevista/property/dto/PropertyAssignmentRequest.java`

~~~java
public class PropertyAssignmentRequest {

    @NotNull
    private UUID primaryAgentId;

    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public UUID getPrimaryAgentId() {
        return primaryAgentId;
    }

    public void setPrimaryAgentId(UUID primaryAgentId) {
        this.primaryAgentId = primaryAgentId;
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public Map<String, Object> unknownFields() {
        return Map.copyOf(unknownFields);
    }
}
~~~

### PropertyDetailResponse

`backend/src/main/java/com/estatevista/property/dto/PropertyDetailResponse.java`

~~~java
public record PropertyDetailResponse(
        UUID id,
        String title,
        String slug,
        String description,
        String category,
        String subtype,
        ListingType listingType,
        BigDecimal price,
        String currencyCode,
        BigDecimal areaValue,
        String areaUnit,
        PropertyLocationResponse location,
        ResidentialDetailsResponse residentialDetails,
        CommercialDetailsResponse commercialDetails,
        List<AmenityResponse> amenities,
        PublicAgentResponse primaryAgent,
        String primaryImageUrl,
        PropertyStatus status,
        Instant publishedAt,
        Instant createdAt,
        Instant updatedAt,
        Instant archivedAt) {
}
~~~

### PropertyImageResponse

`backend/src/main/java/com/estatevista/property/dto/PropertyImageResponse.java`

~~~java
public record PropertyImageResponse(
        UUID id,
        String imageUrl,
        String altText,
        Integer sortOrder,
        Boolean isPrimary) {
}
~~~

### PropertyLocationRequest

`backend/src/main/java/com/estatevista/property/dto/PropertyLocationRequest.java`

~~~java
public class PropertyLocationRequest {

    @Size(max = 255)
    private String addressLine;

    @Size(max = 120)
    private String locality;

    @Size(max = 100)
    private String city;

    @Size(max = 100)
    private String state;

    @Size(max = 100)
    private String country;

    @Size(max = 20)
    private String postalCode;

    @DecimalMin(value = "-90.0000000")
    @DecimalMax(value = "90.0000000")
    private BigDecimal latitude;

    @DecimalMin(value = "-180.0000000")
    @DecimalMax(value = "180.0000000")
    private BigDecimal longitude;

    private final Set<String> presentFields = new LinkedHashSet<>();
    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public PropertyLocationRequest() {
    }

    public String getAddressLine() {
        return addressLine;
    }

    public void setAddressLine(String addressLine) {
        this.addressLine = addressLine;
        presentFields.add("addressLine");
    }

    public String getLocality() {
        return locality;
    }

    public void setLocality(String locality) {
        this.locality = locality;
        presentFields.add("locality");
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
        presentFields.add("city");
    }

    public String getState() {
        return state;
    }

    public void setState(String state) {
        this.state = state;
        presentFields.add("state");
    }

    public String getCountry() {
        return country;
    }

    public void setCountry(String country) {
        this.country = country;
        presentFields.add("country");
    }

    public String getPostalCode() {
        return postalCode;
    }

    public void setPostalCode(String postalCode) {
        this.postalCode = postalCode;
        presentFields.add("postalCode");
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public void setLatitude(BigDecimal latitude) {
        this.latitude = latitude;
        presentFields.add("latitude");
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public void setLongitude(BigDecimal longitude) {
        this.longitude = longitude;
        presentFields.add("longitude");
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public boolean hasField(String field) {
        return presentFields.contains(field);
    }

    public Map<String, Object> unknownFields() {
        return Map.copyOf(unknownFields);
    }
}
~~~

### PropertyLocationResponse

`backend/src/main/java/com/estatevista/property/dto/PropertyLocationResponse.java`

~~~java
public record PropertyLocationResponse(
        String addressLine,
        String locality,
        String city,
        String state,
        String country,
        String postalCode,
        BigDecimal latitude,
        BigDecimal longitude) {
}
~~~

### PropertyStatusChangeRequest

`backend/src/main/java/com/estatevista/property/dto/PropertyStatusChangeRequest.java`

~~~java
public class PropertyStatusChangeRequest {

    @NotBlank
    private String status;

    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public Map<String, Object> unknownFields() {
        return Map.copyOf(unknownFields);
    }
}
~~~

### PropertySummaryResponse

`backend/src/main/java/com/estatevista/property/dto/PropertySummaryResponse.java`

~~~java
public record PropertySummaryResponse(
        UUID id,
        String title,
        String slug,
        String category,
        String subtype,
        ListingType listingType,
        BigDecimal price,
        String currencyCode,
        String city,
        String locality,
        BigDecimal areaValue,
        String areaUnit,
        Short bedrooms,
        Short bathrooms,
        String primaryImageUrl,
        PropertyStatus status) {
}
~~~

### PropertyUpdateRequest

`backend/src/main/java/com/estatevista/property/dto/PropertyUpdateRequest.java`

~~~java
public class PropertyUpdateRequest {

    @Size(max = 200)
    private String title;

    @Size(max = 10000)
    private String description;

    private ListingType listingType;

    @DecimalMin(value = "0", inclusive = false)
    @Digits(integer = 12, fraction = 2)
    private BigDecimal price;

    @Pattern(regexp = "[A-Z]{3}")
    private String currencyCode;

    @DecimalMin(value = "0", inclusive = false)
    @Digits(integer = 10, fraction = 2)
    private BigDecimal areaValue;

    @Size(max = 20)
    private String areaUnit;

    @Valid
    private PropertyLocationRequest location;

    @Valid
    private ResidentialDetailsRequest residentialDetails;

    @Valid
    private CommercialDetailsRequest commercialDetails;

    private List<UUID> amenityIds;

    private final Set<String> presentFields = new LinkedHashSet<>();
    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public PropertyUpdateRequest() {
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
        presentFields.add("title");
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
        presentFields.add("description");
    }

    public ListingType getListingType() {
        return listingType;
    }

    public void setListingType(ListingType listingType) {
        this.listingType = listingType;
        presentFields.add("listingType");
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
        presentFields.add("price");
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public void setCurrencyCode(String currencyCode) {
        this.currencyCode = currencyCode;
        presentFields.add("currencyCode");
    }

    public BigDecimal getAreaValue() {
        return areaValue;
    }

    public void setAreaValue(BigDecimal areaValue) {
        this.areaValue = areaValue;
        presentFields.add("areaValue");
    }

    public String getAreaUnit() {
        return areaUnit;
    }

    public void setAreaUnit(String areaUnit) {
        this.areaUnit = areaUnit;
        presentFields.add("areaUnit");
    }

    public PropertyLocationRequest getLocation() {
        return location;
    }

    public void setLocation(PropertyLocationRequest location) {
        this.location = location;
        presentFields.add("location");
    }

    public ResidentialDetailsRequest getResidentialDetails() {
        return residentialDetails;
    }

    public void setResidentialDetails(ResidentialDetailsRequest residentialDetails) {
        this.residentialDetails = residentialDetails;
        presentFields.add("residentialDetails");
    }

    public CommercialDetailsRequest getCommercialDetails() {
        return commercialDetails;
    }

    public void setCommercialDetails(CommercialDetailsRequest commercialDetails) {
        this.commercialDetails = commercialDetails;
        presentFields.add("commercialDetails");
    }

    public List<UUID> getAmenityIds() {
        return amenityIds;
    }

    public void setAmenityIds(List<UUID> amenityIds) {
        this.amenityIds = amenityIds;
        presentFields.add("amenityIds");
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public boolean hasField(String field) {
        return presentFields.contains(field);
    }

    public boolean hasAnyUpdate() {
        return !presentFields.isEmpty();
    }

    public Map<String, Object> unknownFields() {
        return Map.copyOf(unknownFields);
    }
}
~~~

### PublicAgentResponse

`backend/src/main/java/com/estatevista/property/dto/PublicAgentResponse.java`

~~~java
public record PublicAgentResponse(UUID id, String firstName, String lastName) {
}
~~~

### ReferenceDataResponse

`backend/src/main/java/com/estatevista/property/dto/ReferenceDataResponse.java`

~~~java
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ReferenceDataResponse(
        UUID id,
        UUID categoryId,
        String name,
        String description) {

    public static ReferenceDataResponse fromCategory(PropertyCategory category) {
        return new ReferenceDataResponse(category.getId(), null, category.getName(), null);
    }

    public static ReferenceDataResponse fromSubtype(PropertySubtype subtype) {
        return new ReferenceDataResponse(
                subtype.getId(),
                subtype.getCategory() == null ? null : subtype.getCategory().getId(),
                subtype.getName(),
                null);
    }

    public static ReferenceDataResponse fromAmenity(Amenity amenity) {
        return new ReferenceDataResponse(
                amenity.getId(), null, amenity.getName(), amenity.getDescription());
    }
}
~~~

### ResidentialDetailsRequest

`backend/src/main/java/com/estatevista/property/dto/ResidentialDetailsRequest.java`

~~~java
public class ResidentialDetailsRequest {

    @Min(0)
    private Short bedrooms;

    @Min(0)
    private Short bathrooms;

    @Min(0)
    private Short balconies;

    @Min(0)
    private Short floorNumber;

    @Min(0)
    private Short totalFloors;

    @Min(0)
    private Short parkingSpaces;

    @Size(max = 30)
    private String furnishingStatus;

    private final Set<String> presentFields = new LinkedHashSet<>();
    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public ResidentialDetailsRequest() {
    }

    public Short getBedrooms() {
        return bedrooms;
    }

    public void setBedrooms(Short bedrooms) {
        this.bedrooms = bedrooms;
        presentFields.add("bedrooms");
    }

    public Short getBathrooms() {
        return bathrooms;
    }

    public void setBathrooms(Short bathrooms) {
        this.bathrooms = bathrooms;
        presentFields.add("bathrooms");
    }

    public Short getBalconies() {
        return balconies;
    }

    public void setBalconies(Short balconies) {
        this.balconies = balconies;
        presentFields.add("balconies");
    }

    public Short getFloorNumber() {
        return floorNumber;
    }

    public void setFloorNumber(Short floorNumber) {
        this.floorNumber = floorNumber;
        presentFields.add("floorNumber");
    }

    public Short getTotalFloors() {
        return totalFloors;
    }

    public void setTotalFloors(Short totalFloors) {
        this.totalFloors = totalFloors;
        presentFields.add("totalFloors");
    }

    public Short getParkingSpaces() {
        return parkingSpaces;
    }

    public void setParkingSpaces(Short parkingSpaces) {
        this.parkingSpaces = parkingSpaces;
        presentFields.add("parkingSpaces");
    }

    public String getFurnishingStatus() {
        return furnishingStatus;
    }

    public void setFurnishingStatus(String furnishingStatus) {
        this.furnishingStatus = furnishingStatus;
        presentFields.add("furnishingStatus");
    }

    public boolean hasField(String field) {
        return presentFields.contains(field);
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public Map<String, Object> unknownFields() {
        return Map.copyOf(unknownFields);
    }
}
~~~

### ResidentialDetailsResponse

`backend/src/main/java/com/estatevista/property/dto/ResidentialDetailsResponse.java`

~~~java
public record ResidentialDetailsResponse(
        Short bedrooms,
        Short bathrooms,
        Short balconies,
        Short floorNumber,
        Short totalFloors,
        Short parkingSpaces,
        String furnishingStatus) {
}
~~~

### UpdateProfileRequest

`backend/src/main/java/com/estatevista/user/dto/UpdateProfileRequest.java`

~~~java
public class UpdateProfileRequest {

    private String firstName;
    private String lastName;
    private String phone;

    private final Set<String> presentFields = new LinkedHashSet<>();
    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public UpdateProfileRequest() {
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
        presentFields.add("firstName");
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
        presentFields.add("lastName");
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
        presentFields.add("phone");
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public boolean hasField(String field) {
        return presentFields.contains(field);
    }

    public boolean hasAnyUpdate() {
        return !presentFields.isEmpty();
    }

    public Map<String, Object> unknownFields() {
        return Map.copyOf(unknownFields);
    }
}
~~~

### UserProfileResponse

`backend/src/main/java/com/estatevista/user/dto/UserProfileResponse.java`

~~~java
public record UserProfileResponse(
        UUID id,
        String firstName,
        String lastName,
        String email,
        String phone,
        String role,
        String accountStatus) {
}
~~~

## WebSocket and STOMP

Handshake is an authenticated HTTP GET upgrade at **/ws** (WSS under HTTPS). WebSocketConfig configures the native STOMP endpoint, approved origins, application and user destinations. WebSocketHandshakeInterceptor binds the server session context and interceptors gate CONNECT, SEND, subscription and outbound dispatch. CONNECT uses CSRF; browser code uses the HTTP CSRF bootstrap before opening the connection.

| Direction | Exact logical destination | Contract |
|---|---|---|
| SEND | /app/chat.send | ChatSendRequest, conversationId UUID, nonblank content up to 2,000 characters and idempotencyKey UUID. Sender comes from the authenticated connection and must be eligible for that conversation. |
| SUBSCRIBE | /user/queue/messages | User-scoped ChatEvent for message delivery and acknowledgements. The service checks conversation authorization and current session authority. |
| SUBSCRIBE | /user/queue/notifications | User-scoped notification events for creation, single read and read-all. Notifications are reconciled with the REST inbox and unread total. |
| SUBSCRIBE | /user/queue/errors | User-scoped application errors, including chat send failures, correlated to the request where applicable. |

Count is four logical destinations. /ws is transport, and /app, /user and /queue are routing prefixes. The broker resolves user destinations to session-specific queues. Read state and history use REST. See ChatSendController, ChatEvent, NotificationRealtimePublisher, NotificationContract, StompAuthorizationInterceptor, AuthoritativeSessionValidator and WebSocketOutboundAuthorizationInterceptor under the Java package root. No public chat topic is required.

### Event fields and acknowledgement semantics

- MESSAGE_CREATED carries the message ID, conversation ID, sender ID, message type, content, idempotency key and sent timestamp. PERSISTENCE_ACK carries message ID, conversation ID, idempotency key and sent timestamp. A native STOMP receipt does not prove persistence or delivery. MESSAGE_ERROR carries a reason plus correlation identifiers where available. See chat/dto/ChatEvent.java.
- NOTIFICATION_CREATED carries eventType, id, notificationType, title, resourceType, resourceId, isRead and createdAt. The creation hint omits the inbox body. NOTIFICATION_READ carries eventType, id, isRead and readAt. NOTIFICATIONS_READ_ALL carries eventType, updatedCount and readAt and signals clients to recover current inbox state by REST. See notification/event/NotificationCreatedEvent.java, NotificationReadEvent.java, NotificationsReadAllEvent.java and NotificationContract.java.
