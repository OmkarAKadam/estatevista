# ESTATEVISTA — API SPECIFICATION

## V3 release candidate routing

The packaged frontend calls the same origin at `/api/v1` and connects to `/ws`. The public application health document is `GET /api/v1/health`. Render checks `GET /actuator/health/readiness` for database availability. `GET /actuator/health/liveness` checks the process. Public probes omit diagnostic details. Hosted initialization has no HTTP endpoint. See the [acceptance checks](DEPLOYMENT_GUIDE.md#8-hosted-acceptance-checklist).

**Project:** EstateVista V2  
**Stage:** 1.5 — API Specification  
**API Style:** REST  
**API Version:** v1  
**Backend:** Java + Spring Boot  
**Database:** PostgreSQL  
**Status:** Proposed baseline — §25 records APPROVED clarifications; headers reconciled during Stage 1.6; Stage 1.9 audit corrections applied; Stage 6 Favorites and Inquiry decisions are recorded in the historical Stage 6 decision record and surfaced in §§9–10, §17, §19, §23, and §25.4 without changing this document's overall status

---

## V3 Stage 3.1 Google authentication endpoints

| Method and path | Contract |
|---|---|
| `GET /api/v1/auth/oauth/google/status` | Public, no-store JSON with boolean `enabled`, `linked` and `linkEligible`. The account-specific fields are false for anonymous callers and when Google is disabled. |
| `POST /api/v1/auth/oauth/google/link/start` | Requires an authenticated active BUYER, accepted origin and CSRF token, and JSON `{"currentPassword":"…"}`. Returns no-store JSON with `redirectUrl` set to `/oauth2/authorization/google?link`. |
| `GET /oauth2/authorization/google` | Browser navigation for Google sign-in or registration. The `link` parameter selects an unexpired intent from an authorized link start. |
| `GET /login/oauth2/code/google` | Google OIDC callback. Exchanges the code server-side and redirects to fixed login or profile destinations. Successful sign-in, registration and linking issue a fresh EstateVista session cookie. |

Link start uses `401` for missing authentication, `403` for failed origin/CSRF or an ineligible role, `404` when disabled, `409` for conflicts or an unsupported account state, `422` for incorrect or missing password confirmation, and `429` with `Retry-After` when throttled. Callback throttling also returns `429` with `Retry-After`. Other callback failures use fixed outcome markers. Google unlinking has no endpoint.

## V3 Stage 3.2 email API

| Route | Request and outcome |
|---|---|
| `POST /api/v1/auth/register` | Existing buyer registration body. With email enabled, a generic `202` response covers both new and duplicate addresses. A new buyer must confirm their email before sign-in. |
| `POST /api/v1/auth/activation/resend` and `/recovery/request` | Email-only requests. Return generic `202` responses when enabled and `503` when email is unavailable. |
| `POST /api/v1/auth/activation/confirm` | One-time `token` only. Activates the pending buyer. |
| `POST /api/v1/auth/recovery/complete` | `token` and `newPassword`. Resets or establishes the active verified buyer's password and revokes sessions. |
| `POST /api/v1/auth/reset-password` | Existing privileged invitation redemption using `token` and `newPassword`. The assigned role is preserved. |
| `POST /api/v1/contact` | `name`, `email`, `subject` and `message`. Returns `202` on provider acceptance or `503` when acceptance cannot be confirmed. |

All email mutations follow the existing origin and CSRF rules, including the established registration CSRF exception. Abuse throttling returns `429`. Privileged account creation and invitation reissue keep existing authorization and password confirmation. Email-enabled responses contain no raw invitation code.

# 1. Purpose

This document defines the API contract between the EstateVista frontend and backend.

It establishes:

- REST API conventions.
- Endpoint definitions.
- Request and response structures.
- Authentication and authorization requirements.
- Validation and error handling.
- Pagination, filtering, and sorting.
- WebSocket/STOMP messaging contracts.
- Image upload operations.
- Role-based access requirements.
- Functional requirement traceability.

The API specification is the communication contract for frontend and backend development.

# 2. API Architecture

## 2.1 Base URL

Development:

```text
http://localhost:8080/api/v1
```

Production:

```text
https://<backend-domain>/api/v1
```

All REST endpoints must use the `/api/v1/` prefix.

## 2.2 Communication Standards

| Item | Standard |
|---|---|
| API architecture | REST |
| Data format | JSON |
| Character encoding | UTF-8 |
| Authentication | Secure authenticated requests |
| HTTP methods | GET, POST, PUT, PATCH, DELETE |
| API version | v1 |
| Frontend communication | JavaScript Fetch API |
| Real-time communication | WebSocket + STOMP |
| Date/time format | ISO 8601 |
| Identifier format | UUID |

## 2.3 HTTP Methods

| Method | Purpose |
|---|---|
| GET | Retrieve resources |
| POST | Create resources or execute actions |
| PUT | Replace a resource |
| PATCH | Partially update a resource |
| DELETE | Remove a relationship or resource where permitted |

The backend should use appropriate HTTP methods rather than implementing every operation through POST.

# 3. Authentication and Authorization

Authentication is settled as a technical design by `SECURITY_ARCHITECTURE.md` SD-01: a server-side session with an opaque host-only `HttpOnly` cookie, Spring Session JDBC storage, and a session-bound CSRF token. Implementation is not complete in Stage 1.8; this section defines the contract the implementation must satisfy.

The API contract assumes that the backend can identify the authenticated user and their role for protected requests.

## 3.1 User Roles

| Role | Description |
|---|---|
| VISITOR | Unauthenticated user |
| BUYER | Registered property seeker |
| AGENT | Registered property agent |
| ADMIN | Platform administrator |

Visitors are not stored as user accounts.

## 3.2 Authorization Principles

1. Public endpoints must not require authentication.
2. Protected endpoints must require a valid authenticated account.
3. Buyers may access only their own private records.
4. Agents may manage only their assigned properties and authorized related records.
5. Administrators may access authorized platform-management operations.
6. The backend must validate ownership and assignment on every protected operation.
7. Frontend route protection is not a substitute for backend authorization.
8. Unauthorized resource access should not expose sensitive information.

## 3.3 Authentication API

| Method | Endpoint | Access | Description |
|---|---|---|---|
| POST | `/auth/register` | Visitor | Register buyer account |
| POST | `/auth/login` | Public | Authenticate user |
| POST | `/auth/logout` | Authenticated | End current session |
| GET | `/auth/me` | Authenticated | Retrieve current user |
| GET | `/auth/csrf` | Public | Issue session-bound CSRF token in `X-CSRF-TOKEN` header |
| POST | `/auth/forgot-password` | Public | Request password reset |
| POST | `/auth/reset-password` | Public, valid reset token | Reset password |

Registration is limited to buyer accounts. Agent and administrator accounts are created through authorized administrative workflows.

Authentication uses a server-side session with an opaque host-only `HttpOnly` cookie and a session-bound CSRF token exposed through the CORS-exposed `X-CSRF-TOKEN` response header; no JWT or cookie-based CSRF token is used. The token is returned on the login response, `GET /auth/me`, and the header-only `GET /auth/csrf` bootstrap; it must be echoed in the `X-CSRF-TOKEN` request header on state-changing requests and is held in memory by the frontend. No response body, including the CSRF bootstrap body, contains the token or an alternative token field. The CSRF mechanism is governed by `SECURITY_ARCHITECTURE.md` SD-05, SD-48, and SD-53. `POST /auth/reset-password` accepts a purpose-scoped token: a `PASSWORD_RESET` token (30-minute expiry) or an `ACCOUNT_ACTIVATION` token (72-hour expiry) issued when an administrator creates an agent. This reuses one contract instead of adding a duplicate activation endpoint.

### 3.3.1 Register Buyer

`POST /auth/register`

Request:

```json
{
  "firstName": "John",
  "lastName": "Doe",
  "email": "john@example.com",
  "password": "example-password",
  "phone": "+919876543210"
}
```

Success: `201 Created`

```json
{
  "success": true,
  "message": "Account registered successfully",
  "data": {
    "id": "uuid",
    "firstName": "John",
    "lastName": "Doe",
    "email": "john@example.com",
    "role": "BUYER",
    "accountStatus": "ACTIVE"
  }
}
```

Password values must never be returned in API responses. Registration and
activation reject whitespace-only passwords, and spaces within an otherwise
valid password remain significant.

Optional phone fields in registration, self-service profiles and managed accounts
accept up to 20 characters. A number contains ASCII digits and may include a
single leading `+`, spaces, hyphens and balanced parentheses around digit
groups. The server trims outer whitespace and stores local or international
formatting as supplied. Missing phone fields are optional and blank or null
values store SQL NULL when written. On a profile PATCH, omission preserves the
current phone and explicit null clears it. Invalid phone strings return
`400 VALIDATION_ERROR` with a `phone` field error.

### 3.3.2 Login

`POST /auth/login`

Request:

```json
{
  "email": "john@example.com",
  "password": "example-password"
}
```

Success: `200 OK`

```json
{
  "success": true,
  "message": "Login successful",
  "data": {
    "id": "uuid",
    "firstName": "John",
    "lastName": "Doe",
    "email": "john@example.com",
    "role": "BUYER"
  }
}
```

The authentication mechanism is a server-side session cookie as specified in `SECURITY_ARCHITECTURE.md` (SD-01, approved 11 November 2026). The response also carries the session-bound CSRF token in the `X-CSRF-TOKEN` response header; the token is not part of the JSON body.

### 3.3.3 Current User

`GET /auth/me`

Success: `200 OK`

```json
{
  "success": true,
  "data": {
    "id": "uuid",
    "firstName": "John",
    "lastName": "Doe",
    "email": "john@example.com",
    "role": "BUYER"
  }
}
```

`GET /auth/me` also returns the session-bound CSRF token in the `X-CSRF-TOKEN` response header. The JSON body never contains the token.

### 3.3.4 CSRF Bootstrap

`GET /auth/csrf`

Access: public. This compatibility bootstrap creates or resolves the anonymous server-side session and returns its session-bound token only in the `X-CSRF-TOKEN` response header. It is not an authentication endpoint and does not replace `GET /auth/me` as the authenticated bootstrap.

Success: `200 OK`

Headers:

```http
X-CSRF-TOKEN: <session-bound token>
Cache-Control: no-store
Access-Control-Expose-Headers: X-CSRF-TOKEN
```

Response body:

```json
{
  "success": true,
  "message": "CSRF token issued"
}
```

The body intentionally has no `data`, `token`, or `headerName` field. Clients must read the token from the CORS-exposed `X-CSRF-TOKEN` response header and send it back in the `X-CSRF-TOKEN` request header on `POST`, `PUT`, `PATCH`, and `DELETE` requests. No CSRF cookie or browser-storage mechanism is used. CORS exposes the header only to configured allowed origins; registration keeps its exact Origin/Referer validation.

# 4. User Management APIs

## 4.1 User Profile

| Method | Endpoint | Access | Description |
|---|---|---|---|
| GET | `/users/me` | Authenticated | Retrieve own profile |
| PATCH | `/users/me` | Authenticated | Update own profile |
| PATCH | `/users/me/password` | Authenticated | Change password |

Both profile responses include the account's role, account status and a boolean `emailVerified` derived from the stored email verification timestamp. Profile updates cannot change these fields.

## 4.2 Administrative User Management

| Method | Endpoint | Access | Description |
|---|---|---|---|
| GET | `/admin/users` | Admin | List users |
| GET | `/admin/users/{userId}` | Admin | Retrieve user |
| PATCH | `/admin/users/{userId}/status` | Admin | Change account status |

Agent account creation is handled separately through agent management.

# 5. Agent Management APIs

| Method | Endpoint | Access | Description |
|---|---|---|---|
| POST | `/admin/agents` | Admin | Create agent account |
| GET | `/admin/agents` | Admin | List agents |
| GET | `/admin/agents/{agentId}` | Admin | Retrieve agent |
| PATCH | `/admin/agents/{agentId}` | Admin | Update agent profile |
| PATCH | `/admin/agents/{agentId}/status` | Admin | Change agent status |
| GET | `/agents/me` | Agent | Retrieve own agent profile |
| PATCH | `/agents/me` | Agent | Update permitted profile fields |
| GET | `/agents/me/properties` | Agent | Retrieve assigned properties |
| GET | `/agents/me/inquiries` | Agent | Retrieve authorized inquiries |
| GET | `/conversations` (agent scope) | Agent | Retrieve conversations where the agent is the original `assigned_agent_id` (§11) |

Agent profile updates must not allow agents to modify their role, account status, or property assignments.

## 5.1 Create Agent

`POST /admin/agents`

Request:

```json
{
  "firstName": "Alex",
  "lastName": "Smith",
  "email": "alex@example.com",
  "phone": "+919876543210",
  "agencyName": "EstateVista Realty",
  "bio": "Residential and commercial property consultant"
}
```

Success: `201 Created`

The backend creates the agent account with `accountStatus = INACTIVE` and an associated agent profile, then issues a 256-bit single-use `ACCOUNT_ACTIVATION` token with a 72-hour expiry. The agent sets their own password by redeeming that token through `POST /auth/reset-password`; no temporary or admin-known password is returned, displayed, or emailed. Delivery depends on the email-provider prerequisite recorded in `SECURITY_ARCHITECTURE.md` SD-11/SD-12.

# 6. Property Management APIs

## 6.1 Property Endpoints

| Method | Endpoint | Access | Description |
|---|---|---|---|
| POST | `/properties` | Admin | Create property |
| GET | `/properties/{propertyId}` | Public, subject to visibility | Retrieve property details |
| PUT | `/properties/{propertyId}` | Assigned Agent / Admin | Replace property data |
| PATCH | `/properties/{propertyId}` | Assigned Agent / Admin | Partially update property |
| PATCH | `/properties/{propertyId}/status` | Admin / authorized Agent | Update listing status |
| DELETE | `/properties/{propertyId}` | Admin | Archive property |
| GET | `/admin/properties` | Admin | Retrieve all properties |
| GET | `/agents/me/properties` | Agent | Retrieve assigned properties |
| PATCH | `/admin/properties/{propertyId}/assignment` | Admin | Assign or reassign agent |

Property `PATCH` requests must contain at least one editable field. An empty
object is rejected with `400 VALIDATION_ERROR` and does not update the property
or create a property-update audit event.

Property creation and assignment must validate that the selected agent exists, has the `AGENT` role, and has an active account. Every property must be created with one primary agent; there is no unassigned property state (Database Design §6.3, §23.1.C; PRD PD-03).

The API must not expose archived or otherwise restricted properties through public discovery.

## 6.2 Create Property

`POST /properties`

Request:

```json
{
  "title": "Modern Family Villa",
  "description": "Spacious residential property.",
  "categoryId": "uuid",
  "subtypeId": "uuid",
  "listingType": "SALE",
  "primaryAgentId": "uuid",
  "price": 12500000,
  "currencyCode": "INR",
  "areaValue": 2400,
  "areaUnit": "SQ_FT",
  "location": {
    "addressLine": "Example Road",
    "locality": "Example Locality",
    "city": "Vadodara",
    "state": "Gujarat",
    "country": "India",
    "postalCode": "390001",
    "latitude": 22.3072,
    "longitude": 73.1812
  },
  "residentialDetails": {
    "bedrooms": 4,
    "bathrooms": 3,
    "balconies": 2,
    "furnishingStatus": "SEMI_FURNISHED",
    "parkingSpaces": 2
  },
  "amenityIds": [
    "uuid",
    "uuid"
  ]
}
```

Success: `201 Created`

The backend generates the property identifier and records the authenticated administrator as the creator. `primaryAgentId` is required, must reference an active `AGENT`, and is the property's primary assignment from creation onward.

The active property DTOs apply these rules.

| Field group | Contract |
|---|---|
| Basics | Create requires title (200 characters), description (10,000), category, subtype, listing type, primary agent, price, currency and location. Currency uses three uppercase letters. Price is positive with up to 12 integer and 2 fractional digits. Optional area is positive with up to 10 integer and 2 fractional digits, and area unit is limited to 20 characters. |
| Location | Requires city, state and country on create and PUT. Address line, locality, postal code and paired latitude/longitude are optional. Coordinates must be finite JSON numbers; latitude −90..90 and longitude −180..180; both are present together or absent together; at most 7 fractional digits; no silent rounding. Textual address, locality, city, state, country and postal information remain independent. See **Stage 4.1 coordinate contract** below. |
| Residential details | Bedrooms, bathrooms, balconies, floor number, total floors, parking spaces and furnishing status. Counts are nonnegative. |
| Commercial details | Parking spaces, floor number, total floors, washrooms, power backup and suitable-for text. Counts are nonnegative. |
| Amenities | The optional array contains amenity UUIDs. Property-specific checks and the database enforce category, subtype and amenity eligibility. |

PATCH updates supplied mutable fields. Price, listing type and location cannot be
cleared. Supplied city, state and country values must be nonblank. PUT uses the
same field allowlist with replacement validation. Both reject client-controlled
identity, ownership, category/subtype reassignment, audit, status and image
fields. Use the dedicated assignment, status and image routes for those
operations. The [property lifecycle](PROPERTY_DOMAIN_DESIGN.md#43-authoritative-transition-matrix-d-06)
defines legal status transitions and archive behavior.

## 6.3 Stage 4.1 coordinate contract

Property location fields are named **`latitude`** and **`longitude`** inside the
existing `location` object; responses repeat them in `location`. They are
independent of browser-derived user location. Public responses contain property
coordinates only; no private account or user-location data is added.

### Accepted values and persistence

- JSON number or `null`; numeric strings, booleans, arrays, objects, malformed
  numbers, `NaN`, infinities and numeric overflow are rejected.
- `latitude`: finite `-90 <= value <= 90`; `longitude`: finite
  `-180 <= value <= 180`.
- Both values are nullable but paired. Both absent/`null`, both valid, or
  neither may be used. A single value, including a single explicit `null`, is
  rejected when the merged request + stored value would leave a half-set pair.
- Values are stored in PostgreSQL `NUMERIC(10,7)`, with at most **7 fractional
  digits**. Trailing representation is normalized by PostgreSQL output, but
  EstateVista performs no rounding; extra meaningful or insignificant fractional
  digits beyond 7 are rejected.
- No verified coordinates means both fields are `null`; no coordinates are
  fabricated. Unlocated properties remain ordinary discoverable properties.
- Existing address/locality/postal fields are preserved.

### Create, update, omission, null, clearing

| Operation | Coordinate behavior |
|---|---|
| `POST /properties` with no `latitude`/`longitude`, or both `null` | Create without coordinates. |
| `POST /properties` with both valid numbers | Create paired coordinates. |
| `PATCH /properties/{propertyId}` with no location/coordinate fields | Preserve all stored values. |
| `PATCH` location with neither `latitude` nor `longitude` | Preserve stored paired or unpaired-with-neither coordinates. |
| `PATCH` location with only one coordinate | Reject unless the other member of the pair is already stored. |
| `PATCH` with both valid numbers | Set or replace both coordinates. |
| `PATCH` with both `latitude: null` and `longitude: null` | Clear both coordinates. |
| `PATCH` with one explicit `null` and the other omitted | Reject if the other member is currently stored. |
| `PUT /properties/{propertyId}` with coordinates omitted | Preserve stored coordinates; do not accidentally erase location. |
| `PUT` with both valid numbers | Replace both coordinates. |
| `PUT` with both explicit `null` values | Clear both coordinates. |
| `PUT` with one `null` / one value, or one member omitted while the other member would leave a half-set pair | Reject. |

Unrelated property edits never erase coordinates. Authorization, lifecycle,
ownership, session, CSRF, Origin, unknown-field and audit rules are unchanged.
Property creation requires `ADMIN`. Property update requires the assigned
`AGENT` or `ADMIN`, a valid session and CSRF token; coordinates confer no extra
permission. Public reads require no session but expose only published property
location; draft/unpublished properties remain hidden. Administrator and assigned
agent management responses use the same location projection.

### Example

```json
PATCH /api/v1/properties/uuid
{
  "location": { "latitude": 22.3072, "longitude": 73.1812 },
  "title": "Satellite family home"
}
```

Response `location` includes `"latitude": 22.3072`, `"longitude": 73.1812`;
all other location fields are unchanged. `latitude` and `longitude` are `null`
when no verified coordinates are recorded. Standard `VALIDATION_ERROR` (400)
is returned for paired/range/precision/pairing violations; `BAD_REQUEST` (400)
for malformed numbers or representations; `FORBIDDEN` (403) / `UNAUTHORIZED`
(401) for authorization failures. No coordinate-specific error code is added.

# 7. Property Discovery APIs

These endpoints support the public property discovery experience.

**Public visibility rule (C-10 / D-08).** Public discovery and public detail return only `PUBLISHED` properties and their publicly servable images. `DRAFT`, `UNAVAILABLE`, `SOLD`, `RENTED`, and `ARCHIVED` records are excluded from public list, featured, recent, related, detail, and image responses. Authorized participants retain access to historical references through authenticated surfaces (favorites, inquiries, conversations, and agent/admin management). The rule adds no status and changes no lifecycle. Requests for a non-published property return `404` to an unauthenticated caller rather than disclosing existence.

| Method | Endpoint | Access | Description |
|---|---|---|---|
| GET | `/properties` | Public | Search and list properties |
| GET | `/properties/featured` | Public | Retrieve featured properties |
| GET | `/properties/recent` | Public | Retrieve recently published properties |
| GET | `/properties/{propertyId}/related` | Public | Retrieve related properties |
| GET | `/property-categories` | Public | Retrieve categories |
| GET | `/property-subtypes` | Public | Retrieve subtypes |
| GET | `/amenities` | Public | Retrieve amenities |

**Stage 5.2 implementation status.** All endpoints above are implemented except `/properties/featured`, which remains deliberately unmapped and denied by the security chain for anonymous and authenticated callers. No featured column or migration was introduced.

## 7.1 Search and Filtering

`GET /properties`

Supported query parameters:

| Parameter | Type | Description |
|---|---|---|
| `keyword` | String | Search title, description, city, or locality; maximum 100 characters |
| `categoryId` | UUID | Residential or commercial category |
| `subtypeId` | UUID | Property subtype |
| `listingType` | String | SALE or RENT (case-insensitive) |
| `minPrice` | Decimal | Minimum price |
| `maxPrice` | Decimal | Maximum price |
| `city` | String | City |
| `locality` | String | Locality |
| `minBedrooms` | Integer | Minimum bedroom count |
| `maxBedrooms` | Integer | Maximum bedroom count |
| `amenityIds` | UUID list | Required amenities; maximum 20 IDs |
| `minLatitude` | Decimal | Inclusive lower latitude bound; `-90..90` |
| `maxLatitude` | Decimal | Inclusive upper latitude bound; `-90..90` |
| `minLongitude` | Decimal | Inclusive lower longitude bound; `-180..180` |
| `maxLongitude` | Decimal | Inclusive upper longitude bound; `-180..180` |
| `sort` | String | Sorting option; blank defaults to `newest` |
| `page` | Integer | Zero-based page number |
| `size` | Integer | Results per page; default 12, maximum 100 |

### Geographic viewport filtering (Stage 4.1)

Geographic filtering is optional and attaches to this existing `GET /properties`
endpoint. **Supply all four `minLatitude`, `maxLatitude`, `minLongitude`, and
`maxLongitude`, or none.** Complete bounding boxes are inclusive on all four
edges. `minLatitude <= maxLatitude`, `minLongitude <= maxLongitude`, all values
must be finite in-range decimals, and blank/malformed/non-finite/out-of-range
values are rejected. Partial bounds and inverted bounds return
`VALIDATION_ERROR`; malformed number syntax returns `BAD_REQUEST`.

`minLongitude <= maxLongitude`; there is **no antimeridian wrapping**. A viewport
crossing ±180 must be split into two requests (`minLongitude..180` and
`-180..maxLongitude`). Longitude boundaries `-180`, `180`, and latitude boundary
`-90`, `90` are valid; `minLatitude=maxLatitude` or `minLongitude=maxLongitude`
is a valid inclusive point/strip viewport. No proximity ranking, radius search,
routing, or nearby-amenity query is added.

When a viewport is supplied, only `PUBLISHED` properties with **both**
coordinates inside the inclusive box match. Properties with no coordinates are
excluded from geographic results but remain available in ordinary discovery.
Every existing compatible filter composes with geographic bounds, including
`keyword`, `categoryId`, `subtypeId`, `listingType`, `minPrice`, `maxPrice`,
`city`, `locality`, `minBedrooms`, `maxBedrooms`, `amenityIds`, `sort`, `page`,
and `size`. Public published-property visibility and existing rate-limit and
query-abuse limits remain in force. No unlimited response is returned.

Ordering is the existing `sort` order with `id` as a deterministic tiebreaker;
geographic queries do not reorder by distance. Default `sort=newest`. Results
are paginated; `size` defaults 12 and is capped at 100; `page` is zero-based.
Response `meta` contains `page`, `size`, `totalElements`, `totalPages`, `hasNext`,
`hasPrevious`. **A bounded/paginated response is not implicitly complete.**
Use `meta.hasNext`, `meta.totalPages`, `meta.totalElements`, `page`, and `size`
to communicate incomplete/truncated map results. `hasNext=true`, or
`totalElements > (page + 1) * size`, indicates more matching results. Request
additional pages or narrow filters; there is no separate truncated flag.

```text
GET /properties?minLatitude=22.25&maxLatitude=22.35&minLongitude=73.15&maxLongitude=73.25&city=Ahmedabad&listingType=SALE&minPrice=500000&sort=price_asc&page=0&size=50
```

Example:

```text
GET /properties?categoryId=uuid&listingType=SALE&minPrice=5000000&maxPrice=15000000&city=Vadodara&page=0&size=12&sort=price_asc
```

Supported sorting:

- `newest`
- `oldest`
- `price_asc`
- `price_desc`

The backend must validate query parameters and enforce reasonable page-size limits.

Public search enforces the approved `SECURITY_ARCHITECTURE.md` §11.10 keyword and
`amenityIds` caps and returns `VALIDATION_ERROR` for violations. Invalid pages,
sizes, sorts, ranges, values and identifiers use the standard error envelope.
Blank optional filter text is ignored. Blank price and bedroom parameters
return `BAD_REQUEST`, and blank page or size parameters use their documented
defaults. Blank `sort` selects `newest` and sort names are case-sensitive.
`keyword` uses a parameterized SQL `LIKE` pattern with wildcard semantics.
Unknown query parameters are ignored. Public search, detail, related, recent
and reference routes retain their HTTP rate limits and `Retry-After` behavior.

Price filters are nonnegative decimals. If both bounds are supplied, the
minimum must be at most the maximum. Pagination rejects offsets beyond the
integer range supported by the persistence layer.

## 7.2 Property List Response

Success: `200 OK`

```json
{
  "success": true,
  "data": [
    {
      "id": "uuid",
      "title": "Modern Family Villa",
      "slug": "modern-family-villa",
      "category": "RESIDENTIAL",
      "subtype": "VILLA",
      "listingType": "SALE",
      "price": 12500000,
      "currencyCode": "INR",
      "city": "Vadodara",
      "locality": "Example Locality",
      "areaValue": 2400,
      "areaUnit": "SQ_FT",
      "bedrooms": 4,
      "bathrooms": 3,
      "primaryImageUrl": "https://example.com/image.jpg",
      "status": "PUBLISHED",
      "latitude": 22.3072,
      "longitude": 73.1812
    }
  ],
  "meta": {
    "page": 0,
    "size": 12,
    "totalElements": 48,
    "totalPages": 4,
    "hasNext": true,
    "hasPrevious": false
  }
}
```

Public responses must not expose private agent information, internal notes, or administrative fields.

# 8. Property Image APIs

| Method | Endpoint | Access | Description |
|---|---|---|---|
| POST | `/properties/{propertyId}/images` | Assigned Agent / Admin | Upload property image |
| GET | `/properties/{propertyId}/images` | Public, subject to visibility | Retrieve property images |
| PATCH | `/properties/{propertyId}/images/{imageId}` | Assigned Agent / Admin | Update image metadata |
| DELETE | `/properties/{propertyId}/images/{imageId}` | Assigned Agent / Admin | Remove image |
| PATCH | `/properties/{propertyId}/images/{imageId}/primary` | Assigned Agent / Admin | Set primary image |

## 8.1 Upload Contract

Uploads use `multipart/form-data` with one `file` part. The optional
`altText`, `isPrimary` and `sortOrder` fields each accept one value.

The backend validates:

- File type.
- File size.
- Image format.
- Property ownership or assignment.
- Upload authorization.

The backend uploads the file to the configured image-storage provider and stores its reference in PostgreSQL.

The storage provider's credentials must never be exposed to the browser.

Maximum file size, allowed formats, and image count remain pending configuration.

# 9. Favorites APIs

All paths in this section are relative to `/api/v1`.

| Method | Endpoint | Access | Description |
|---|---|---|---|
| POST | `/favorites/{propertyId}` | Buyer | Add favorite |
| DELETE | `/favorites/{propertyId}` | Buyer | Remove favorite |
| GET | `/favorites` | Buyer | Retrieve own paginated favorites |
| GET | `/favorites/{propertyId}/status` | Buyer | Check favorite status |
| GET | `/favorites/status?propertyIds=...` | Buyer | Check up to 100 favorite states in one request |

## 9.1 Add Favorite

`POST /favorites/{propertyId}`

Success: `201 Created` for a new favorite or `200 OK` for an existing favorite on a `PUBLISHED` property.

```json
{
  "success": true,
  "message": "Property added to favorites",
  "data": {
    "propertyId": "uuid",
    "isFavorite": true
  }
}
```

Buyer identity is derived only from the authenticated principal. The backend must preserve the `UNIQUE(buyer_id, property_id)` database constraint and handle concurrent duplicate additions safely. Adding a nonexistent or non-public property returns generic `404`; this restriction takes precedence over duplicate-add success. No soft-delete flag is introduced.

## 9.2 Remove Favorite

`DELETE /favorites/{propertyId}`

Success: `204 No Content` with no body for both an existing and a nonexistent favorite. Only the authenticated buyer's relationship is removed. A retained favorite for a non-public property remains removable.

## 9.3 Favorite Retention and Placeholder

New favorites may reference only `PUBLISHED` properties. Existing favorites remain stored when a property becomes `DRAFT`, `UNAVAILABLE`, `SOLD`, `RENTED`, or `ARCHIVED`; they are never automatically deleted. A non-public favorite returns only:

```json
{
  "propertyId": "uuid",
  "createdAt": "2026-11-24T10:30:00Z",
  "property": {
    "availability": "UNAVAILABLE",
    "placeholder": "Property no longer available"
  }
}
```

The `property` member is the restricted placeholder DTO; a published entry uses the approved public property summary from §7.2 in the same member. No unpublished title, price, description, image, address, agent detail, or internal lifecycle status is exposed. When the property becomes `PUBLISHED` again, the normal approved public-summary presentation is restored without creating a new favorite row.

## 9.4 Favorite List, Pagination, and Status

`GET /favorites?page=0&size=12&sort=newest`

The default size is 12, the maximum is 100, and `sort` accepts only `newest` (default) and `oldest`. Ordering uses `createdAt` with a deterministic UUID tiebreak. Each published entry contains `propertyId`, `createdAt`, and the approved public property summary from §7.2; a non-public entry uses the restricted object in §9.3. The response retains the standard `data` plus `meta` envelope.

`GET /favorites/{propertyId}/status` returns `{ "propertyId": "uuid", "isFavorite": false }` inside `data`.

`GET /favorites/status?propertyIds=<uuid1>,<uuid2>` is the approved batched status route. `propertyIds` is a single comma-separated list of canonical lowercase UUIDs; missing, empty, malformed, or more than 100 supplied values return `400`. Exact duplicates are de-duplicated after validation and returned once in first-occurrence order. The response is:

```json
{
  "success": true,
  "data": {
    "favorites": [
      { "propertyId": "uuid", "isFavorite": true },
      { "propertyId": "uuid", "isFavorite": false }
    ]
  }
}
```

The route reports only the authenticated buyer's state. Nonexistent and non-public identifiers produce `isFavorite: false`; no property existence or unpublished information is disclosed. Private favorite responses set `Cache-Control: no-store`. Homepage and listing cards use one batched request per displayed collection; the favorites page remains paginated, and no personalized favorite flag is added to public property responses. Bounded `buyer_id`/`property_id IN (...)` queries are required, with no per-card N+1 behavior. Stale in-flight responses are ignored; in-memory state is reset on logout, account change, and expired-session detection.

# 10. Inquiry APIs

| Method | Endpoint | Access | Description |
|---|---|---|---|
| POST | `/properties/{propertyId}/inquiries` | Buyer | Submit inquiry |
| GET | `/inquiries/me` | Buyer | Retrieve own inquiries |
| GET | `/inquiries/{inquiryId}` | Buyer / Authorized Agent / Admin | Retrieve inquiry |
| GET | `/agents/me/inquiries` | Agent | Retrieve authorized inquiries |
| GET | `/admin/inquiries` | Admin | Retrieve all inquiries |
| PATCH | `/inquiries/{inquiryId}/status` | Authorized Agent / Admin | Update inquiry status |

## 10.1 Submit Inquiry

`POST /properties/{propertyId}/inquiries`

Request:

```json
{
  "subject": "Interested in this property",
  "message": "I would like to schedule a property visit."
}
```

Success: `201 Created`

```json
{
  "success": true,
  "message": "Inquiry submitted successfully",
  "data": {
    "id": "uuid",
    "propertyId": "uuid",
    "status": "NEW",
    "createdAt": "2026-11-06T10:30:00Z"
  }
}
```

The buyer identity and assigned agent must be derived from authenticated backend context and current property assignment, not trusted from client-supplied identifiers.

The original agent assignment must be retained on the inquiry.

Administrative access to an inquiry is limited to the inquiry record, its metadata, and its message. It does not grant access to any conversation or message transcript (API §25.1.E; UI D-16).

## 10.2 Stage 6 Approved Inquiry Contract

All paths in this section are relative to `/api/v1`. The table above is reconciled into the following single authoritative endpoint inventory; repeated buyer-route descriptions in other sections are superseded by it.

| Method | Endpoint | Authority | Success behavior |
|---|---|---|---|
| POST | `/properties/{propertyId}/inquiries` | Authenticated BUYER | `201` new inquiry with `NEW` status |
| GET | `/inquiries/me` | Buyer owner | `200` paginated buyer inquiry history |
| GET | `/inquiries/{inquiryId}` | Buyer owner, historically assigned AGENT, or ADMIN | `200` inquiry detail |
| GET | `/agents/me/inquiries` | Authenticated AGENT | `200` paginated historically assigned inquiries |
| GET | `/admin/inquiries` | ADMIN | `200` paginated inquiry metadata |
| PATCH | `/inquiries/{inquiryId}/status` | Historically assigned active AGENT or ADMIN | `200` updated inquiry detail |

No buyer close, withdraw, reopen, or modify route is approved. Buyer inquiry status is read-only.

**Request and DTO rules.** `subject` is optional, may be omitted or `null`, and is at most 200 characters when supplied. `message` is required, nonblank after trimming, and at most 5,000 characters. Client-supplied `buyerId`, `agentId`, `assignedAgentId`, owner, actor, `status`, `resolvedAt`, or initial-status fields are rejected with `400`. Actor and assignment values are derived server-side. A new inquiry requires a `PUBLISHED` property and an eligible active assigned AGENT; those conditions are rechecked transactionally during creation. The buyer and agent values are derived from `AuthenticatedAccount`, and the original `assigned_agent_id` is never rewritten by later property reassignment.

Inquiry detail `data` contains `id`, `propertyId`, `propertyTitle` or generic unavailable placeholder, `buyerId`, `assignedAgentId`, `buyerName`, `assignedAgentName`, `subject`, `message`, `status`, `resolvedAt`, `createdAt`, and `updatedAt`. List responses exclude `message` but otherwise use the same fields within the standard `data` plus `meta` envelope. The name fields are display names for authorized inquiry viewers. Admin detail access does not include conversations or message transcripts.

**Status transitions.** The approved statuses are `NEW`, `IN_PROGRESS`, `RESOLVED`, and `CLOSED`. Permitted transitions are `NEW → IN_PROGRESS`, `NEW → CLOSED`, `IN_PROGRESS → RESOLVED`, `IN_PROGRESS → CLOSED`, and `RESOLVED → CLOSED`; `CLOSED` is terminal. An invalid transition returns `409`. Repeating the current status is an idempotent `200` with unchanged `resolvedAt`, `updatedAt`, and no duplicate audit record. Entering `RESOLVED` sets `resolvedAt`, which is retained afterward; direct closure leaves it `null`. Every real transition creates an `INQUIRY_STATUS_CHANGED` audit record with IDs, actor, before/after status, time, and correlation ID, but no inquiry content. Concurrent status changes must be serialized or otherwise protected against invalid transitions and lost updates.

**Duplicate policy.** At most one active inquiry may exist per buyer/property pair. `NEW` and `IN_PROGRESS` are active; `RESOLVED` and `CLOSED` are inactive and permit a new inquiry. Duplicate active submissions return `409`. A PostgreSQL partial unique index is mandatory; service checks alone are insufficient. Existing inquiries are never silently merged, overwritten, or deleted.

**Pagination, sorting, and errors.** Inquiry lists use `page=0`, `size=20` default, maximum `100`, `sort=newest` default, and `sort=oldest`; `status` accepts `NEW`, `IN_PROGRESS`, `RESOLVED`, or `CLOSED`. Ordering uses `createdAt` with a deterministic UUID tiebreak. Unsupported sort fields, invalid statuses, and invalid pagination return `400`. Unauthorized and nonexistent records both return the same generic `404` standard envelope. No private-existence hint, SQL detail, stack trace, inquiry content in URLs/logs/toasts, or other user's private data is exposed.

# 11. Conversation APIs

Conversations are property-specific and persistent.

| Method | Endpoint | Access | Description |
|---|---|---|---|
| POST | `/properties/{propertyId}/conversations` | Buyer | Create or retrieve conversation |
| POST | `/inquiries/{inquiryId}/conversation` | Inquiry's recorded agent | Create or open an inquiry response thread |
| GET | `/conversations` | Buyer / Agent | Retrieve accessible conversations |
| GET | `/conversations/{conversationId}` | Participants | Retrieve conversation details |
| GET | `/conversations/{conversationId}/messages` | Participants | Retrieve message history |
| PATCH | `/conversations/{conversationId}/read-state` | Participants | Update read progress |
| PATCH | `/conversations/{conversationId}/status` | Original assigned agent | **Deferred beyond Stage 7 by P-04**; not implemented or mapped in Stage 7 |

Administrators do not have conversation access or conversation-status authority in the MVP. They may view inquiry metadata and the inquiry message, but not conversations or message transcripts (Database Design §23.1.D; API §25.1.E; UI D-16).

## 11.1 Create or Retrieve Conversation

`POST /properties/{propertyId}/conversations`

Request body: none.

The backend must distinguish retrieval of an existing conversation from creation of a new one:

1. Identify the authenticated active buyer from the server-side session.
2. Check whether the permanent `(buyer_id, property_id)` conversation already exists.
3. If it exists and the requester is an authorized active original participant, return it with `200` regardless of the property's later status or current assignment. Never mutate its participants or snapshot.
4. Otherwise, require a `PUBLISHED` property, an active `BUYER` and an active `AGENT` as the current primary agent. A non-eligible or nonexistent property returns generic `404` (P-13).
5. Within a transaction, lock and refresh the property and user rows in stable UUID order, create the conversation with the current agent as the immutable `assigned_agent_id`, and rely on `uk_conversations_buyer_property` as the concurrency authority. On a unique violation, re-read and return the existing conversation; never return `409`.
6. Create participant read-state records for the buyer and original assigned agent.

The first message, like every subsequent message, is sent through the approved messaging mechanism (`/app/chat.send`). Conversation creation does not accept or persist an `initialMessage` (API §25.1.A). If the original assigned agent is inactive, protected messaging in that conversation is disabled and no fallback or transfer is created (P-03).

Success: `200 OK` for an existing conversation or `201 Created` for a new conversation.

Response:

```json
{
  "success": true,
  "data": {
    "conversationId": "uuid",
    "propertyId": "uuid",
    "propertyTitle": "string",
    "propertyStatus": "PUBLISHED",
    "buyerId": "uuid",
    "assignedAgentId": "uuid",
    "unreadCount": 0,
    "lastMessageId": "uuid or null",
    "lastMessageAt": "timestamp or null",
    "createdAt": "2026-11-06T10:30:00Z"
  }
}
```

`unreadCount` is participant-specific and is included in both conversation list and detail responses (P-10). The database unique constraint on `(buyer_id, property_id)` is the concurrency authority for creation.

### 11.1.1 Reply to an inquiry

`POST /inquiries/{inquiryId}/conversation` takes the inquiry ID and requires an active agent session and CSRF token. The request has no body fields. The server derives the buyer, property, and agent from the inquiry and verifies that the session belongs to its recorded agent.

- `201` creates a thread when the property is published, its current primary agent is the recorded agent, and both participants have active eligible accounts.
- `200` reopens the same agent's historical thread even if the property's current status or assignment changed. Both participants must still be eligible.
- `404` covers unknown inquiries, unrelated agents, and ineligible participants or properties.
- `409` indicates an existing thread with a different agent. The response omits that conversation's identifiers and content.

The route uses the conversation response from §11.1, `Cache-Control: no-store`, and the shared authenticated API rate limit. Buyer and agent creation serialize on the property and share the existing unique constraint. Creation initializes both read positions and leaves inquiry status unchanged. Messages and buyer notifications use the existing STOMP path.

## 11.2 Retrieve Messages

`GET /conversations/{conversationId}/messages?limit=30[&before=<cursor>|&after=<cursor>]`

Message history is the approved cursor-pagination exception to the generic zero-based offset rules in §18. There is no `page`, `size`, `totalElements` or `totalPages` parameter for this endpoint.

- Retrieval order is latest-first: `sentAt DESC, id DESC`.
- The caller renders the loaded window in chronological order (oldest at the top, newest at the bottom).
- `limit` defaults to `30` and has a maximum of `100`; invalid values return `400`.
- `before` returns the next older page; `after` returns messages newer than the cursor for reconnection recovery. `before` and `after` are mutually exclusive.
- A cursor is an opaque server-validated encoding of `(sentAt, id)`. A malformed, foreign-conversation or tampered cursor returns `400`; message content is never encoded in a URL.
- Concurrent inserts, reconnect recovery and commit/timestamp order differences must not shift, duplicate or omit rows.

Success: `200 OK`

```json
{
  "success": true,
  "data": [
    {
      "id": "uuid",
      "conversationId": "uuid",
      "senderId": "uuid",
      "messageType": "TEXT",
      "content": "Is this property still available?",
      "idempotencyKey": "uuid",
      "sentAt": "2026-11-06T10:30:00Z"
    }
  ],
  "meta": {
    "limit": 30,
    "nextCursor": "opaque cursor or null",
    "hasMore": true
  }
}
```

The V19 index `(conversation_id, sent_at, id)` supports this order. No monotonic sequence column is introduced by Stage 7.1.

# 12. Message APIs

Message sending is handled through WebSocket/STOMP for real-time delivery.

REST is used for retrieving message history and related operations.

| Method | Endpoint | Access | Description |
|---|---|---|---|
| GET | `/conversations/{conversationId}/messages` | Participants | Retrieve message history |
| PATCH | `/conversations/{conversationId}/read-state` | Participants | Update read position |

The backend must verify conversation participation before returning messages or updating read state.

# 13. Notification APIs (Stage 8.3 final contract)

| Method | Endpoint | Access | Description |
|---|---|---|---|
| GET | `/api/v1/notifications` | Any authenticated active account | Retrieve own notifications |
| GET | `/api/v1/notifications/unread-count` | Any authenticated active account | Retrieve authoritative own unread count |
| PATCH | `/api/v1/notifications/{notificationId}/read` | Notification owner | Mark one own notification as read |
| PATCH | `/api/v1/notifications/read-all` | Any authenticated active account | Mark own unread notifications as read |

PostgreSQL is authoritative. Recipient identity is resolved only from the trusted server-side session principal. `resourceType`/`resourceId` are informational polymorphic references and never grant access to the underlying resource. Administrators use these REST routes; they do not gain notification WebSocket access or private-chat access. Public request/response fields, ordering, pagination, recipient scope, read-state semantics and error envelopes are unchanged.

Durable per-recipient event identity uses server-owned `event_key` (V21); it is not accepted from clients and no notification text deduplication occurs. Conflict retries produce at most one notification per `(recipient, event_key)`; distinct logical events for the same recipient and the same event for distinct recipients remain separate. Realtime messages are recovery hints; repeated delivery hints do not change REST authority.

Retention (implemented scheduled pruning, not an API change): read notifications are eligible `retention-days` (default **365**) after `read_at`; **unread notifications are retained indefinitely**; read rows without `read_at`, unexpired read rows, recently read rows and all unread rows remain. Cleanup runs hourly by default with initial delay 1 hour, removes at most `batch-size` (default **500**) per transaction and `max-batches-per-run` (default **10**) batches per run, ordered oldest eligible first with a UUID tie-break. `app.notification-retention.enabled=false` (`APP_NOTIFICATION_RETENTION_ENABLED=false`) disables cleanup; restart reconstructs eligibility from PostgreSQL; no in-memory checkpoint or recipient-wide deletion exists. Failures are logged safely, completed batches remain committed, repeated execution is safe. Only notification rows are deleted; unread-count correctness and recipient isolation are preserved. Configuration: `app.notification-retention.retention-days`, `.batch-size`, `.max-batches-per-run`, `.poll-ms`, `.initial-delay-ms`; environment names are in Database Design §12.1.

## 13.1 Collection

Query parameters:

| Parameter | Default | Rule |
|---|---|---|
| `page` | `0` | Zero or greater |
| `size` | `20` | `1`–`50` inclusive |
| `isRead` | absent | Optional `true`/`false`; absent means all states |

Ordering is fixed: `createdAt` descending, then notification `id` descending. Empty results return `data: []` with accurate zero metadata. Pagination metadata is a sibling of `data`; it is never nested inside the payload.

```json
{
  "success": true,
  "data": [
    {
      "id": "uuid",
      "type": "NEW_MESSAGE",
      "title": "New message",
      "body": "You have a new conversation message.",
      "resourceType": "CONVERSATION",
      "resourceId": "uuid",
      "isRead": false,
      "readAt": null,
      "createdAt": "2026-11-06T10:30:00Z"
    }
  ],
  "meta": {
    "page": 0,
    "size": 20,
    "totalElements": 1,
    "totalPages": 1,
    "hasNext": false,
    "hasPrevious": false
  }
}
```

## 13.2 Unread count

```json
{ "success": true, "data": { "count": 7 } }
```

The count is computed from `notifications.recipient_id = principal.id AND is_read = false`. No account other than the authenticated recipient is consulted.

## 13.3 Read-state mutations

`PATCH /notifications/{notificationId}/read` returns `ApiResponse<NotificationResponse>`. A missing or foreign notification produces a generic `403` without revealing whether the identifier exists. Repeating the operation is idempotent: `is_read` remains `true` and the original `read_at` is preserved.

`PATCH /notifications/read-all` returns `ApiResponse<{ "updatedCount": number }>`. It atomically updates unread notifications owned by the principal visible to the statement at its start. A notification committed after that statement begins remains unread; REST list/unread-count is authoritative for recovery. Repeated calls return `updatedCount: 0`.

Reading a notification never changes a conversation read state, and reading a conversation never changes notification state.

```json
{ "success": true, "data": { "updatedCount": 3 } }
```

## 13.4 Errors, privacy, and limits

Anonymous, inactive, or suspended accounts receive `401`; a foreign notification receives generic `403`; invalid pagination/filter values receive `400`; unsupported notification paths and methods are denied by the filter chain. All successful and error responses for these routes use `Cache-Control: no-store`. All four routes consume the existing `authenticated-api` rate-limit bucket; exhaustion returns `429` with `Retry-After`. No request parameter, header, or body may carry a recipient identity.

## 13.5 Real-time notification events (Stage 8.3)

The only approved notification destination is `/user/queue/notifications` over native WebSocket/STOMP at `/ws`. Events are minimal, generic, and contain no message body, transcript, sender identity, recipient identity, cookie, token, or credential. The event `type` field is deliberately named `eventType` to avoid confusion with the stored notification `type`, reported as `notificationType`.

| `eventType` | Payload fields |
|---|---|
| `NOTIFICATION_CREATED` | `eventType`, `id`, `notificationType`, `title`, `resourceType`, `resourceId`, `isRead`, `createdAt` |
| `NOTIFICATION_READ` | `eventType`, `id`, `isRead`, `readAt` |
| `NOTIFICATIONS_READ_ALL` | `eventType`, `updatedCount`, `readAt` |

Creation, individual-read, and bulk-read events are emitted to every authorized connection of the recipient derived from trusted server state. Read events are recovery hints only: REST list/unread-count remains authoritative. Publication happens only after the creating or read-state transaction commits; a publication failure is logged without content and never rolls back or misreports a committed mutation. Connectivity is not guaranteed and exactly-once network delivery is not claimed.

# 14. Dashboard APIs (Stage 8.2 final contract)

| Method | Endpoint | Access | Description |
|---|---|---|---|
| GET | `/api/v1/dashboard/buyer` | `BUYER` only | Buyer dashboard data |
| GET | `/api/v1/dashboard/agent` | `AGENT` only | Agent dashboard data |
| GET | `/api/v1/dashboard/admin` | `ADMIN` only | Administrator dashboard data |

Success responses use `ApiResponse.success(data)` with `Cache-Control: no-store`. Anonymous requests return `401`; a valid session with the wrong role returns `403`; unlisted dashboard paths and non-GET methods are denied. All three routes consume the existing `authenticated-api` rate-limit bucket. Identity is derived only from the server-side session principal; no parameter, header, or body selects an account.

Counters are all-time current-state counts. Recent-activity lists cover the trailing 90 days, contain at most 10 items, and are ordered by `occurredAt` descending then `eventId` descending. Status maps always include every recognized status with zero defaults. Active inquiries are statuses `NEW` or `IN_PROGRESS`. Only count/projection data is returned; no raw entity, transcript, message body, or unbounded collection is exposed.

### Buyer dashboard

| Field | Type | Definition |
|---|---|---|
| `savedProperties.total` | number | Favorites owned by the authenticated buyer. |
| `savedProperties.published` | number | Subset whose current property status is `PUBLISHED`. |
| `inquiries.total` | number | All inquiries submitted by the buyer. |
| `inquiries.active` | number | Buyer inquiries in `NEW` or `IN_PROGRESS`. |
| `inquiries.byStatus` | object | Counts for `NEW`, `IN_PROGRESS`, `RESOLVED`, `CLOSED`. |
| `conversations.total` | number | Conversations from immutable buyer assignment. |
| `conversations.unreadMessages` | number | Visible incoming messages after the buyer's read position. An initialized state with no read position counts all visible incoming messages. A missing state row contributes zero. |
| `recentActivity` | array | Latest recipient-scoped generic notifications with `id`, `type`, `title`, `resourceType`, `resourceId`, `occurredAt`, `isRead`. Notification body is excluded. |

### Agent dashboard

| Field | Type | Definition |
|---|---|---|
| `assignedProperties.total` | number | Properties whose current `primaryAgent` is the authenticated agent. |
| `assignedProperties.published` | number | Current-assigned properties in `PUBLISHED`. |
| `assignedProperties.byStatus` | object | Current-assigned counts for all six recognized property statuses. |
| `inquiries.total` | number | Inquiries whose immutable `assignedAgent` is the authenticated agent. |
| `inquiries.active` | number | Historically assigned inquiries in `NEW` or `IN_PROGRESS`. |
| `inquiries.byStatus` | object | Historically assigned inquiry counts for all four statuses. |
| `conversations.total` | number | Conversations whose immutable `assignedAgent` is the authenticated agent. |
| `conversations.unreadMessages` | number | Visible incoming messages after the agent's read position. An initialized state with no read position counts all visible incoming messages. A missing state row contributes zero. |
| `recentActivity` | array | Latest recipient-scoped generic notifications using the buyer activity fields. |

Property reassignment changes only `assignedProperties`; it never rewrites historical inquiry or conversation assignment.

### Administrator dashboard

| Field | Type | Definition |
|---|---|---|
| `accounts.total` | number | All registered accounts. |
| `accounts.byRole` | object | Counts for `BUYER`, `AGENT`, `ADMIN`. |
| `accounts.byStatus` | object | Counts for `ACTIVE`, `INACTIVE`, `SUSPENDED`. |
| `accounts.byRoleAndStatus` | object | Nested role-to-status counts with zero defaults. |
| `properties.total` | number | All properties. |
| `properties.byStatus` | object | Counts for all six recognized property statuses. |
| `inquiries.total` | number | All inquiries. |
| `inquiries.byStatus` | object | Counts for all four recognized inquiry statuses. |
| `recentActivity` | array | Latest whitelisted audit rows with `id`, `action`, `entityType`, `entityId`, `occurredAt`. Only `PROPERTY_*` and `INQUIRY_STATUS_CHANGED` actions are included. |

The administrator response contains no conversations, messages, message bodies, transcripts, participant identifiers, actor names/emails, JSON audit snapshots, or security audit events.

D-32 is resolved in favor of `GET /api/v1/dashboard/admin`. The draft `/admin/overview` entry in §15 is not implemented or duplicated in Stage 8.2.

# 15. Administrative APIs

| Method | Endpoint | Access | Description |
|---|---|---|---|
| GET | `/admin/overview` | Admin | Platform overview |
| GET | `/admin/users` | Admin | User management |
| GET | `/admin/agents` | Admin | Agent management |
| GET | `/admin/properties` | Admin | Property management |
| GET | `/admin/inquiries` | Admin | Inquiry management |
| GET | `/admin/audit-history` | Admin | V3 read-only history. The V2 proposal `/admin/audit-logs` was never shipped. See the Stage 5.1 contract for scope restrictions. |

Administrative operations must be explicitly authorized.

Administrative access to private conversation content is not assumed by this specification. Any such access must be separately approved and audited.

**Audit-history scope disposition (V2.2, 9 December 2026).** Audit records are written by the application, and the administrator dashboard exposes a bounded `recentActivity` summary through `GET /api/v1/dashboard/admin`. The standalone `GET /admin/audit-logs` read-only history endpoint documented above is **not implemented in V2** and is explicitly deferred to V3. It has no controller mapping and remains behind the deny-by-default policy. The row and requirement are retained here to preserve the historical contract rather than silently deleting it. The deferred endpoint and its pagination, filtering and retention decisions are tracked in `docs/v3/V3_ROADMAP_AND_SCOPE.md`.

# 16. Standard Response Structure

Successful responses should follow a consistent structure.

```json
{
  "success": true,
  "message": "Operation completed successfully",
  "data": {}
}
```

For paginated responses:

```json
{
  "success": true,
  "data": [],
  "meta": {
    "page": 0,
    "size": 12,
    "totalElements": 100,
    "totalPages": 9,
    "hasNext": true,
    "hasPrevious": false
  }
}
```

The `message` field is optional for successful retrieval operations.

# 17. Error Handling

All API errors must follow a consistent structure.

```json
{
  "success": false,
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "The supplied data is invalid",
    "details": [
      {
        "field": "email",
        "message": "A valid email address is required"
      }
    ]
  },
  "timestamp": "2026-11-06T10:30:00Z",
  "path": "/api/v1/auth/register"
}
```

## 17.1 HTTP Status Codes

| Code | Meaning | Usage |
|---|---|---|
| 200 | OK | Successful retrieval or update |
| 201 | Created | Resource successfully created |
| 204 | No Content | Successful operation without response body |
| 400 | Bad Request | Invalid request |
| 401 | Unauthorized | Missing or invalid authentication |
| 403 | Forbidden | Authenticated user lacks permission |
| 404 | Not Found | Resource does not exist or is not accessible |
| 409 | Conflict | Duplicate or conflicting operation |
| 413 | Payload Too Large | Upload exceeds permitted size |
| 415 | Unsupported Media Type | Unsupported upload format |
| 422 | Unprocessable Entity | Valid request structure but invalid business state |
| 429 | Too Many Requests | Rate limit exceeded |
| 500 | Internal Server Error | Unexpected server error |
| 503 | Service Unavailable | Required service temporarily unavailable |

The API must not expose internal stack traces, SQL errors, database credentials, or sensitive implementation details.

Stage 6 Favorites and Inquiries use this standard envelope with `400` for invalid requests, `401` for unauthenticated requests, `403` for role-level denial, `404` for both missing and unauthorized resources, `409` for business-state conflicts, and `429` for rate-limit exceeded. Unauthorized and nonexistent resources are indistinguishable to callers. `429` responses include `Retry-After` reflecting every blocking limit, and that header is exposed to approved browser origins through the implemented CORS configuration. Private error/denial responses use `Cache-Control: no-store` under the Stage 6.2 security prerequisites recorded in the historical Stage 6 decision record §9.

# 18. Validation Requirements

The backend must validate all incoming requests.

Examples:

| Field | Validation |
|---|---|
| Email | Valid format and unique |
| Password | Meets approved security policy |
| First name | Required and length-limited |
| Property title | Required and length-limited |
| Property description | Required |
| Price | Positive numeric value |
| Currency | Valid supported currency code |
| Category | Must reference an existing category |
| Subtype | Must belong to selected category |
| Bedrooms | Non-negative integer |
| Bathrooms | Non-negative integer |
| Latitude | Optional but paired; finite between -90 and 90; NUMERIC(10,7); no extra fractional precision; explicit `null` clears both only when longitude is also `null` |
| Longitude | Optional but paired; finite between -180 and 180; NUMERIC(10,7); no extra fractional precision; explicit `null` clears both only when latitude is also `null` |
| Inquiry message | Required and length-limited |
| Chat message | Non-empty and length-limited |

Validation must be implemented in the backend even if equivalent frontend validation exists.

# 19. Pagination, Filtering and Sorting

List endpoints should support consistent pagination.

Standard parameters:

```text
?page=0&size=12&sort=createdAt,desc
```

Rules:

- Page numbering starts at zero.
- Default page size: 12 for property discovery.
- Default page size: 20 for administrative and management lists.
- Maximum page size: 100 unless a specific endpoint requires a stricter limit.
- Invalid sort fields must be rejected.
- Sorting must use an explicit allowlist.
- Large message histories must use the cursor contract in §11.2; they are the explicit exception to zero-based offset pagination.

## 19.1 Stage 6 Endpoint-Specific Contracts

Owner-approved Stage 6 values refine the generic framework for favorites and inquiries:

| Surface | Default page | Default size | Maximum size | Default sort | Allowed sort | Additional filter |
|---|---:|---:|---:|---|---|---|
| `/favorites` | 0 | 12 | 100 | `newest` | `newest`, `oldest` | none |
| Inquiry lists | 0 | 20 | 100 | `newest` | `newest`, `oldest` | `status` |

Every list uses `createdAt` with a deterministic UUID secondary ordering. Invalid page, size, sort, or status values return `400`. Exact route coverage and response DTOs are in §§9–10 and the historical Stage 6 decision record §5.

# 20. WebSocket and STOMP Architecture

REST handles normal resource operations. WebSocket/STOMP handles real-time messaging.

## 20.1 Connection Endpoint

```text
/ws
```

The endpoint is hosted by the Spring Boot backend. The approved design uses native WebSocket (no SockJS fallback) at `/ws`, with the same server-side session as REST, an exact `Origin` allowlist, and no query-string token (Security Architecture SD-01, SD-34, SD-48). The handshake is a `GET` and needs no CSRF token itself; the STOMP `CONNECT` frame must carry the session-bound token from the existing `X-CSRF-TOKEN` flow in a native header. Missing, invalid, stale or mismatched tokens and disallowed origins are rejected before subscriptions. Stage 7.2 implemented and verified this handshake/CONNECT boundary against real Spring Session JDBC sessions and native WebSocket/STOMP frames; the `X-CSRF-TOKEN` repository remains the single session-bound CSRF system. Exact production origins and the hostnames in SD-48 remain deployment configuration (P-12). No application chat handler, message persistence, frontend STOMP client, V19 migration, or Stage 7.3–7.7 acceptance scenario is claimed by Stage 7.2.

## 20.2 Client Subscription Destinations

| Destination | Purpose | Authorization |
|---|---|---|
| `/user/queue/messages` | Receive private messages | Authenticated user |
| `/user/queue/notifications` | Receive private notifications | Authenticated user |
| `/user/queue/errors` | Receive messaging errors | Authenticated user |

Clients must not subscribe directly to arbitrary conversation destinations without server-side authorization. Stage 7.2 enforces this allowlist, a three-subscription-per-connection cap, and fail-closed outbound authorization immediately before dispatch. Participant-scoped conversation delivery remains a Stage 7.4 obligation and is not claimed here.

## 20.3 Client Message Destinations

| Destination | Purpose |
|---|---|
| `/app/chat.send` | Send a message (Stage 7.2 permits only this STOMP destination; no application handler or persistence is implemented until Stage 7.4) |

## 20.4 Send Message Payload

Destination:

```text
/app/chat.send
```

Payload:

```json
{
  "conversationId": "uuid",
  "content": "I would like to schedule a visit.",
  "idempotencyKey": "uuid"
}
```

`idempotencyKey` is mandatory and must be a client-generated UUID reused for retries of the same logical message. The same key with the same content returns the existing persisted message; the same key with different content returns a safe conflict. The sender ID is derived from the authenticated connection; the client is never trusted to supply its own identity. Unknown fields, including `senderId`, `id`, `sentAt` and audit fields, are rejected or ignored and are never persisted. A native STOMP `receipt` header, if supplied, is transport metadata only and is not the persistence acknowledgement (P-05/P-08).

## 20.5 Incoming Message Event

Destination:

```text
/user/queue/messages
```

Authorized participants receive `MESSAGE_CREATED` frames:

```json
{
  "type": "MESSAGE_CREATED",
  "id": "uuid",
  "conversationId": "uuid",
  "senderId": "uuid",
  "messageType": "TEXT",
  "content": "I would like to schedule a visit.",
  "idempotencyKey": "uuid",
  "sentAt": "2026-11-06T10:30:00Z"
}
```

After commit, the sender alone also receives `PERSISTENCE_ACK` on the same user queue:

```json
{
  "type": "PERSISTENCE_ACK",
  "id": "uuid",
  "conversationId": "uuid",
  "idempotencyKey": "uuid",
  "sentAt": "2026-11-06T10:30:00Z"
}
```

No recipient-delivery or read-receipt frame is emitted. Native STOMP `RECEIPT` is not authoritative for application sends (F-7.1-01).

## 20.6 Read-State Updates

Read state is updated only through the REST endpoint:

```text
PATCH /conversations/{conversationId}/read-state
```

The `/app/chat.read` STOMP destination is not part of the contract and is not a read-receipt channel. Read state advances only for messages the participant actually viewed, is transactionally monotonic, and excludes the participant's own messages from that participant's unread count (P-07/F-7.1-06).

## 20.7 Messaging Rules

1. Authenticate WebSocket connections and require a valid session-bound CSRF token on STOMP CONNECT.
2. Validate authoritative session existence/expiry and account status at CONNECT, heartbeat and each protected frame; never rely solely on session-destruction events.
3. Validate conversation participation for every send operation and again immediately before every outbound dispatch.
4. Reject missing or reused-invalid `idempotencyKey` values according to the P-05 conflict rules; persist with the V19 unique constraint as authority.
5. Persist messages before broadcasting them; broadcast only to authorized participants derived from the conversation.
6. Send the application-level `PERSISTENCE_ACK` to the sender only after commit; emit no recipient or read receipts.
7. Retrieve history latest-first by `(sentAt DESC, id DESC)` with a deterministic cursor; render chronologically.
8. Handle disconnected users through REST cursor refresh and ID deduplication; never automatically replay an ambiguous mutation.
9. Advance read state only for viewed messages, transactionally and monotonically; expose only the requester's `unreadCount`.
10. Use server-side rate limits and message-size limits.

# 21. API Security Requirements

The backend must enforce:

- Authentication on protected endpoints.
- Role-based authorization.
- Resource ownership checks.
- Property assignment checks.
- Input validation.
- Rate limiting for sensitive endpoints.
- Secure password handling.
- Secure session or token management.
- CSRF protection where applicable to the selected authentication mechanism.
- CORS restrictions for approved frontend origins.
- Secure WebSocket authentication and authorization.
- Safe error responses.
- Audit logging for sensitive administrative operations.

The frontend must never contain database credentials, image-storage secrets, or backend private keys.

# 22. API-to-FRD Traceability

| API Group | Related FRD Requirements |
|---|---|
| Authentication | FR-AUTH-001 to FR-AUTH-009 |
| User Management | FR-USER-001 to FR-USER-004 |
| Property Management | FR-PROP-001 to FR-PROP-010 |
| Property Discovery | FR-DISC-001 to FR-DISC-010 |
| Favorites | FR-FAV-001 to FR-FAV-005 |
| Inquiries | FR-INQ-001 to FR-INQ-006 |
| Conversations and Messages | FR-CHAT-001 to FR-CHAT-014 |
| Notifications | FR-NOTIF-001 to FR-NOTIF-006 |
| Dashboards | FR-DASH-001 to FR-DASH-004 |
| Audit Logs | FR-AUDIT-001 to FR-AUDIT-004 |
| Validation and Error Handling | FR-VAL-001 to FR-VAL-005 |

Every functional requirement must map to an implemented endpoint, event, backend operation, or explicitly documented non-API behavior before its feature is considered complete.

# 23. Deferred API Decisions

The following details require final decisions during their corresponding implementation stages. Where a row records an already-approved design, the remaining item is implementation, verification, or deployment rather than an open design decision.

| Area | Deferred Decision |
|---|---|
| Authentication | Server-side session with an opaque host-only `HttpOnly` cookie and a session-bound CSRF token in the `X-CSRF-TOKEN` header (SD-01, SD-05, SD-48, SD-53; approved as designs). The SD-53 implementation and deployed-origin controls are described in [Security Architecture](SECURITY_ARCHITECTURE.md). Hosted verification remains open. |
| Registration | Email verification is deferred (SD-16); public buyer registration returns `ACTIVE`. Agent creation returns `INACTIVE` and uses a purpose-scoped `ACCOUNT_ACTIVATION` token through `POST /auth/reset-password` (SD-12; approved as a design; email delivery prerequisite) |
| Password Reset | 256-bit single-use token, SHA-256 hash at rest, 30-minute expiry, all sessions revoked (SD-11; approved as a design). The email provider, sender domain, and token-table migration remain implementation/deployment prerequisites |
| Authorization | Detailed role and resource permission matrix is defined in `SECURITY_ARCHITECTURE.md` §10 |
| Property Lifecycle | Final status transitions |
| Property Updates | Which property fields agents may edit |
| Property Assignment | Every property is created with one primary agent; there is no unassigned state |
| Property Images | Upload limits and supported formats. Image deletion uses the approved durable outbox: metadata and cleanup task commit together; provider cleanup is eventual and retried by a backend worker ([outbox decision](SYSTEM_ARCHITECTURE.md#durable-property-image-deletion)). |
| Search | Full-text search and geographic search implementation |
| Favorites | Stage 6 mutation, retention, pagination, and batch-status decisions are approved in §9 and the historical Stage 6 decision record §5.1; they were implemented and verified in Stage 6.7. |
| Inquiries | Stage 6 status transitions, duplicate policy, actor authority, pagination, and DTO rules are approved in §10.2 and the historical Stage 6 decision record §5.2; they were implemented and verified in Stage 6.7. Retention duration remains deferred. |
| Conversations | Resolved by P-02/P-03: permanent uniqueness and immutable original agent are retained; deactivation preserves history, disables protected messaging and introduces no fallback or transfer |
| Chat | Resolved as designs in the historical Stage 7 decision record: mandatory idempotency key, V19 constraint/index scope, cursor history, monotonic own read state and `unreadCount`, sender-only persistence acknowledgement, REST reconnection, STOMP `CONNECT` CSRF, publication eligibility, and Stage 7 status deferral. Editing, deletion, attachments, receipts, status mutation, exact hosted origins remain a release verification input |
| Chat Pagination | Resolved by P-06/F-7.1-04: latest-first deterministic cursor retrieval with chronological rendering |
| Notifications | Email delivery and notification preferences |
| Dashboard | Final metrics and aggregation requirements |
| Audit | Retention period and exact audited operations |
| API Rate Limits | Stage 6 favorites/inquiry route limits are approved in `docs/SECURITY_ARCHITECTURE.md` §11.9 and the historical Stage 6 decision record §5.4; they were implemented and verified in Stage 6.7. Other endpoint-specific limits remain deferred. |
| API Documentation | OpenAPI/Swagger configuration |

Remaining decisions must be approved before implementing the corresponding functionality; the Stage 6 favorites, inquiry, and route-limit rows above are closed by the Stage 6.7 verification evidence.

# 24. Final Design Summary

This API specification establishes the initial communication contract for EstateVista V2.

It covers:

- Authentication and user management.
- Agent management.
- Property creation and management.
- Public property discovery.
- Property image operations.
- Favorites.
- Buyer inquiries.
- Property-specific conversations.
- Real-time messaging.
- Notifications.
- Role-specific dashboards.
- Administrative operations.
- Validation and error handling.
- Security and authorization.

The API follows REST conventions for standard operations and WebSocket/STOMP for real-time chat.

The specification is designed to support independent frontend and backend development while maintaining a consistent contract.

# 25. Final Technical Review & Approved Clarifications

**Review Status:** APPROVED  
**Stage:** 1.5 — API Specification  
**Project:** EstateVista V2

The API specification has been reviewed for consistency, endpoint coverage, authorization, database compatibility, and alignment with the approved functional requirements.

The overall API structure is accepted as the implementation baseline, subject to the following clarifications.

## 25.1 Required API Clarifications

### A. Conversation Creation and Message Sending

Conversation creation and message sending must be separate operations.

`POST /properties/{propertyId}/conversations` must:

- Create a conversation if one does not exist.
- Return the existing conversation if one already exists.
- Never create duplicate conversations.
- Never resend an initial message when returning an existing conversation.

The `initialMessage` field has been removed from the conversation creation request and must not be reintroduced (API §11.1).

The first message, like subsequent messages, must be sent through the approved messaging mechanism.

### B. Read-State Handling

The REST endpoint is the only read-state mutation:

`PATCH /conversations/{conversationId}/read-state`

The `/app/chat.read` STOMP destination is not part of the approved contract and is not a read-receipt channel; it must not be introduced by assumption. Read state advances only for messages the participant actually viewed, within the same conversation, and the transactionally monotonic highest valid viewed position wins under concurrency. Only the requester's own `unreadCount` is returned in conversation list and detail responses (P-07/P-10, F-7.1-06). No read-receipt event or UI is approved.

### C. Property Archiving

`DELETE /properties/{propertyId}` represents logical archival, not physical deletion.

The operation must:

- Archive the property.
- Preserve its inquiries.
- Preserve its conversations.
- Preserve its messages.
- Preserve historical audit records.
- Prevent normal public discovery from returning it.

The backend must not cascade-delete historical business records.

### D. Featured Properties

The specification includes:

`GET /properties/featured`

The property data model must eventually support a featured-property designation.

Add a `is_featured BOOLEAN NOT NULL DEFAULT FALSE` field to the properties table through a future Flyway migration.

Only authorized administrators should be able to change featured status.

This is a schema clarification, not a reason to reopen the approved database design.

**Stage 5.2 verification:** no `is_featured` column or Flyway V18 exists. `GET /properties/featured` remains unmapped and is denied with `401` for anonymous callers and `403` for authenticated callers of every role.

### E. WebSocket Authorization

The WebSocket implementation must authenticate connections and authorize every messaging operation.

In particular:

- A new conversation is created only for a `PUBLISHED` property with an active buyer and an active current primary agent; an existing permanent conversation is retrieved by an authorized active original participant regardless of later property status or assignment (P-13, F-7.1-07).
- Clients cannot choose their sender identity, buyer identity, agent assignment, conversation snapshot or message identity.
- Clients cannot subscribe to arbitrary private conversation destinations.
- Only the original buyer and originally assigned agent can access a conversation; administrators are denied, and reassignment neither transfers history nor creates a second conversation for the same buyer/property (P-02).
- Conversation status mutation is deferred beyond Stage 7 by P-04; no `PATCH /status` route is implemented or mapped in Stage 7.
- Every `/app/chat.send` frame carries a mandatory client-generated UUID `idempotencyKey`. The V19 unique key `(conversation_id, sender_id, idempotency_key)` is the duplicate authority; the same key with different content returns a safe conflict (P-05).
- Message persistence must succeed before broadcasting, and participant/session/account authorization must be rechecked immediately before every outbound dispatch (F-7.1-03).
- After commit, a sender-only application `PERSISTENCE_ACK` correlated by idempotency key is emitted. Native STOMP `RECEIPT` is non-authoritative, and no recipient, delivery or read-receipt frame is emitted (P-08, F-7.1-01).
- Read state is REST-only and monotonic; only the requester's own `unreadCount` is returned in conversation list and detail responses (P-07/P-10).
- Reconnection reuses participant-scoped REST cursor history and deduplicates by server message ID; no separate sync endpoint is approved (P-09).

The exact authentication handshake is defined as a server-side session with an exact WebSocket `Origin` allowlist and no query-string token. The STOMP `CONNECT` frame must carry the session-bound token from the existing `X-CSRF-TOKEN` flow in a native header; missing, invalid, stale or mismatched tokens and disallowed origins are rejected before subscriptions (Security Architecture SD-01, SD-34, SD-40, SD-48; P-12/F-7.1-08). Exact production hostnames remain deployment-verification inputs.

### F. Agent and Inquiry Access

The agent inquiry endpoint must return only inquiries the agent is authorized to access.

Historical inquiry assignment must not automatically change when a property's current agent changes.

The same historical assignment principle applies to conversations.

### G. Property API Authorization

The following baseline must apply:

- Administrators create properties and assign agents.
- Assigned agents manage their authorized properties.
- Agents cannot independently reassign properties.
- Public users can only retrieve properties eligible for public display.
- Administrative operations must not rely on frontend restrictions.

### H. Response and Pagination Consistency

All paginated collection endpoints must follow the documented pagination structure.

All API errors must follow the standard error response format.

The backend should use consistent DTOs and response structures rather than exposing JPA entities directly.

### I. Public Property Visibility

Only `PUBLISHED` properties and their publicly servable images may be returned to unauthenticated callers. `DRAFT`, `UNAVAILABLE`, `SOLD`, `RENTED`, and `ARCHIVED` records must be excluded from public discovery, featured, recent, related, detail, and image responses. A request for a non-published property returns `404` to an unauthenticated caller rather than disclosing that the record exists.

Authorized participants may retrieve historical references through authenticated surfaces (favorites, inquiries, conversations, and agent/admin management). The rule adds no status and does not change the property lifecycle. It is recorded as the approved C-10/D-08 determination in `SECURITY_ARCHITECTURE.md` §18.7.

## 25.2 Approved API Design Decisions

| Area | Final Decision |
|---|---|
| API style | REST |
| API versioning | `/api/v1/` |
| Data exchange | JSON |
| Frontend communication | Fetch API |
| Backend | Spring Boot |
| Standard operations | REST |
| Real-time messaging | WebSocket + STOMP over native `/ws`; no SockJS fallback |
| Conversation initiation | Explicit buyer action or reply by an inquiry’s recorded agent under §11.1.1; new creation requires a `PUBLISHED` property plus active buyer and active current agent; no `initialMessage` |
| Conversation uniqueness | Permanent `UNIQUE(buyer_id, property_id)` with immutable original `assigned_agent_id`; no transfer on reassignment |
| Message history pagination | Latest-first cursor by `(sent_at DESC, id DESC)` with chronological client rendering; no new sequence column |
| Message identity and duplicates | Server-generated message ID/timestamp plus mandatory client UUID `idempotencyKey` and V19 unique constraint |
| Send acknowledgement | Sender-only application `PERSISTENCE_ACK` after commit; native STOMP `RECEIPT` is non-authoritative |
| WebSocket CSRF | Session-bound token from the `X-CSRF-TOKEN` flow in a STOMP `CONNECT` native header with exact `Origin` validation |
| Read state | REST-only monotonic advancement for viewed messages; participant-specific `unreadCount`; no read or delivery receipts |
| Conversation status mutation | Deferred beyond Stage 7 by P-04; no `PATCH /status` implementation in Stage 7 |
| Identifiers | UUID |
| Pagination | Zero-based for standard collections; cursor for message history as specified in §11.2 |
| Default property page size | 12 |
| Default management page size | 20 |
| Maximum general page size | 100 |
| Property-specific chat | One conversation per buyer-property |
| Message persistence | PostgreSQL |
| Image storage | External object storage |
| Authorization | Backend-enforced |
| API error structure | Standardized JSON |
| API documentation | OpenAPI/Swagger decision deferred |
| Authentication | Server-side session with an opaque host-only `HttpOnly` cookie (SD-01) |
| CSRF | Session-bound synchronizer token in the `X-CSRF-TOKEN` request header, exposed through CORS (SD-05, SD-53) |
| Agent activation | `INACTIVE` creation plus purpose-scoped `ACCOUNT_ACTIVATION` token redeemed through `POST /auth/reset-password` (SD-12) |
| Public property visibility | `PUBLISHED`-only public retrieval (C-10/D-08) |

## 25.3 Implementation Restrictions

1. Do not introduce React or another frontend framework.
2. Do not expose backend secrets in frontend code.
3. Do not trust client-supplied user identities.
4. Do not trust client-supplied agent assignments.
5. Do not allow buyers to access other buyers' private records.
6. Do not allow agents to access unauthorized properties or conversations.
7. Do not broadcast messages before successful persistence.
8. Do not physically delete historical conversations or messages through property archival.
9. Do not expose JPA entities directly as public API responses.
10. Do not introduce endpoints that conflict with the approved authorization model without documenting and reviewing the change.

## 25.4 Deferred Decisions

All decisions listed in Section 23 remain deferred unless explicitly resolved by this specification, the Stage 6 decision register, or the Stage 7 decision register.

Session authentication, session-bound CSRF, owner-issued privileged activation and public property visibility are implemented. The [security architecture](SECURITY_ARCHITECTURE.md) records the approved controls. Public self-service recovery and transactional email are V3 scope. Hosted session, proxy and origin checks remain in the [deployment guide](DEPLOYMENT_GUIDE.md). Favorites and inquiries follow §§9–10.

Stage 7.1 chat contracts are resolved by the historical Stage 7 decision record: V19 idempotency/index scope, latest-first cursor history, monotonic own read state and participant `unreadCount`, sender-only persistence acknowledgement, REST reconnection, STOMP `CONNECT` CSRF, creation eligibility versus historical retrieval, no status mutation in Stage 7, and the separate property `Message agent` action. Remaining deferred items are conversation status mutation (P-04/D-10), message editing/deletion/attachments/read and delivery receipts, a new V19 ordering-sequence column (D-11), and exact hosted origins (P-12). The vendored client provenance is in the [STOMP notice](../frontend/vendor/stompjs/7.5.0/NOTICE.md). Current upload limits and notification delivery are in §§8 and 13.

## 25.5 Final Approval

The API specification is accepted as the baseline for EstateVista V2 implementation.

The clarifications above must be reflected in the relevant API documentation and implementation tasks.

No major API redesign is required.

## Stage 8.4 privileged account management

The Stage 8 decision register ?6.1 governs the owner-only routes under `/api/v1/admin/users`. `GET` on the collection accepts zero-based `page` (default 0, maximum 10,000), `size` (default 20, maximum 100), optional literal case-insensitive substring `q` over first name, last name and email, plus optional `role` and `status`. Results exclude buyers and sort by creation timestamp and UUID, both descending. Page metadata sits beside `data`.

The collection accepts `POST` to provision an agent or administrator. Item `GET` returns safe metadata, and item `PATCH` edits first name, last name and phone. Item subroutes `PATCH /status`, `PATCH /role` and `PATCH /owner` accept only their respective new value and `currentPassword`. `POST /activation` on an item reissues an uninitialized account's token and requires `currentPassword`. Creation and reissuance return `account`, `activationToken` and `activationExpiresAt` under `data` once with `Cache-Control: no-store`.

The recipient sends `token` and `newPassword` as JSON to `POST /api/v1/auth/reset-password`, with a cookie and matching CSRF header from `GET /api/v1/auth/csrf` and an allowed Origin or Referer. The request body is the sole token transport. This endpoint initializes pending privileged accounts, consumes the token, and returns 200 without authenticating the recipient. Invalid, expired, revoked and consumed tokens return the same invalid-token response.

## Stage 5.1 business workflow contracts

These routes use the existing `/api/v1` prefix, success and error envelopes, session authorization, Origin policy and CSRF header. Lists return `data` and `meta` siblings. Pagination starts at zero, defaults to 20 and accepts up to 100 rows. Workflow history sorts by creation time and ID, both descending. Date filters accept ISO-8601 instants with inclusive `from` and exclusive `to`.

| Method and path | Access | Contract |
|---|---|---|
| POST `/properties/{id}/visits` | Buyer | `date` (ISO date), `time` (HH:mm IST), optional `message` (500 characters). Returns 201. |
| GET `/visits`, `/visits/{id}` | Buyer, agent, admin | Own, assigned, or all respectively. List supports `status` and `propertyId`. |
| PATCH `/visits/{id}` | Authorized participant or admin | `action` is CONFIRM, DECLINE, PROPOSE, ACCEPT, CANCEL or COMPLETE. PROPOSE requires a date and time. ACCEPT requires `expectedProposedAt` from the latest visit response. DECLINE requires `reason` and CANCEL accepts an optional reason, up to 500 characters. |
| POST `/properties/{id}/reports` | Buyer | `category` and optional `description` (1,000 characters, required for OTHER). Returns 201. |
| GET `/reports`, `/reports/{id}` | Buyer | Own report history and resolution. |
| GET `/admin/reports`, `/admin/reports/{id}` | Admin | Includes reporter name and ID. List filters by `status`, `category`, `propertyId`, `from`, and `to`. |
| PATCH `/admin/reports/{id}` | Admin | `action` is REVIEW, RESOLVE, DISMISS, WARN or UNPUBLISH. Final actions require a buyer-visible `reason` of up to 500 characters. |
| GET `/agents/{id}`, `/agents/{id}/properties` | Public | Eligible agent profile and paginated published property summaries. Property details and summaries expose `publicAgentId` when eligible. |
| GET, PUT `/agents/me/professional-profile` | Agent | Own settings. PUT replaces the professional fields below. Null clears optional fields and omitted contact opt-in defaults to false. |
| GET `/admin/audit-history` | Admin | Filters by `actorId`, exact uppercase `action` and `entityType`, and `from`/`to`. `scope` defaults to ADMINISTRATIVE. SECURITY requires an active owner capability. |

Visit `requestedAt`, `proposedAt` and `scheduledAt` represent the requested, proposed and confirmed start instants. Visits and administrative report responses include allowable `actions`. Private detail resources return a generic 404 for foreign IDs. State conflicts and active duplicates return 409. A buyer who has already submitted five reports in the past 24 hours receives 429.

Report category values are MISLEADING_INFORMATION, FRAUDULENT_LISTING, INAPPROPRIATE_IMAGES, DUPLICATE_LISTING, NO_LONGER_AVAILABLE, INCORRECT_LOCATION and OTHER. Report statuses are PENDING, UNDER_REVIEW, RESOLVED and DISMISSED. A terminal report separately records RESOLVED, DISMISSED, WARNING or UNPUBLISHED as its outcome.

Professional settings accept `biography` (1,000 characters), `experienceYears` (0–80), `agencyName` and `serviceArea` (150 characters each), `specialization` (RESIDENTIAL, COMMERCIAL or BOTH), `businessPhone`, `businessEmail`, and `publishBusinessContacts`. Public responses include display name, existing supported photo, membership date, actual published count and the approved professional fields. Business contacts appear only with opt-in.

Audit entries expose actor name and ID, action, target type and ID, event time, and allowlisted context. Request IDs, IP addresses, free-text reasons and arbitrary stored JSON are excluded from this response. The report detail endpoint provides the recorded resolution to its buyer and administrators.

## Stage 5.2 ranked related properties

`GET /api/v1/properties/{propertyId}/related` reuses the public property-card projection and the existing paged envelope. A reference must be published. The query excludes the reference and considers up to 96 recent published candidates with the same listing purpose and either the same city or exact subtype. Ranking awards 30 points for city, 25 for subtype, 25 for price within ±25% in the same currency, 15 for locality within the same city, and 5 for area within ±25% in the same unit. Missing, blank and incomparable values earn zero for that criterion. Equal scores use newest creation time and then descending ID. At most six ranked items are available across pages. The existing page and size validation applies.

Personalized discovery combines up to three distinct signals from successful browser-local views and the signed-in buyer’s existing published favorites. The browser retrieves related properties for those signals, merges and ranks them using the same criteria, and prefers qualifying results outside recent history and sampled favorites. When signals produce no alternatives, public discovery supplies a compatible-purpose fallback. With no available signals, the browser requests the newest published listings. The browser uses the existing public and favorites endpoints.
