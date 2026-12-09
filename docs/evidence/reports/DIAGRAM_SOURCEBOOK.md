# EstateVista diagram sourcebook

The snippets are editable Mermaid or PlantUML. Use portrait for sequences and landscape for ER sections. Reflow or split exports after checking text size at A4 scale. Physical ER sections include external FK target stubs that are fully defined in their own section or elsewhere in the full schema reference. The DFDs use processes, external entities, stores and named data flows.

## 1. High-level architecture

Browser traffic reaches the API and native STOMP endpoint. PostgreSQL stores structured state and Cloudinary stores listing media.

~~~mermaid
flowchart LR
B[Browser] -->|HTML CSS JS| F[Static frontend]
B <-->|REST JSON and session cookie| A[Spring Boot]
B <-->|WebSocket STOMP| W[WebSocket endpoint]
W --> A
A <-->|SQL and JDBC sessions| D[(PostgreSQL)]
A -->|Media API| C[Cloudinary]
C -->|Image delivery| B
~~~

## 2. Layered architecture

The application separates transport, application rules and persistence. The broker and provider adapter sit at the boundary.

~~~mermaid
flowchart TB
U[Page modules] --> S[HTTP security filters]
U --> W[Handshake and STOMP interceptors]
S --> C[REST controllers and DTOs]
W --> M[ChatSendController]
C --> L[Services and resource policies]
M --> L
L --> R[JPA repositories and JDBC session services]
R --> P[(PostgreSQL)]
L --> I[Image processing and provider adapter]
L --> E[Realtime event publisher and simple broker]
~~~

## 3a. Physical ER diagram, section 1

Read cardinalities alongside the SQL definitions for nullable columns, checks, indexes, composite keys and referential actions.

~~~mermaid
erDiagram
  SPRING_SESSION {
    CHAR(36) PRIMARY_ID PK
    CHAR(36) SESSION_ID
    BIGINT CREATION_TIME
    BIGINT LAST_ACCESS_TIME
    INT MAX_INACTIVE_INTERVAL
    BIGINT EXPIRY_TIME
    VARCHAR(100) PRINCIPAL_NAME
  }
  SPRING_SESSION_ATTRIBUTES {
    CHAR(36) SESSION_PRIMARY_ID PK, FK
    VARCHAR(200) ATTRIBUTE_NAME PK
    BYTEA ATTRIBUTE_BYTES
  }
  ROLES {
    UUID id PK
    VARCHAR(30) name
    VARCHAR(255) description
    TIMESTAMPTZ created_at
  }
  USERS {
    UUID id PK
    UUID role_id FK
    VARCHAR(100) first_name
    VARCHAR(100) last_name
    VARCHAR(255) email
    VARCHAR(255) password_hash
    VARCHAR(20) phone
    VARCHAR(30) account_status
    TIMESTAMPTZ email_verified_at
    TIMESTAMPTZ last_login_at
    TIMESTAMPTZ created_at
    TIMESTAMPTZ updated_at
  }
  AGENT_PROFILES {
    UUID id PK
    UUID user_id FK
    VARCHAR(150) agency_name
    VARCHAR(100) license_number
    TEXT bio
    TEXT profile_image_url
    TIMESTAMPTZ created_at
    TIMESTAMPTZ updated_at
  }
  PROPERTY_CATEGORIES {
    UUID id PK
    VARCHAR(50) name
    TIMESTAMPTZ created_at
  }
  PROPERTY_SUBTYPES {
    UUID id PK
    UUID category_id FK
    VARCHAR(80) name
    TIMESTAMPTZ created_at
  }
  PROPERTIES {
    UUID id PK
    VARCHAR(200) title
    VARCHAR(220) slug
    TEXT description
    UUID category_id FK
    UUID subtype_id FK
    VARCHAR(20) listing_type
    NUMERIC(14_2) price
    CHAR(3) currency_code
    NUMERIC(12_2) area_value
    VARCHAR(20) area_unit
    VARCHAR(255) address_line
    VARCHAR(120) locality
    VARCHAR(100) city
    VARCHAR(100) state
    VARCHAR(100) country
    VARCHAR(20) postal_code
    NUMERIC(10_7) latitude
    NUMERIC(10_7) longitude
    VARCHAR(30) status
    UUID primary_agent_id FK
    UUID created_by FK
    UUID updated_by FK
    TIMESTAMPTZ published_at
    TIMESTAMPTZ created_at
    TIMESTAMPTZ updated_at
    TIMESTAMPTZ archived_at
  }
  SPRING_SESSION ||--o{ SPRING_SESSION_ATTRIBUTES : "SESSION_PRIMARY_ID"
  ROLES ||--o{ USERS : "role_id"
  USERS ||--o| AGENT_PROFILES : "user_id"
  PROPERTY_CATEGORIES ||--o{ PROPERTY_SUBTYPES : "category_id"
  PROPERTY_CATEGORIES ||--o{ PROPERTIES : "category_id"
  PROPERTY_SUBTYPES ||--o{ PROPERTIES : "category_id, subtype_id"
  USERS ||--o{ PROPERTIES : "primary_agent_id"
  USERS ||--o{ PROPERTIES : "created_by"
  USERS |o--o{ PROPERTIES : "updated_by"
~~~

## 3b. Physical ER diagram, section 2

Read cardinalities alongside the SQL definitions for nullable columns, checks, indexes, composite keys and referential actions.

~~~mermaid
erDiagram
  PROPERTY_RESIDENTIAL_DETAILS {
    UUID property_id PK, FK
    SMALLINT bedrooms
    SMALLINT bathrooms
    SMALLINT balconies
    VARCHAR(30) furnishing_status
    SMALLINT floor_number
    SMALLINT total_floors
    SMALLINT parking_spaces
  }
  PROPERTY_COMMERCIAL_DETAILS {
    UUID property_id PK, FK
    SMALLINT parking_spaces
    SMALLINT floor_number
    SMALLINT total_floors
    SMALLINT washrooms
    BOOLEAN power_backup
    VARCHAR(255) suitable_for
  }
  PROPERTY_IMAGES {
    UUID id PK
    UUID property_id FK
    VARCHAR(30) storage_provider
    VARCHAR(255) storage_public_id
    TEXT image_url
    VARCHAR(255) alt_text
    INTEGER sort_order
    BOOLEAN is_primary
    TIMESTAMPTZ created_at
  }
  AMENITIES {
    UUID id PK
    VARCHAR(100) name
    VARCHAR(255) description
    TIMESTAMPTZ created_at
  }
  PROPERTY_AMENITIES {
    UUID property_id PK, FK
    UUID amenity_id PK, FK
  }
  FAVORITES {
    UUID id PK
    UUID buyer_id FK
    UUID property_id FK
    TIMESTAMPTZ created_at
  }
  PROPERTIES ||--o| PROPERTY_RESIDENTIAL_DETAILS : "property_id"
  PROPERTIES ||--o| PROPERTY_COMMERCIAL_DETAILS : "property_id"
  PROPERTIES ||--o{ PROPERTY_IMAGES : "property_id"
  PROPERTIES ||--o{ PROPERTY_AMENITIES : "property_id"
  AMENITIES ||--o{ PROPERTY_AMENITIES : "amenity_id"
  USERS ||--o{ FAVORITES : "buyer_id"
  PROPERTIES ||--o{ FAVORITES : "property_id"
~~~

## 3c. Physical ER diagram, section 3

Read cardinalities alongside the SQL definitions for nullable columns, checks, indexes, composite keys and referential actions.

~~~mermaid
erDiagram
  INQUIRIES {
    UUID id PK
    UUID buyer_id FK
    UUID property_id FK
    UUID assigned_agent_id FK
    VARCHAR(200) subject
    TEXT message
    VARCHAR(30) status
    TIMESTAMPTZ created_at
    TIMESTAMPTZ updated_at
    TIMESTAMPTZ resolved_at
  }
  CONVERSATIONS {
    UUID id PK
    UUID buyer_id FK
    UUID property_id FK
    UUID assigned_agent_id FK
    VARCHAR(30) status
    TIMESTAMPTZ created_at
    TIMESTAMPTZ updated_at
    TIMESTAMPTZ closed_at
  }
  MESSAGES {
    UUID id PK
    UUID conversation_id FK
    UUID sender_id FK
    VARCHAR(20) message_type
    TEXT content
    TIMESTAMPTZ sent_at
    TIMESTAMPTZ edited_at
    TIMESTAMPTZ deleted_at
    UUID idempotency_key
  }
  CONVERSATION_READ_STATES {
    UUID conversation_id PK, FK
    UUID user_id PK, FK
    UUID last_read_message_id FK
    TIMESTAMPTZ last_read_at
  }
  NOTIFICATIONS {
    UUID id PK
    UUID recipient_id FK
    VARCHAR(50) type
    VARCHAR(200) title
    TEXT body
    VARCHAR(50) resource_type
    UUID resource_id
    BOOLEAN is_read
    TIMESTAMPTZ read_at
    TIMESTAMPTZ created_at
  }
  USERS ||--o{ INQUIRIES : "buyer_id"
  PROPERTIES ||--o{ INQUIRIES : "property_id"
  USERS ||--o{ INQUIRIES : "assigned_agent_id"
  USERS ||--o{ CONVERSATIONS : "buyer_id"
  PROPERTIES ||--o{ CONVERSATIONS : "property_id"
  USERS ||--o{ CONVERSATIONS : "assigned_agent_id"
  CONVERSATIONS ||--o{ MESSAGES : "conversation_id"
  USERS ||--o{ MESSAGES : "sender_id"
  CONVERSATIONS ||--o{ CONVERSATION_READ_STATES : "conversation_id"
  USERS ||--o{ CONVERSATION_READ_STATES : "user_id"
  MESSAGES |o--o{ CONVERSATION_READ_STATES : "last_read_message_id"
  USERS ||--o{ NOTIFICATIONS : "recipient_id"
~~~

## 3d. Physical ER diagram, section 4

Read cardinalities alongside the SQL definitions for nullable columns, checks, indexes, composite keys and referential actions.

~~~mermaid
erDiagram
  AUDIT_LOGS {
    UUID id PK
    UUID actor_id FK
    VARCHAR(100) action
    VARCHAR(80) entity_type
    UUID entity_id
    JSONB before_data
    JSONB after_data
    VARCHAR(100) request_id
    TIMESTAMPTZ created_at
  }
  AUTH_RATE_LIMIT_EVENTS {
    BIGINT id PK
    VARCHAR(64) attempt_key
    TIMESTAMPTZ occurred_at
  }
  PROPERTY_IMAGE_DELETION_OUTBOX {
    UUID id PK
    UUID property_id FK
    UUID image_id
    VARCHAR(30) storage_provider
    VARCHAR(255) storage_public_id
    UUID actor_id
    VARCHAR(20) status
    INTEGER attempts
    TIMESTAMPTZ next_attempt_at
    TIMESTAMPTZ last_attempt_at
    TIMESTAMPTZ completed_at
    TIMESTAMPTZ locked_until
    VARCHAR(255) last_error
    TIMESTAMPTZ created_at
    TIMESTAMPTZ updated_at
  }
  OWNER_AUTHORIZATIONS {
    UUID id PK
    UUID user_id FK
    UUID granted_by FK
    TIMESTAMPTZ granted_at
    UUID revoked_by FK
    TIMESTAMPTZ revoked_at
  }
  ACCOUNT_ACTION_TOKENS {
    UUID id PK
    UUID user_id FK
    VARCHAR(40) purpose
    VARCHAR(64) token_hash
    UUID issued_by FK
    TIMESTAMPTZ created_at
    TIMESTAMPTZ expires_at
    TIMESTAMPTZ used_at
    TIMESTAMPTZ revoked_at
  }
  USERS |o--o{ AUDIT_LOGS : "actor_id"
  PROPERTIES ||--o{ PROPERTY_IMAGE_DELETION_OUTBOX : "property_id"
  USERS ||--o| OWNER_AUTHORIZATIONS : "user_id"
  USERS |o--o{ OWNER_AUTHORIZATIONS : "granted_by"
  USERS |o--o{ OWNER_AUTHORIZATIONS : "revoked_by"
  USERS ||--o{ ACCOUNT_ACTION_TOKENS : "user_id"
  USERS |o--o{ ACCOUNT_ACTION_TOKENS : "issued_by"
~~~

## 4. Simplified academic ER diagram

This subset presents the user–property interactions emphasized in the academic report.

~~~mermaid
erDiagram
ROLE ||--o{ USER : classifies
USER ||--o{ PROPERTY : assigned
USER ||--o{ FAVORITE : saves
PROPERTY ||--o{ FAVORITE : bookmarked
USER ||--o{ INQUIRY : submits
PROPERTY ||--o{ INQUIRY : receives
PROPERTY ||--o{ CONVERSATION : contextualizes
CONVERSATION ||--o{ MESSAGE : contains
USER ||--o{ NOTIFICATION : receives
~~~

## 5. UML use case diagram

Actor associations describe permitted operations. Owner specializes administrator with additional authorized operations.

~~~plantuml
@startuml
left to right direction
actor Guest
actor Buyer
actor Agent
actor Administrator as Admin
actor "Owner-enabled admin" as Owner
Owner --|> Admin
rectangle EstateVista {
usecase "Discover property" as D
usecase "Register buyer" as R
usecase "Save favorite" as F
usecase "Submit inquiry" as Q
usecase "Manage inquiries" as I
usecase "Exchange chat messages" as C
usecase "Maintain property catalog" as P
usecase "Manage privileged accounts" as A
}
Guest -- D
Guest -- R
Buyer -- D
Buyer -- F
Buyer -- Q
Buyer -- C
Agent -- I
Agent -- C
Agent -- P
Admin -- P
Admin -- I
Owner -- A
@enduml
~~~

## 6. UML domain class diagram

The selected domain associations show ownership and participant roles. The physical ER sections retain the complete FK inventory.

~~~mermaid
classDiagram
Role "1" <-- "0..*" User : role
User "1" <-- "0..*" Property : primaryAgent
Property "1" <-- "0..*" PropertyImage : property
User "1" <-- "0..*" Inquiry : buyer
Property "1" <-- "0..*" Inquiry : property
Property "1" <-- "0..*" Conversation : listing
Conversation "1" <-- "0..*" Message : conversation
User "1" <-- "0..*" Message : sender
~~~

## 7. DFD Level 0

Context diagram showing what enters and leaves the system boundary. Internal data stores are omitted at context level.

~~~mermaid
flowchart LR
G[Guest] -->|Search and registration data| E((0 EstateVista))
E -->|Listings and registration result| G
B[Buyer] -->|Credentials favorites inquiries messages| E
E -->|Account views history and alerts| B
A[Agent] -->|Credentials edits inquiry updates messages| E
E -->|Assigned work and conversation views| A
M[Administrator] -->|Credentials listing and account actions| E
E -->|Operational and account views| M
E -->|Media uploads and deletions| C[Cloudinary]
C -->|Asset identifiers and URLs| E
~~~

## 8. DFD Level 1

The context process decomposes into account, property, engagement and notification processes with logical stores.

~~~mermaid
flowchart LR
U[Guest or signed-in user] -->|Credentials and account actions| A((1 Accounts))
A -->|Account views| U
A <-->|Account session and audit records| S[(D1 Accounts and sessions)]
U -->|Queries and authorized edits| P((2 Properties))
P -->|Listing and operational views| U
P <-->|Property and image records| D[(D2 Listings)]
P <-->|Asset data and URL| C[Cloudinary]
U -->|Favorites inquiries and messages| M((3 Engagement))
M -->|Saved items inquiry views and history| U
M <-->|Interaction records| I[(D3 Engagement)]
M -->|Recipient activity event| N((4 Notifications))
N <-->|Inbox and read state| O[(D4 Notifications)]
N -->|Alerts| U
~~~

## 9. Authentication and session lifecycle flowchart

The server uses persistent session authority for protected operations, including WebSocket connections.

~~~mermaid
flowchart TD
A[Fetch CSRF token] --> B[Submit credentials]
B --> C{Credentials and account valid?}
C -->|No| D[Return error]
C -->|Yes| E[Rotate and establish JDBC session]
E --> F[Authorize HTTP and STOMP activity]
F --> G{Expired revoked or logged out?}
G -->|No| F
G -->|Yes| H[Clear authority and close associated sockets]
H --> I[Reset protected client state]
~~~

## 10. Login sequence

CSRF bootstrap precedes credential verification and authenticated session issuance.

~~~mermaid
sequenceDiagram
Browser->>AuthController: GET auth/csrf
AuthController-->>Browser: CSRF header contract
Browser->>AuthController: POST auth/login with token
AuthController->>AuthService: Verify credentials and account
AuthController->>Session: Issue authenticated session
AuthController-->>Browser: User view and session cookie
~~~

## 11. Property creation and publishing

Administrators create listing drafts. Publishing evaluates property completeness and permitted lifecycle transition.

~~~mermaid
sequenceDiagram
Admin->>PropertyController: POST properties
PropertyController->>PropertyService: Create assigned draft
PropertyService->>Database: Persist draft and related details
Admin->>ImageController: Upload listing image
ImageController->>MediaProvider: Store processed asset
Admin->>PropertyController: PATCH property status
PropertyController->>PropertyService: Validate publication
PropertyService->>Database: Persist published state
~~~

## 12. Property discovery

Discovery queries use public visibility, selected filters and paging.

~~~mermaid
sequenceDiagram
Guest->>ListingPage: Select filters
ListingPage->>PropertyController: GET properties with query parameters
PropertyController->>PropertyService: Normalize filters and query page
PropertyService->>Database: Read public listings and sort
PropertyController-->>ListingPage: Result page and metadata
Guest->>ListingPage: Open published details
ListingPage->>PropertyController: GET property by ID
~~~

## 13. Favorites workflow

The buyer’s bookmark is persisted once per buyer/property pair. The UI refreshes saved status from authorized data.

~~~mermaid
flowchart TD
A[Buyer selects favorite control] --> B{Saved already?}
B -->|No| C[POST favorite]
B -->|Yes| D[DELETE favorite]
C --> E[Check buyer and listing policy]
D --> E
E --> F[Persist state and refresh UI]
~~~

## 14. Inquiry submission and management

The service validates buyer and property eligibility and restricts management according to assigned agent or administrator authority.

~~~mermaid
sequenceDiagram
Buyer->>InquiryController: POST property inquiry
InquiryController->>InquiryService: Validate and persist inquiry
InquiryService->>Database: Enforce active inquiry uniqueness
Agent->>InquiryController: GET assigned inquiries
Agent->>InquiryController: PATCH inquiry status
InquiryController->>InquiryService: Authorize and validate transition
InquiryService->>Database: Update inquiry lifecycle
~~~

## 15. Real-time messaging

The conversation store is authoritative and user queues carry live updates.

~~~mermaid
sequenceDiagram
Buyer->>API: Open eligible property conversation
Buyer->>Socket: Upgrade and STOMP CONNECT with CSRF
Agent->>Socket: Upgrade CONNECT and subscribe
Buyer->>Socket: SEND chat with idempotency key
Socket->>ChatService: Authorize participant and persist
ChatService->>Database: Store or reconcile message
ChatService-->>Socket: Dispatch authorized event
Socket-->>Agent: User-scoped message
Buyer->>API: Recover history or update read state
~~~

## 16. Notification workflow

The durable inbox supplies catch-up state and the user queue signals updates to eligible sessions.

~~~mermaid
flowchart TD
A[Domain activity] --> B[Store notification for recipient]
B --> C[Commit]
C --> D[Publish user-scoped event]
C --> E[REST inbox and unread count]
D --> F[Update client view]
E --> F
F --> G[Mark one or all read]
G --> E
~~~

## 17. Privileged account activation workflow

An authorized actor provisions or reissues an activation credential. The recipient completes password setup and can then sign in.

~~~mermaid
flowchart TD
A[Authorized privileged actor provisions account] --> B[Generate activation credential]
B --> C[Store digest and expiry]
B --> D[Deliver link via trusted channel]
D --> E[Recipient sets password]
E --> F{Token usable and account eligible?}
F -->|Yes| G[Consume token and activate]
F -->|No| H[Return activation error]
G --> I[Regular sign-in]
~~~

## 18. UML overall activity diagram

The activity diagram follows navigation from public discovery into a role-specific authenticated flow.

~~~plantuml
@startuml
start
:Open EstateVista;
:Browse listings or open sign-in;
if (Sign in?) then (yes)
  :Authenticate and open role home;
  switch (Role)
  case (Buyer)
    :Save listings, submit inquiries or chat;
  case (Agent)
    :Manage assigned work and conversations;
  case (Administrator)
    :Manage listings and operational accounts;
  endswitch
  :Sign out;
else (no)
  :Continue public discovery;
endif
stop
@enduml
~~~
