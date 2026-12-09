# EstateVista database schema reference

Physical schema derived from V1–V20. PostgreSQL folds the unquoted session identifiers to lowercase. **24 migration-created tables**, with two Spring Session infrastructure tables and 22 application-owned tables. Flyway also maintains its own schema history table at runtime, outside this count. This is a static schema reconstruction, with historical PostgreSQL verification documented in the testing reference.

Each definition includes its originating SQL and later structural amendments. SQL columns without NOT NULL or PRIMARY KEY are nullable. Primary keys and unique constraints create supporting indexes in addition to those explicitly listed. The V19 nullable-add/backfill/NOT NULL sequence yields a required final message idempotency key.

| Table | Function | Migration |
|---|---|---|
| spring_session | Session identity, timestamps, expiry and principal | V1__spring_session_schema.sql |
| spring_session_attributes | Serialized session attributes | V1__spring_session_schema.sql |
| roles | Platform role reference values | V2__create_roles_and_users.sql |
| users | Account identity, password hash and account status | V2__create_roles_and_users.sql |
| agent_profiles | Optional agent-specific biography and licensing metadata | V3__create_agent_profiles.sql |
| property_categories | Property classification | V4__create_property_categories_and_subtypes.sql |
| property_subtypes | Category-specific subtype vocabulary | V4__create_property_categories_and_subtypes.sql |
| properties | Listing, address, lifecycle and assignment | V5__create_properties_and_details.sql |
| property_residential_details | Residential attributes keyed by property | V5__create_properties_and_details.sql |
| property_commercial_details | Commercial attributes keyed by property | V5__create_properties_and_details.sql |
| property_images | Provider identifiers, URL and presentation metadata | V6__create_property_images.sql |
| amenities | Reusable amenity vocabulary | V7__create_amenities.sql |
| property_amenities | Property-to-amenity association | V7__create_amenities.sql |
| favorites | Buyer bookmarks | V8__create_favorites.sql |
| inquiries | Buyer request tied to an assigned agent and property | V9__create_inquiries.sql |
| conversations | Property-specific buyer-agent thread | V10__create_conversations_and_messages.sql |
| messages | Persisted conversation messages | V10__create_conversations_and_messages.sql |
| conversation_read_states | Per-participant read position | V11__create_conversation_read_states.sql |
| notifications | Recipient inbox and read state | V12__create_notifications.sql |
| audit_logs | Security and administrative events | V13__create_audit_logs.sql |
| auth_rate_limit_events | Persistent authentication rate-limit events | V15__create_auth_rate_limit_events.sql |
| property_image_deletion_outbox | Retryable remote image deletion | V17__create_property_image_deletion_outbox.sql |
| owner_authorizations | Revocable owner capability | V20__create_owner_authorizations_and_account_action_tokens.sql |
| account_action_tokens | Hashed one-time activation credentials | V20__create_owner_authorizations_and_account_action_tokens.sql |

## Foreign keys and cardinalities

| Child columns | Parent columns | Child to parent | Parent to child | Delete |
|---|---|---|---|---|
| spring_session_attributes (SESSION_PRIMARY_ID) | spring_session (PRIMARY_ID) | 1 | 0..* | CASCADE |
| users (role_id) | roles (id) | 1 | 0..* | RESTRICT |
| agent_profiles (user_id) | users (id) | 1 | 0..1 | RESTRICT |
| property_subtypes (category_id) | property_categories (id) | 1 | 0..* | RESTRICT |
| properties (category_id) | property_categories (id) | 1 | 0..* | RESTRICT |
| properties (category_id, subtype_id) | property_subtypes (category_id, id) | 1 | 0..* | RESTRICT |
| properties (primary_agent_id) | users (id) | 1 | 0..* | RESTRICT |
| properties (created_by) | users (id) | 1 | 0..* | RESTRICT |
| properties (updated_by) | users (id) | 0..1 | 0..* | SET NULL |
| property_residential_details (property_id) | properties (id) | 1 | 0..1 | CASCADE |
| property_commercial_details (property_id) | properties (id) | 1 | 0..1 | CASCADE |
| property_images (property_id) | properties (id) | 1 | 0..* | RESTRICT |
| property_amenities (property_id) | properties (id) | 1 | 0..* | CASCADE |
| property_amenities (amenity_id) | amenities (id) | 1 | 0..* | RESTRICT |
| favorites (buyer_id) | users (id) | 1 | 0..* | CASCADE |
| favorites (property_id) | properties (id) | 1 | 0..* | CASCADE |
| inquiries (buyer_id) | users (id) | 1 | 0..* | RESTRICT |
| inquiries (property_id) | properties (id) | 1 | 0..* | RESTRICT |
| inquiries (assigned_agent_id) | users (id) | 1 | 0..* | RESTRICT |
| conversations (buyer_id) | users (id) | 1 | 0..* | RESTRICT |
| conversations (property_id) | properties (id) | 1 | 0..* | RESTRICT |
| conversations (assigned_agent_id) | users (id) | 1 | 0..* | RESTRICT |
| messages (conversation_id) | conversations (id) | 1 | 0..* | RESTRICT |
| messages (sender_id) | users (id) | 1 | 0..* | RESTRICT |
| conversation_read_states (conversation_id) | conversations (id) | 1 | 0..* | CASCADE |
| conversation_read_states (user_id) | users (id) | 1 | 0..* | CASCADE |
| conversation_read_states (last_read_message_id) | messages (id) | 0..1 | 0..* | SET NULL |
| notifications (recipient_id) | users (id) | 1 | 0..* | CASCADE |
| audit_logs (actor_id) | users (id) | 0..1 | 0..* | SET NULL |
| property_image_deletion_outbox (property_id) | properties (id) | 1 | 0..* | RESTRICT |
| owner_authorizations (user_id) | users (id) | 1 | 0..1 | RESTRICT |
| owner_authorizations (granted_by) | users (id) | 0..1 | 0..* | SET NULL |
| owner_authorizations (revoked_by) | users (id) | 0..1 | 0..* | SET NULL |
| account_action_tokens (user_id) | users (id) | 1 | 0..* | RESTRICT |
| account_action_tokens (issued_by) | users (id) | 0..1 | 0..* | SET NULL |

Reference tables isolate vocabulary from transactions. Property details use shared primary keys, and the amenity join table normalizes the many-to-many association. Recorded actor, recipient and lifecycle information can serve historical needs. Service invariants such as required details when publishing and participant eligibility are stronger than mere FK existence. Audit identifiers, outbox image identifiers and notification polymorphic references require care where the SQL declares no FK.

## Migration chronology

- [V1__spring_session_schema.sql](../../../backend/src/main/resources/db/migration/V1__spring_session_schema.sql) — Spring session schema.
- [V2__create_roles_and_users.sql](../../../backend/src/main/resources/db/migration/V2__create_roles_and_users.sql) — Create roles and users.
- [V3__create_agent_profiles.sql](../../../backend/src/main/resources/db/migration/V3__create_agent_profiles.sql) — Create agent profiles.
- [V4__create_property_categories_and_subtypes.sql](../../../backend/src/main/resources/db/migration/V4__create_property_categories_and_subtypes.sql) — Create property categories and subtypes.
- [V5__create_properties_and_details.sql](../../../backend/src/main/resources/db/migration/V5__create_properties_and_details.sql) — Create properties and details.
- [V6__create_property_images.sql](../../../backend/src/main/resources/db/migration/V6__create_property_images.sql) — Create property images.
- [V7__create_amenities.sql](../../../backend/src/main/resources/db/migration/V7__create_amenities.sql) — Create amenities.
- [V8__create_favorites.sql](../../../backend/src/main/resources/db/migration/V8__create_favorites.sql) — Create favorites.
- [V9__create_inquiries.sql](../../../backend/src/main/resources/db/migration/V9__create_inquiries.sql) — Create inquiries.
- [V10__create_conversations_and_messages.sql](../../../backend/src/main/resources/db/migration/V10__create_conversations_and_messages.sql) — Create conversations and messages.
- [V11__create_conversation_read_states.sql](../../../backend/src/main/resources/db/migration/V11__create_conversation_read_states.sql) — Create conversation read states.
- [V12__create_notifications.sql](../../../backend/src/main/resources/db/migration/V12__create_notifications.sql) — Create notifications.
- [V13__create_audit_logs.sql](../../../backend/src/main/resources/db/migration/V13__create_audit_logs.sql) — Create audit logs.
- [V14__add_business_indexes.sql](../../../backend/src/main/resources/db/migration/V14__add_business_indexes.sql) — Add business indexes.
- [V15__create_auth_rate_limit_events.sql](../../../backend/src/main/resources/db/migration/V15__create_auth_rate_limit_events.sql) — Create auth rate limit events.
- [V16__seed_property_reference_data.sql](../../../backend/src/main/resources/db/migration/V16__seed_property_reference_data.sql) — Seed property reference data.
- [V17__create_property_image_deletion_outbox.sql](../../../backend/src/main/resources/db/migration/V17__create_property_image_deletion_outbox.sql) — Create property image deletion outbox.
- [V18__enforce_inquiry_business_constraints.sql](../../../backend/src/main/resources/db/migration/V18__enforce_inquiry_business_constraints.sql) — Enforce inquiry business constraints.
- [V19__enforce_chat_idempotency_and_indexes.sql](../../../backend/src/main/resources/db/migration/V19__enforce_chat_idempotency_and_indexes.sql) — Enforce chat idempotency and indexes.
- [V20__create_owner_authorizations_and_account_action_tokens.sql](../../../backend/src/main/resources/db/migration/V20__create_owner_authorizations_and_account_action_tokens.sql) — Create owner authorizations and account action tokens.

## Definitions and amendments

### spring_session

Session identity, timestamps, expiry and principal. Source: backend/src/main/resources/db/migration/V1__spring_session_schema.sql.

~~~sql
CREATE TABLE spring_session (
    PRIMARY_ID CHAR(36) NOT NULL,
    SESSION_ID CHAR(36) NOT NULL,
    CREATION_TIME BIGINT NOT NULL,
    LAST_ACCESS_TIME BIGINT NOT NULL,
    MAX_INACTIVE_INTERVAL INT NOT NULL,
    EXPIRY_TIME BIGINT NOT NULL,
    PRINCIPAL_NAME VARCHAR(100),
    CONSTRAINT SPRING_SESSION_PK PRIMARY KEY (PRIMARY_ID)
);
~~~

V1__spring_session_schema.sql

~~~sql
CREATE UNIQUE INDEX SPRING_SESSION_IX1 ON SPRING_SESSION (SESSION_ID);
~~~

V1__spring_session_schema.sql

~~~sql
CREATE INDEX SPRING_SESSION_IX2 ON SPRING_SESSION (EXPIRY_TIME);
~~~

V1__spring_session_schema.sql

~~~sql
CREATE INDEX SPRING_SESSION_IX3 ON SPRING_SESSION (PRINCIPAL_NAME);
~~~

### spring_session_attributes

Serialized session attributes. Source: backend/src/main/resources/db/migration/V1__spring_session_schema.sql.

~~~sql
CREATE TABLE spring_session_attributes (
    SESSION_PRIMARY_ID CHAR(36) NOT NULL,
    ATTRIBUTE_NAME VARCHAR(200) NOT NULL,
    ATTRIBUTE_BYTES BYTEA NOT NULL,
    CONSTRAINT SPRING_SESSION_ATTRIBUTES_PK PRIMARY KEY (SESSION_PRIMARY_ID, ATTRIBUTE_NAME),
    CONSTRAINT SPRING_SESSION_ATTRIBUTES_FK FOREIGN KEY (SESSION_PRIMARY_ID)
        REFERENCES SPRING_SESSION (PRIMARY_ID) ON DELETE CASCADE
);
~~~

### roles

Platform role reference values. Source: backend/src/main/resources/db/migration/V2__create_roles_and_users.sql.

Mapping: `backend/src/main/java/com/estatevista/user/entity/Role.java`.

~~~sql
CREATE TABLE roles (
    id UUID PRIMARY KEY,
    name VARCHAR(30) NOT NULL,
    description VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uk_roles_name UNIQUE (name)
);
~~~

### users

Account identity, password hash and account status. Source: backend/src/main/resources/db/migration/V2__create_roles_and_users.sql.

Mapping: `backend/src/main/java/com/estatevista/user/entity/User.java`.

~~~sql
CREATE TABLE users (
    id UUID PRIMARY KEY,
    role_id UUID NOT NULL,
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    phone VARCHAR(20),
    account_status VARCHAR(30) NOT NULL,
    email_verified_at TIMESTAMPTZ,
    last_login_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_users_role FOREIGN KEY (role_id)
        REFERENCES roles (id) ON DELETE RESTRICT,
    CONSTRAINT ck_users_account_status CHECK (
        account_status IN ('ACTIVE', 'INACTIVE', 'SUSPENDED')
    )
);
~~~

V2__create_roles_and_users.sql

~~~sql
CREATE UNIQUE INDEX uk_users_email ON users (LOWER(email));
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_users_role_id ON users (role_id);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_users_account_status ON users (account_status);
~~~

### agent_profiles

Optional agent-specific biography and licensing metadata. Source: backend/src/main/resources/db/migration/V3__create_agent_profiles.sql.

Mapping: `backend/src/main/java/com/estatevista/user/entity/AgentProfile.java`.

~~~sql
CREATE TABLE agent_profiles (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    agency_name VARCHAR(150),
    license_number VARCHAR(100),
    bio TEXT,
    profile_image_url TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uk_agent_profiles_user_id UNIQUE (user_id),
    CONSTRAINT fk_agent_profiles_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE RESTRICT
);
~~~

### property_categories

Property classification. Source: backend/src/main/resources/db/migration/V4__create_property_categories_and_subtypes.sql.

Mapping: `backend/src/main/java/com/estatevista/property/entity/PropertyCategory.java`.

~~~sql
CREATE TABLE property_categories (
    id UUID PRIMARY KEY,
    name VARCHAR(50) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uk_property_categories_name UNIQUE (name)
);
~~~

### property_subtypes

Category-specific subtype vocabulary. Source: backend/src/main/resources/db/migration/V4__create_property_categories_and_subtypes.sql.

Mapping: `backend/src/main/java/com/estatevista/property/entity/PropertySubtype.java`.

~~~sql
CREATE TABLE property_subtypes (
    id UUID PRIMARY KEY,
    category_id UUID NOT NULL,
    name VARCHAR(80) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_property_subtypes_category FOREIGN KEY (category_id)
        REFERENCES property_categories (id) ON DELETE RESTRICT,
    CONSTRAINT uk_property_subtypes_category_name UNIQUE (category_id, name),

    CONSTRAINT uk_property_subtypes_category_id UNIQUE (category_id, id)
);
~~~

### properties

Listing, address, lifecycle and assignment. Source: backend/src/main/resources/db/migration/V5__create_properties_and_details.sql.

Mapping: `backend/src/main/java/com/estatevista/property/entity/Property.java`.

~~~sql
CREATE TABLE properties (
    id UUID PRIMARY KEY,
    title VARCHAR(200) NOT NULL,
    slug VARCHAR(220),
    description TEXT NOT NULL,
    category_id UUID NOT NULL,
    subtype_id UUID NOT NULL,
    listing_type VARCHAR(20) NOT NULL,
    price NUMERIC(14, 2) NOT NULL,
    currency_code CHAR(3) NOT NULL,
    area_value NUMERIC(12, 2),
    area_unit VARCHAR(20),
    address_line VARCHAR(255),
    locality VARCHAR(120),
    city VARCHAR(100) NOT NULL,
    state VARCHAR(100) NOT NULL,
    country VARCHAR(100) NOT NULL,
    postal_code VARCHAR(20),
    latitude NUMERIC(10, 7),
    longitude NUMERIC(10, 7),
    status VARCHAR(30) NOT NULL,
    primary_agent_id UUID NOT NULL,
    created_by UUID NOT NULL,
    updated_by UUID,
    published_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    archived_at TIMESTAMPTZ,
    CONSTRAINT uk_properties_slug UNIQUE (slug),
    CONSTRAINT fk_properties_category FOREIGN KEY (category_id)
        REFERENCES property_categories (id) ON DELETE RESTRICT,

    CONSTRAINT fk_properties_subtype FOREIGN KEY (category_id, subtype_id)
        REFERENCES property_subtypes (category_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_properties_primary_agent FOREIGN KEY (primary_agent_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_properties_created_by FOREIGN KEY (created_by)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_properties_updated_by FOREIGN KEY (updated_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT ck_properties_listing_type CHECK (
        listing_type IN ('SALE', 'RENT')
    ),
    CONSTRAINT ck_properties_status CHECK (
        status IN ('DRAFT', 'PUBLISHED', 'UNAVAILABLE', 'SOLD', 'RENTED', 'ARCHIVED')
    ),
    CONSTRAINT ck_properties_price_positive CHECK (price > 0),
    CONSTRAINT ck_properties_latitude_range CHECK (
        latitude IS NULL OR (latitude >= -90 AND latitude <= 90)
    ),
    CONSTRAINT ck_properties_longitude_range CHECK (
        longitude IS NULL OR (longitude >= -180 AND longitude <= 180)
    )
);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_properties_status ON properties (status);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_properties_category_id ON properties (category_id);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_properties_subtype_id ON properties (subtype_id);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_properties_listing_type ON properties (listing_type);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_properties_price ON properties (price);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_properties_city ON properties (city);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_properties_state ON properties (state);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_properties_primary_agent_id ON properties (primary_agent_id);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_properties_created_at ON properties (created_at);
~~~

### property_residential_details

Residential attributes keyed by property. Source: backend/src/main/resources/db/migration/V5__create_properties_and_details.sql.

Mapping: `backend/src/main/java/com/estatevista/property/entity/PropertyResidentialDetails.java`.

~~~sql
CREATE TABLE property_residential_details (
    property_id UUID PRIMARY KEY,
    bedrooms SMALLINT,
    bathrooms SMALLINT,
    balconies SMALLINT,
    furnishing_status VARCHAR(30),
    floor_number SMALLINT,
    total_floors SMALLINT,
    parking_spaces SMALLINT,
    CONSTRAINT fk_property_residential_details_property FOREIGN KEY (property_id)
        REFERENCES properties (id) ON DELETE CASCADE
);
~~~

### property_commercial_details

Commercial attributes keyed by property. Source: backend/src/main/resources/db/migration/V5__create_properties_and_details.sql.

Mapping: `backend/src/main/java/com/estatevista/property/entity/PropertyCommercialDetails.java`.

~~~sql
CREATE TABLE property_commercial_details (
    property_id UUID PRIMARY KEY,
    parking_spaces SMALLINT,
    floor_number SMALLINT,
    total_floors SMALLINT,
    washrooms SMALLINT,
    power_backup BOOLEAN,
    suitable_for VARCHAR(255),
    CONSTRAINT fk_property_commercial_details_property FOREIGN KEY (property_id)
        REFERENCES properties (id) ON DELETE CASCADE
);
~~~

### property_images

Provider identifiers, URL and presentation metadata. Source: backend/src/main/resources/db/migration/V6__create_property_images.sql.

Mapping: `backend/src/main/java/com/estatevista/property/entity/PropertyImage.java`.

~~~sql
CREATE TABLE property_images (
    id UUID PRIMARY KEY,
    property_id UUID NOT NULL,
    storage_provider VARCHAR(30) NOT NULL,
    storage_public_id VARCHAR(255),
    image_url TEXT NOT NULL,
    alt_text VARCHAR(255),
    sort_order INTEGER NOT NULL,
    is_primary BOOLEAN NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_property_images_property FOREIGN KEY (property_id)
        REFERENCES properties (id) ON DELETE RESTRICT
);
~~~

V6__create_property_images.sql

~~~sql
CREATE UNIQUE INDEX uk_property_images_primary
    ON property_images (property_id)
    WHERE is_primary = TRUE;
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_property_images_property_sort ON property_images (property_id, sort_order);
~~~

### amenities

Reusable amenity vocabulary. Source: backend/src/main/resources/db/migration/V7__create_amenities.sql.

Mapping: `backend/src/main/java/com/estatevista/property/entity/Amenity.java`.

~~~sql
CREATE TABLE amenities (
    id UUID PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    description VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uk_amenities_name UNIQUE (name)
);
~~~

### property_amenities

Property-to-amenity association. Source: backend/src/main/resources/db/migration/V7__create_amenities.sql.

Mapping: `backend/src/main/java/com/estatevista/property/entity/PropertyAmenity.java`.

~~~sql
CREATE TABLE property_amenities (
    property_id UUID NOT NULL,
    amenity_id UUID NOT NULL,
    CONSTRAINT pk_property_amenities PRIMARY KEY (property_id, amenity_id),
    CONSTRAINT fk_property_amenities_property FOREIGN KEY (property_id)
        REFERENCES properties (id) ON DELETE CASCADE,
    CONSTRAINT fk_property_amenities_amenity FOREIGN KEY (amenity_id)
        REFERENCES amenities (id) ON DELETE RESTRICT
);
~~~

### favorites

Buyer bookmarks. Source: backend/src/main/resources/db/migration/V8__create_favorites.sql.

Mapping: `backend/src/main/java/com/estatevista/favorite/entity/Favorite.java`.

~~~sql
CREATE TABLE favorites (
    id UUID PRIMARY KEY,
    buyer_id UUID NOT NULL,
    property_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_favorites_buyer FOREIGN KEY (buyer_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_favorites_property FOREIGN KEY (property_id)
        REFERENCES properties (id) ON DELETE CASCADE,
    CONSTRAINT uk_favorites_buyer_property UNIQUE (buyer_id, property_id)
);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_favorites_buyer_created ON favorites (buyer_id, created_at);
~~~

### inquiries

Buyer request tied to an assigned agent and property. Source: backend/src/main/resources/db/migration/V9__create_inquiries.sql.

Mapping: `backend/src/main/java/com/estatevista/inquiry/entity/Inquiry.java`.

~~~sql
CREATE TABLE inquiries (
    id UUID PRIMARY KEY,
    buyer_id UUID NOT NULL,
    property_id UUID NOT NULL,
    assigned_agent_id UUID NOT NULL,
    subject VARCHAR(200),
    message TEXT NOT NULL,
    status VARCHAR(30) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    resolved_at TIMESTAMPTZ,
    CONSTRAINT fk_inquiries_buyer FOREIGN KEY (buyer_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_inquiries_property FOREIGN KEY (property_id)
        REFERENCES properties (id) ON DELETE RESTRICT,
    CONSTRAINT fk_inquiries_assigned_agent FOREIGN KEY (assigned_agent_id)
        REFERENCES users (id) ON DELETE RESTRICT
);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_inquiries_buyer_created ON inquiries (buyer_id, created_at);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_inquiries_agent_status ON inquiries (assigned_agent_id, status);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_inquiries_property_created ON inquiries (property_id, created_at);
~~~

V18__enforce_inquiry_business_constraints.sql

~~~sql
ALTER TABLE inquiries
    ADD CONSTRAINT ck_inquiries_status
    CHECK (status IN ('NEW', 'IN_PROGRESS', 'RESOLVED', 'CLOSED'));
~~~

V18__enforce_inquiry_business_constraints.sql

~~~sql
CREATE UNIQUE INDEX uk_inquiries_active_buyer_property
    ON inquiries (buyer_id, property_id)
    WHERE status IN ('NEW', 'IN_PROGRESS');
~~~

### conversations

Property-specific buyer-agent thread. Source: backend/src/main/resources/db/migration/V10__create_conversations_and_messages.sql.

Mapping: `backend/src/main/java/com/estatevista/chat/entity/Conversation.java`.

~~~sql
CREATE TABLE conversations (
    id UUID PRIMARY KEY,
    buyer_id UUID NOT NULL,
    property_id UUID NOT NULL,
    assigned_agent_id UUID NOT NULL,
    status VARCHAR(30) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    closed_at TIMESTAMPTZ,
    CONSTRAINT fk_conversations_buyer FOREIGN KEY (buyer_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_conversations_property FOREIGN KEY (property_id)
        REFERENCES properties (id) ON DELETE RESTRICT,
    CONSTRAINT fk_conversations_assigned_agent FOREIGN KEY (assigned_agent_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT uk_conversations_buyer_property UNIQUE (buyer_id, property_id)
);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_conversations_buyer_updated ON conversations (buyer_id, updated_at);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_conversations_agent_updated ON conversations (assigned_agent_id, updated_at);
~~~

### messages

Persisted conversation messages. Source: backend/src/main/resources/db/migration/V10__create_conversations_and_messages.sql.

Mapping: `backend/src/main/java/com/estatevista/chat/entity/Message.java`.

~~~sql
CREATE TABLE messages (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL,
    sender_id UUID NOT NULL,
    message_type VARCHAR(20) NOT NULL,
    content TEXT NOT NULL,
    sent_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    edited_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    CONSTRAINT fk_messages_conversation FOREIGN KEY (conversation_id)
        REFERENCES conversations (id) ON DELETE RESTRICT,
    CONSTRAINT fk_messages_sender FOREIGN KEY (sender_id)
        REFERENCES users (id) ON DELETE RESTRICT
);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_messages_conversation_sent ON messages (conversation_id, sent_at);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_messages_sender_sent ON messages (sender_id, sent_at);
~~~

V19__enforce_chat_idempotency_and_indexes.sql

~~~sql
ALTER TABLE messages
    ADD COLUMN idempotency_key UUID;
~~~

V19__enforce_chat_idempotency_and_indexes.sql

~~~sql
ALTER TABLE messages
    ALTER COLUMN idempotency_key SET NOT NULL;
~~~

V19__enforce_chat_idempotency_and_indexes.sql

~~~sql
ALTER TABLE messages
    ADD CONSTRAINT uk_messages_conversation_sender_idempotency
    UNIQUE (conversation_id, sender_id, idempotency_key);
~~~

V19__enforce_chat_idempotency_and_indexes.sql

~~~sql
CREATE INDEX idx_messages_conversation_order
    ON messages (conversation_id, sent_at, id);
~~~

### conversation_read_states

Per-participant read position. Source: backend/src/main/resources/db/migration/V11__create_conversation_read_states.sql.

Mapping: `backend/src/main/java/com/estatevista/chat/entity/ConversationReadState.java`.

~~~sql
CREATE TABLE conversation_read_states (
    conversation_id UUID NOT NULL,
    user_id UUID NOT NULL,
    last_read_message_id UUID,
    last_read_at TIMESTAMPTZ,
    CONSTRAINT pk_conversation_read_states PRIMARY KEY (conversation_id, user_id),
    CONSTRAINT fk_conversation_read_states_conversation FOREIGN KEY (conversation_id)
        REFERENCES conversations (id) ON DELETE CASCADE,
    CONSTRAINT fk_conversation_read_states_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_conversation_read_states_message FOREIGN KEY (last_read_message_id)
        REFERENCES messages (id) ON DELETE SET NULL
);
~~~

V19__enforce_chat_idempotency_and_indexes.sql

~~~sql
CREATE INDEX idx_conversation_read_states_user
    ON conversation_read_states (user_id, conversation_id);
~~~

### notifications

Recipient inbox and read state. Source: backend/src/main/resources/db/migration/V12__create_notifications.sql.

Mapping: `backend/src/main/java/com/estatevista/notification/entity/Notification.java`.

~~~sql
CREATE TABLE notifications (
    id UUID PRIMARY KEY,
    recipient_id UUID NOT NULL,
    type VARCHAR(50) NOT NULL,
    title VARCHAR(200) NOT NULL,
    body TEXT NOT NULL,
    resource_type VARCHAR(50),
    resource_id UUID,
    is_read BOOLEAN NOT NULL,
    read_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_notifications_recipient FOREIGN KEY (recipient_id)
        REFERENCES users (id) ON DELETE CASCADE
);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_notifications_recipient_read_created
    ON notifications (recipient_id, is_read, created_at);
~~~

### audit_logs

Security and administrative events. Source: backend/src/main/resources/db/migration/V13__create_audit_logs.sql.

Mapping: `backend/src/main/java/com/estatevista/audit/entity/AuditLog.java`.

~~~sql
CREATE TABLE audit_logs (
    id UUID PRIMARY KEY,
    actor_id UUID,
    action VARCHAR(100) NOT NULL,
    entity_type VARCHAR(80) NOT NULL,
    entity_id UUID,
    before_data JSONB,
    after_data JSONB,
    request_id VARCHAR(100),
    ip_address INET,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_audit_logs_actor FOREIGN KEY (actor_id)
        REFERENCES users (id) ON DELETE SET NULL
);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_audit_logs_entity ON audit_logs (entity_type, entity_id);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_audit_logs_actor_created ON audit_logs (actor_id, created_at);
~~~

V14__add_business_indexes.sql

~~~sql
CREATE INDEX idx_audit_logs_created_at ON audit_logs (created_at);
~~~

### auth_rate_limit_events

Persistent authentication rate-limit events. Source: backend/src/main/resources/db/migration/V15__create_auth_rate_limit_events.sql.

~~~sql
CREATE TABLE auth_rate_limit_events (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    attempt_key VARCHAR(64) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
~~~

V15__create_auth_rate_limit_events.sql

~~~sql
CREATE INDEX idx_auth_rate_limit_key_time
    ON auth_rate_limit_events (attempt_key, occurred_at);
~~~

V15__create_auth_rate_limit_events.sql

~~~sql
COMMENT ON TABLE auth_rate_limit_events IS
    'Shared authentication attempt counters for Stage 3.6 rate limiting;
~~~

### property_image_deletion_outbox

Retryable remote image deletion. Source: backend/src/main/resources/db/migration/V17__create_property_image_deletion_outbox.sql.

Mapping: `backend/src/main/java/com/estatevista/property/entity/PropertyImageDeletionOutbox.java`.

~~~sql
CREATE TABLE property_image_deletion_outbox (
    id UUID PRIMARY KEY,
    property_id UUID NOT NULL,
    image_id UUID NOT NULL,
    storage_provider VARCHAR(30) NOT NULL,
    storage_public_id VARCHAR(255),
    actor_id UUID,
    status VARCHAR(20) NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL,
    last_attempt_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    locked_until TIMESTAMPTZ,
    last_error VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_property_image_deletion_outbox_property
        FOREIGN KEY (property_id) REFERENCES properties (id) ON DELETE RESTRICT,
    CONSTRAINT uq_property_image_deletion_outbox_asset
        UNIQUE (storage_provider, storage_public_id),
    CONSTRAINT ck_property_image_deletion_outbox_status
        CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED', 'DEAD_LETTER')),
    CONSTRAINT ck_property_image_deletion_outbox_attempts
        CHECK (attempts >= 0)
);
~~~

V17__create_property_image_deletion_outbox.sql

~~~sql
COMMENT ON TABLE property_image_deletion_outbox IS
    'Durable provider-deletion tasks committed atomically with active image metadata removal. Identifiers only; no bytes, secrets, signatures, or tokens.';
~~~

V17__create_property_image_deletion_outbox.sql

~~~sql
CREATE INDEX idx_property_image_deletion_outbox_due
    ON property_image_deletion_outbox (status, next_attempt_at);
~~~

V17__create_property_image_deletion_outbox.sql

~~~sql
CREATE INDEX idx_property_image_deletion_outbox_lease
    ON property_image_deletion_outbox (status, locked_until);
~~~

### owner_authorizations

Revocable owner capability. Source: backend/src/main/resources/db/migration/V20__create_owner_authorizations_and_account_action_tokens.sql.

Mapping: `backend/src/main/java/com/estatevista/admin/entity/OwnerAuthorization.java`.

~~~sql
CREATE TABLE owner_authorizations (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    granted_by UUID,
    granted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    revoked_by UUID,
    revoked_at TIMESTAMPTZ,
    CONSTRAINT uk_owner_authorizations_user UNIQUE (user_id),
    CONSTRAINT fk_owner_authorizations_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_owner_authorizations_granted_by FOREIGN KEY (granted_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_owner_authorizations_revoked_by FOREIGN KEY (revoked_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT ck_owner_authorizations_revocation CHECK (
        (revoked_at IS NULL AND revoked_by IS NULL) OR revoked_at IS NOT NULL
    )
);
~~~

V20__create_owner_authorizations_and_account_action_tokens.sql

~~~sql
CREATE INDEX idx_owner_authorizations_active
    ON owner_authorizations (user_id)
    WHERE revoked_at IS NULL;
~~~

### account_action_tokens

Hashed one-time activation credentials. Source: backend/src/main/resources/db/migration/V20__create_owner_authorizations_and_account_action_tokens.sql.

Mapping: `backend/src/main/java/com/estatevista/admin/entity/AccountActionToken.java`.

~~~sql
CREATE TABLE account_action_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    purpose VARCHAR(40) NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    issued_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ,
    CONSTRAINT ck_account_action_tokens_terminal CHECK (used_at IS NULL OR revoked_at IS NULL),
    CONSTRAINT uk_account_action_tokens_hash UNIQUE (token_hash),
    CONSTRAINT fk_account_action_tokens_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_account_action_tokens_issued_by FOREIGN KEY (issued_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT ck_account_action_tokens_purpose CHECK (
        purpose = 'ACCOUNT_ACTIVATION'
    ),
    CONSTRAINT ck_account_action_tokens_expiry CHECK (expires_at > created_at)
);
~~~

V20__create_owner_authorizations_and_account_action_tokens.sql

~~~sql
CREATE INDEX idx_account_action_tokens_user_purpose
    ON account_action_tokens (user_id, purpose, used_at);
~~~

V20__create_owner_authorizations_and_account_action_tokens.sql

~~~sql
CREATE UNIQUE INDEX uk_account_action_tokens_outstanding
    ON account_action_tokens (user_id, purpose)
    WHERE used_at IS NULL AND revoked_at IS NULL;
~~~
