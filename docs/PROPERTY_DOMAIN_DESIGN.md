# Property Domain and Lifecycle

This document owns D-06, the property lifecycle and transition matrix. The [API specification](API_SPECIFICATION.md#6-property-management-apis) describes the request contracts, the [database design](DATABASE_DESIGN.md#6-property-management) describes persistence, and the [security architecture](SECURITY_ARCHITECTURE.md#10-authorization-and-access-control) describes enforcement.

## 2. Design principles

| ID | Principle |
|---|---|
| P-1 | **Extend, do not duplicate.** The existing `property` entities, eight repositories, and Flyway V4–V8/V14 schema are the single source of truth. No new `Listing`, `RealEstateProperty`, or parallel image table is proposed. |
| P-2 | **Principal-derived actor identity.** `createdBy`, `updatedBy`, and an agent's ownership scope come from `AuthenticatedAccount.id()` resolved from the server-side session (VERIFIED mechanism: `AccountAuthorizationService`), never from a request body, query parameter, or header. |
| P-3 | **Backend-authoritative authorization.** Filter-chain role rules are necessary but insufficient; every property mutation and private read calls `ResourceAuthorizationService` (or a clearly named extension of it) before doing work. |
| P-4 | **No direct entity exposure.** All request/response shapes are DTOs, consistent with `API_SPECIFICATION.md` §25.3.9. |
| P-5 | **Fail closed and avoid enumeration.** Unknown/forbidden resources yield the same generic error where the caller is not authorized; public non-visible properties return `404`. |
| P-6 | **Schema changes are explicit.** `ddl-auto: validate` and Flyway `validate-on-migrate: true` mean any future change requires a new versioned migration and design approval. Stage 4.1 proposes none. |
| P-7 | **Preserve the approved security baseline**, including the open findings F-1…F-8. Stage 4.1 neither fixes nor closes them. |

---

## 3. Property information model

### 3.2 Property aggregate boundaries

```
Property (aggregate root, table: properties)
├── PropertyCategory      (ManyToOne, reference data)
├── PropertySubtype       (ManyToOne, reference data; must belong to category)
├── User primaryAgent     (ManyToOne, ACTIVE AGENT required)
├── User createdBy        (ManyToOne, session principal at creation)
├── User updatedBy        (ManyToOne, session principal at last mutation)
├── PropertyResidentialDetails  (OneToOne, shared PK; only for RESIDENTIAL)
├── PropertyCommercialDetails   (OneToOne, shared PK; only for COMMERCIAL)
├── PropertyAmenity[]     (join rows referencing Amenity reference data)
└── PropertyImage[]       (separate aggregate for lifecycle; refs only, no bytes)
```

- **Exactly one detail row per property**, selected by category. The database cannot enforce "exactly one and correct for category"; this is a **service-layer invariant** (per `PropertyResidentialDetails` Javadoc and DATABASE_DESIGN §6.5). No new table is needed.
- **Exactly one primary agent, no unassigned state** (VERIFIED `optional = false`, DB `NOT NULL`, DATABASE_DESIGN §6.3 rule 1, SD-35). Reassignment replaces `primary_agent_id` atomically.
- **Image rows are metadata only.** Bytes live in the approved external object store; the database stores provider, public ID, URL, alt text, ordering, and primary flag (VERIFIED V6).

### 3.4 Ownership derivation — explicit rule

| Situation | Trusted source | Client-supplied ownership identifier |
|---|---|---|
| Actor identity for create/update/status/image operations | `AuthenticatedAccount.id()` from session-resolved principal (`AccountAuthorizationService.requireActive`) | **Never trusted.** A body/query/header `createdBy`, `updatedBy`, `ownerId`, `agentId`, or `userId` is rejected as an unknown field. |
| AGENT ownership scope on an existing property | `Property.primaryAgent.id` compared with `AuthenticatedAccount.id()` via `ResourceAuthorizationService.requirePropertyAssignment` | Ignored; a client cannot claim another agent's property. |
| ADMIN creation/reassignment target (`primaryAgentId`) | Admin-supplied UUID is validated server-side against `users` (`role.name = 'AGENT'`, `account_status = 'ACTIVE'`) | Accepted **only** as an explicitly privileged assignment target on the two admin endpoints, and only after validation. It is not actor identity and is audited. This preserves FR-PROP-001 and DATABASE_DESIGN §6.3 rule 2. |
| Image ownership | Resolve `propertyId` from the path, verify `imageId` belongs to that property, then apply the property assignment policy | Client cannot supply an owning property or agent. |

**Security note (SD4-03).** The brief's instruction "never trust client-supplied ownership identifiers" is satisfied for actor identity and agent scope. The admin's `primaryAgentId` is a distinct, pre-existing business capability (assignment), not an ownership claim; treating it as untrusted-and-rejected would make admin creation impossible without an approved FRD change. This distinction must be preserved in implementation and tests. Unresolved U-02 asks whether a future stage should add agent self-service creation, which would remove the need for this field on that flow.

---

## 4. Property lifecycle design

### 4.1 Status evaluation

**VERIFIED:** `PropertyStatus` and `V5` allow `DRAFT`, `PUBLISHED`, `UNAVAILABLE`, `SOLD`, `RENTED`, `ARCHIVED` (`PROPERTY_DOMAIN_ASSESSMENT.md` §3.2–3.3).

**Final decision SD4-02 / D-04:** retain **exactly** `DRAFT`, `PUBLISHED`, `UNAVAILABLE`, `SOLD`, `RENTED`, `ARCHIVED`. Do **not** add `UNPUBLISHED` and do not create a seventh-status migration. `UNAVAILABLE` carries the approved "withdrawn from public visibility" semantics in C-10/D-08 and `API_SPECIFICATION.md` §7; adding another value would require migration and visibility re-approval with no distinct behaviour. `SOLD` and `RENTED` are outcome states already referenced by the approved public-visibility rule.

U-01 is **RESOLVED**: no distinct "temporarily hidden by agent" state exists in this scope. Any future proposal must be handled as a versioned schema/document change, not a code-only enum edit.

### 4.2 State meanings

| Status | Meaning | Public visibility (C-10/D-08) |
|---|---|---|
| `DRAFT` | Incomplete or not yet offered publicly. Created on admin creation. | Hidden |
| `PUBLISHED` | Active public listing. | Visible |
| `UNAVAILABLE` | Withdrawn / not currently available (the "unpublish" target). | Hidden |
| `SOLD` | Completed sale outcome; historical reference. | Hidden |
| `RENTED` | Completed rental outcome; historical reference. | Hidden |
| `ARCHIVED` | Logical deletion; retained for history. Terminal in MVP. | Hidden |

### 4.3 Authoritative transition matrix (D-06)

This is the single authoritative lifecycle table. It reconciles the former “no admin-only statuses for agents” wording in `SECURITY_ARCHITECTURE.md` §10.4.3: no status value is reserved from agents, but specific transitions are administrative. No approved role gate, endpoint, or visibility rule is changed.

| From | To | Actor | Conditions / effect |
|---|---|---|---|
| `DRAFT` | `PUBLISHED` | Assigned AGENT or ADMIN | Publication prerequisites satisfied; set `publishedAt = now`. |
| `PUBLISHED` | `UNAVAILABLE` | Assigned AGENT or ADMIN | Unpublish/withdraw. Preserve `publishedAt` as the last-publication time. |
| `UNAVAILABLE` | `PUBLISHED` | Assigned AGENT or ADMIN | Re-run publication prerequisites; refresh `publishedAt = now`. |
| `PUBLISHED` | `SOLD` | Assigned AGENT or ADMIN | Permitted only when `listingType = SALE`. |
| `PUBLISHED` | `RENTED` | Assigned AGENT or ADMIN | Permitted only when `listingType = RENT`. |
| `SOLD` | `PUBLISHED` | ADMIN only | Reopening a completed sale; re-run publication prerequisites and refresh `publishedAt`. |
| `RENTED` | `PUBLISHED` | ADMIN only | Reopening a completed rental; re-run publication prerequisites and refresh `publishedAt`. |
| `DRAFT`, `PUBLISHED`, `UNAVAILABLE`, `SOLD`, `RENTED` | `ARCHIVED` | ADMIN only | Logical archive via `DELETE /api/v1/properties/{propertyId}`; set `archivedAt = now`. |
| `ARCHIVED` | any | — | **Not permitted.** `ARCHIVED` is terminal; no unarchive flow. |
| `PUBLISHED` | `DRAFT` | — | **Not permitted.** Use `UNAVAILABLE` to withdraw. |
| `DRAFT` | `SOLD` / `RENTED` | — | **Not permitted.** A listing must be published first. |
| `SOLD` / `RENTED` | `UNAVAILABLE` | — | **Not permitted.** Admin reopening targets `PUBLISHED`; agents may then use the normal unpublish transition. |
| `UNAVAILABLE` | `SOLD` / `RENTED` | — | **Not permitted.** An outcome is recorded from `PUBLISHED` only. |
| any | itself | — | **Not permitted.** Same-status requests return `409 CONFLICT` and leave timestamps unchanged. |
| any other pair | — | — | **Not permitted.** Return `409 CONFLICT` with the standard error envelope. |

Agents therefore cannot create properties (D-05), but may publish, unpublish, republish, and record the matching `SOLD`/`RENTED` outcome for properties currently assigned to them. Only ADMIN may reopen `SOLD`/`RENTED`, reassign, or archive. Buyers have no property-management permission.

**Publication prerequisites.** Every transition into `PUBLISHED` requires: non-blank title (≤200) and description (≤10,000); valid category/subtype pair; `SALE` or `RENT`; positive price with active ISO 4217 `currencyCode`; required `city`, `state`, `country`; optional but both-or-neither paired latitude/longitude within DB ranges and application precision rules; exactly one category-specific detail row matching the category; a current assignment to an ACTIVE `AGENT`; and at least one image with exactly one primary image. A well-formed request that fails these prerequisites returns `422 UNPROCESSABLE_ENTITY`; image-related failure remains a Stage 4.5 dependency and must not be relaxed in Stage 4.2.

**Enforcement and audit.** One transactional service method applies this matrix after `ResourceAuthorizationService` checks; controllers do not decide transitions. The method records property ID, actor, from/to status, outcome, and result via `AuditEventService` without logging secrets or file bytes. An illegal transition or same-status request returns `409`; a wrong outcome for `listingType` returns `400 VALIDATION_ERROR`; an actor lacking permission returns `403`; a missing property returns `404`.

### 4.4 Timestamps and soft deletion

- `createdAt` / `updatedAt`: Hibernate-managed; never client-writable.
- `publishedAt`: set on **every** transition into `PUBLISHED`, including republish and admin reopening (latest publication time). No separate first-publication column is added; U-07 is resolved on that basis and `/properties/recent` uses this field.
- `archivedAt`: set once on archive; archival is terminal so it is never cleared. Same-status and rejected transitions leave all timestamps unchanged.
- **No physical delete** of properties, images, inquiries, or conversations. Verified FK behaviour (`PROPERTY_DOMAIN_ASSESSMENT.md` §3.3) makes physical property deletion impossible while history exists and would violate FR-PROP-005 / API §25.1.C.
- Historical assignment: `inquiries.assigned_agent_id` and `conversations.assigned_agent_id` are independent of `properties.primary_agent_id` (VERIFIED V9/V10). Reassignment must not rewrite them (API §25.1.F).

---

## Stage 5.1 visits and moderation

A buyer may request one active visit per published property with an active responsible agent. The 30-minute visit runs within 09:00–19:00 IST and starts from two hours to 30 days ahead. The server checks these bounds on submission, proposal, confirmation and acceptance. Instants are persisted in UTC and presented in IST. An agent can confirm or decline a pending request, propose a new time, cancel an outstanding visit, or complete a confirmed visit after its end. Buyers may accept the current proposal or cancel their own outstanding visits. Administrators may cancel and supervise. A proposal replaces the active reservation when rescheduling a confirmed visit. The previous confirmed time remains visible until the buyer accepts a replacement. Acceptance must identify the proposal displayed to the buyer.

Elapsed pending or proposed schedules are shown as elapsed. They cannot be confirmed or accepted, and a new valid submission cancels the old request and keeps it in history. Agents can offer a fresh schedule on the existing pending or proposed request. A synchronous lifecycle event cancels outstanding visits when a property is unpublished, archived or reassigned, or a participant becomes ineligible through the managed-account lifecycle. The original buyer and administrator retain history. Agent access requires the original assignment to still match the property. No new assignee inherits a buyer's private visit history.

Reports require a published property and an active buyer. The service limits buyers to one active report per property and five accepted submissions in a rolling 24 hours. A report may be marked under review or resolved directly. Terminal outcomes are independent for each report. Warnings and unpublication resolve the report and are deliberate administrator actions. Unpublication uses the existing UNAVAILABLE property transition. An administrator can resolve a report for an already unavailable property without repeating unpublication. An unpublication removes the listing from public agent pages and counts and closes outstanding visits. Reports and visits remain historical records.

## Stage 5.2 public discovery and engagement

Similar and personalized results use the [ranked related-property contract](API_SPECIFICATION.md#stage-52-ranked-related-properties). Comparison accepts three distinct currently published property IDs with the same listing purpose and residential or commercial category. Compatible subtypes can differ. The browser validates new selections against current details and checks them again on the comparison page. It retains entries across temporary request failures and removes definitively unavailable entries. Price per area uses positive, finite inputs, a recognized unit and a displayed currency.

Recently viewed history keeps at most 12 IDs and view timestamps, ordered newest first. A successful public detail view moves the property to the front and renews its 30-day retention period. Visitors can remove individual entries or clear the browser’s history. The comparison and recent stores use separate versioned browser keys and can operate in memory if storage is unavailable.
