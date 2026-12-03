# Stage 8 Decision Register — Dashboards, Notifications, and Account Management

**Branch:** `stage-8-dashboards-notifications`  
**Baseline:** `4eb22b50b06ac72df57f3da7a147e100aed4a7ee` (Stage 8.1 documentation commit)  
**Phase:** Stage 8.1 reconciliation completed; Stage 8.2 and 8.3 implemented; Stage 8.4 architecture approved
**Implementation status:** Stages 8.1–8.6 are verified for their approved scopes. Stage 8.7 reverified the integrated implementation and recommends Stage 8 for formal closure. Genuine browser-managed BFCache restoration was unavailable under the Chromium test topology and is carried to Stage 9.

## 1. Purpose and authority

This register records the owner-authorized Stage 8 architecture and the non-material technical decisions made under delegated discretion during Stage 8.1–8.2 reconciliation. It does **not** approve every proposal. Items not covered by the owner's explicit authorization remain `PROPOSED — PENDING OWNER APPROVAL`.

The owner authorized the directions recorded in this register. Directions that belong to later sub-stages are marked `APPROVED — GATED TO STAGE 8.x`; the gate is part of the decision and must not be treated as authorization to implement the gated functionality early.

## 2. Governing constraints carried forward

Stage 8 work must preserve the accepted Stage 6 and Stage 7 contracts:

- Deny-by-default route authorization and role-scoped access.
- Server-side opaque session cookies with session-bound CSRF; no JWT, no Redis, no new authentication architecture.
- No administrative access to private chat transcripts, message content, or participant-specific private chat information.
- Historical property-agent assignment remains immutable; historical inquiry and conversation assignment is preserved.
- Inactive original agents cannot send messages; access returns on reactivation subject to session and socket revocation.
- Single-instance backend deployment only for Stage 8. Multi-instance support and F-6 remain Stage 9 work. P-12 production origin/cookie/WSS topology remains an unresolved Stage 9 deployment prerequisite.
- Stage 7 WebSocket, outbound authorization, revalidation, and revocation guarantees must not be weakened.
- Buyer/agent idle `30m`; administrator idle `15m`; absolute session timeout `12h`; maximum five concurrent HTTP sessions per account; proactive HTTP and WebSocket revocation.
- F-5 covers the 12-hour absolute timeout, role-specific idle timeout and concurrent session cap. Stage 8.6 verified these policies under S8-D13. F-8 covers rate limiting, audit timestamps and proactive revocation. Stage 8.6 reverified the applicable Stage 6, 7 and 8.4 obligations and added session-cap eviction auditing and expiry evidence.
- V1–V19 are the immutable Stage 8.3 migration baseline. V20 is authorized for the two tables in S8-D16.
- Stage 7 acceptance obligations remain open where they were not proven: visible-tab messages outside the actual viewport, chat-specific private-state cleanup after session expiry, and the combined original-agent reactivation matrix. The absence of `BroadcastChannel`/`storage` synchronization is an accepted Stage 7 limitation; each tab relies on server-authoritative REST state and socket revocation.

## 3. Owner authorization map and decision ledger

| ID | Proposal / owner direction | Disposition | Rationale and implementation boundary |
|---|---|---|---|
| S8-D01 | Dedicated role-specific dashboard aggregation APIs: `GET /api/v1/dashboard/buyer`, `GET /api/v1/dashboard/agent`, `GET /api/v1/dashboard/admin`. | `APPROVED FOR STAGE 8.2` | Owner authorized dedicated role-specific dashboard APIs. Metrics were finalized under delegated technical discretion in §4. |
| S8-D02 | Fixed, authorization-scoped dashboard response DTOs with count/summary blocks and bounded recent-item lists. No raw entities or unbounded collections; no private message bodies. | `APPROVED FOR STAGE 8.2` | Owner authorized fixed authorization-scoped response contracts. Final field shapes are recorded in §4. Admin responses contain no conversations, messages, message bodies, or transcripts. |
| S8-D03 | Build dashboard aggregation from existing read-only repositories/services; no dashboard table, materialized view, or V20 schema change. | `APPROVED FOR STAGE 8.2` | Owner authorized reuse of the existing architecture and prohibited unauthorized schema expansion. Aggregation must be query/projection based; V1–V19 remain unchanged. |
| S8-D04 | Enforce dashboard access with authenticated role checks plus service-layer ownership checks. Admin receives platform aggregates only. | `APPROVED FOR STAGE 8.2` | Owner authorized strict role and resource-level authorization and the administrator privacy boundary. Exact matchers and no-store protection are required by §4. |
| S8-D05 | Notification center REST contract: recipient-scoped list, unread count, mark-one-read, mark-all-read. | `APPROVED — IMPLEMENTED IN STAGE 8.3` | REST is the authoritative notification source. Individual and bulk reads preserve the first-read timestamp. |
| S8-D06 | Reuse `/user/queue/notifications` with a publisher routed through Stage 7 outbound authorization. Administrators use REST polling and retain the existing WebSocket restriction. | `APPROVED — IMPLEMENTED IN STAGE 8.3` | Buyer and agent events use the existing transport. Stage 8.7 requires persisted recipient validation for individual notification hints. |
| S8-D07 | Minimal real-time notification payloads containing generic content. | `APPROVED — IMPLEMENTED IN STAGE 8.3` | Dashboard recent activity uses generic stored notification metadata. The final transport checks the approved fields and scalar values. |
| S8-D08 | Notification deduplication strategy; durable dedupe/V20 requires separate approval. | `PROPOSED — PENDING OWNER APPROVAL` | Owner required this decision to be identified for later approval. No dedupe table, key, or publisher is implemented in Stage 8.2. |
| S8-D09 | Notification retention/pruning policy; no physical deletion by default. | `PROPOSED — PENDING OWNER APPROVAL` | Owner required this decision to be identified for later approval. No pruning job or deletion workflow is implemented in Stage 8.2. |
| S8-D10 | Owner capability as an authorized permission within the existing `ADMIN` role, not a fourth role. | `APPROVED — STAGE 8.4` | Owner approved the concrete mechanism in S8-D16. The capability is a database-backed `PLATFORM_OWNER` permission, never a fourth role or a session-trusted authority. |
| S8-D11 | Prefer deactivation/soft deletion over physical account deletion; preserve history; define reactivation and revocation. | `APPROVED — STAGE 8.4` | Owner authorized deactivation and reactivation. No physical deletion or destructive cascade is introduced. Sessions are revoked on lifecycle changes and are never restored by reactivation. |
| S8-D12 | Keep self-service `/users/me` unchanged; add privileged owner-scoped account management under an approved ADMIN permission. | `APPROVED — STAGE 8.4` | Owner authorized owner-restricted creation and management of `AGENT` and `ADMIN` accounts, privilege-escalation protection, final-owner protection, and explicit auditing. Buyer account management remains excluded. |
| S8-D13 | Session policy: buyer/agent idle `30m`, admin and owner idle `15m`, absolute `12h`, max five concurrent authenticated HTTP sessions, proactive HTTP/WebSocket revocation and Spring Session JDBC. | `APPROVED — VERIFIED IN STAGE 8.6` | The owner authorized the policy. Security Architecture §8.5 specifies oldest-session eviction at the cap. The Stage 8.6 contract records the single-instance enforcement and activity semantics. |
| S8-D14 | Capture `User.lastLoginAt` on successful login alongside the existing audit event. | `APPROVED — STAGE 8.4` | Owner approved this decision in the Stage 8.4 authorization. The value is written only after successful credential verification and ACTIVE-status validation, using a server timestamp. Failed logins never update it. |
| S8-D15 | Extend the existing vanilla HTML/CSS/JavaScript frontend. | `APPROVED — IMPLEMENTED IN STAGE 8.5` | Owner explicitly authorized the existing HTML/CSS/Bootstrap/Vanilla JavaScript architecture. Stage 8.6 extended protected page lifecycle behavior within that architecture. |
| S8-D16 | Owner permission identifier, persistence, grant/revoke store, and V20 scope. | `APPROVED — STAGE 8.4` | Owner approved `PLATFORM_OWNER`, the additive `owner_authorizations` table, revalidation from database state on every privileged operation, and owner-only grant/revoke. V20 is authorized only for `owner_authorizations` and `account_action_tokens`. |
| S8-D17 | Initial owner bootstrap and break-glass recovery mechanism. | `APPROVED — STAGE 8.4` | Owner approved a one-shot Spring Boot operator command, never an HTTP endpoint. Bootstrap refuses when any owner grant exists; recovery refuses when an active owner exists and may only grant an existing `ACTIVE ADMIN`. Both are explicit, audited, and run with the web server disabled. |
| S8-D18 | Credential initialization and one-time activation delivery. | `APPROVED — STAGE 8.4` | Owner approved hashed, single-use `ACCOUNT_ACTIVATION` tokens with a 72-hour expiry. New AGENT/ADMIN accounts are `INACTIVE` and set their own password. Because no email provider is configured, the raw token is returned once in the owner-only creation response with `no-store`, never logged or persisted, and is delivered out of band by the owner. The API/security documents record this as the current fallback. |
| S8-D19 | Privileged account lifecycle matrices, field allowlists, and recent-auth safeguard. | `APPROVED — STAGE 8.4` | Owner approved the status and role matrices in §6.1, immutable email, owner/role/status separation from profile updates, and current-password confirmation on every owner mutation. |

Approved count: 17. Pending count: 2 (`S8-D08`, `S8-D09`). No decision was self-approved; The owner explicitly confirmed S8-D14 and S8-D16 through S8-D19 in the 2 December 2026 continuation.

## 4. Final dashboard contract and delegated technical decisions

These details are non-material implementation choices made under delegated discretion. They finalize the previously provisional API §14 metrics and D-06 rendering note without changing unrelated draft document statuses.

### 4.1 Common contract

- All paths are prefixed `/api/v1`; responses use `ApiResponse.success(data)` and `Cache-Control: no-store`.
- Counters are all-time current-state counts. Only recent-activity lists use a time window.
- Recent activity window: trailing 90 days from server time, maximum 10 items, ordered by `occurredAt` descending and `eventId` descending. Older or excess items are omitted, not filled with synthetic records.
- Status breakdown maps always contain every recognized status with zero defaults:
  - Inquiry: `NEW`, `IN_PROGRESS`, `RESOLVED`, `CLOSED`.
  - Property: `DRAFT`, `PUBLISHED`, `UNAVAILABLE`, `SOLD`, `RENTED`, `ARCHIVED`.
  - Account status: `ACTIVE`, `INACTIVE`, `SUSPENDED`.
- Active inquiry count means status in `NEW` or `IN_PROGRESS`.
- Authenticated identity is always resolved from the server-side session principal through `AccountAuthorizationService`; no request parameter or header can select a user.
- All dashboard GET requests consume the existing `authenticated-api` rate-limit bucket. No new bucket is invented.
- Queries use repository count/projection methods and bounded result lists; no dashboard entities, dashboard tables, materialized views, unbounded collections, or N+1 entity loading are introduced.

### 4.2 Buyer dashboard (`GET /api/v1/dashboard/buyer`)

| Field | Definition |
|---|---|
| `savedProperties.total` | Number of favorites owned by the buyer. |
| `savedProperties.published` | Subset of saved properties whose current status is `PUBLISHED`. |
| `inquiries.total` | All inquiries submitted by the buyer. |
| `inquiries.active` | Buyer inquiries in `NEW` or `IN_PROGRESS`. |
| `inquiries.byStatus` | Buyer inquiry counts by the four supported statuses. |
| `conversations.total` | Buyer conversations from immutable buyer assignment. |
| `conversations.unreadMessages` | Visible incoming messages after the buyer's read position. An initialized state with no read position counts all visible incoming messages. A missing state row contributes zero. |
| `recentActivity` | Latest 10 generic notification rows for the buyer within 90 days: `id`, `type`, `title`, `resourceType`, `resourceId`, `occurredAt`, `isRead`. No message body or transcript. |

### 4.3 Agent dashboard (`GET /api/v1/dashboard/agent`)

| Field | Definition |
|---|---|
| `assignedProperties.total` | Properties whose current primary agent is the authenticated agent. |
| `assignedProperties.published` | Current-assigned properties in `PUBLISHED`. |
| `assignedProperties.byStatus` | Current-assigned property counts by all six supported statuses. |
| `inquiries.total` | Inquiries whose immutable `assignedAgent` is the authenticated agent. |
| `inquiries.active` | Historically assigned inquiries in `NEW` or `IN_PROGRESS`. |
| `inquiries.byStatus` | Historically assigned inquiry counts by all four supported statuses. |
| `conversations.total` | Conversations whose immutable `assignedAgent` is the authenticated agent. |
| `conversations.unreadMessages` | Visible incoming messages after the agent's read position. An initialized state with no read position counts all visible incoming messages. A missing state row contributes zero. |
| `recentActivity` | Latest 10 generic notification rows for the agent within 90 days with the same fields as the buyer view. |

### 4.4 Administrator dashboard (`GET /api/v1/dashboard/admin`)

| Field | Definition |
|---|---|
| `accounts.total` | All registered accounts. |
| `accounts.byRole` | Counts keyed `BUYER`, `AGENT`, `ADMIN`; zero defaults included. |
| `accounts.byStatus` | Counts keyed `ACTIVE`, `INACTIVE`, `SUSPENDED`; zero defaults included. |
| `accounts.byRoleAndStatus` | Nested role-to-status counts; zero defaults included. |
| `properties.total` | All properties. |
| `properties.byStatus` | Property counts by all six supported statuses. |
| `inquiries.total` | All inquiries. |
| `inquiries.byStatus` | Inquiry counts by all four supported statuses. |
| `recentActivity` | Latest 10 audit rows within 90 days, limited to whitelisted property and inquiry actions (`PROPERTY_*`, `INQUIRY_STATUS_CHANGED`). Fields: `id`, `action`, `entityType`, `entityId`, `occurredAt`. No actor name/email, JSON payload, message body, conversation identifier, or security audit event is returned. |

D-32 is resolved in favor of `GET /dashboard/admin`; `/admin/overview` is not implemented or duplicated in Stage 8.2.

### 4.5 Authorization implementation

- `SecurityConfig` must declare exact GET matchers for the three dashboard routes before broader authenticated/admin/agent prefixes. Unlisted dashboard paths remain denied by `anyRequest().denyAll()`.
- The service layer must re-resolve the account from trusted database state, require `ACTIVE`, then require the exact platform role.
- Buyer and agent services must use principal-scoped queries only. Administrator queries must be platform aggregates only.

## 5. Stage 8.3 final notification contract and delegated technical decisions

These details finalize `S8-D05`–`S8-D07` under delegated technical discretion. They do not approve `S8-D08`, `S8-D09`, `S8-D14`, or any later-stage item.

### 5.1 Owner-authorized boundary

- REST is the authoritative notification source for every active authenticated role. There are exactly four routes: `GET /api/v1/notifications`, `GET /api/v1/notifications/unread-count`, `PATCH /api/v1/notifications/{notificationId}/read`, and `PATCH /api/v1/notifications/read-all`.
- `/user/queue/notifications` is the only notification destination. Eligible BUYER and AGENT sessions receive secure real-time events through the existing Stage 7 transport; ADMIN remains REST-only and gains no private-chat access.
- Only the already-implemented transactional `NEW_MESSAGE` notification is activated for real-time delivery. `NEW_INQUIRY`, `INQUIRY_STATUS_CHANGED`, `PROPERTY_ASSIGNED`, `PROPERTY_STATUS_CHANGED`, and `SYSTEM_NOTIFICATION` are potential categories only: no new trigger is implemented without exact approved rules, recipients, deduplication, and privacy boundaries.
- Notification read state and conversation read state remain independent.

### 5.2 Delegated technical contract

| Item | Final decision and rationale |
|---|---|
| Pagination | Zero-based `page`, default `0`; `size` default `20`, maximum `50`; fixed sort `createdAt DESC, id DESC`. This matches existing bounded-list conventions and gives deterministic ties without a new cursor format. |
| Filtering | Optional boolean `isRead`; absent means all states. It is the minimum approved read/unread filter and cannot select another recipient. |
| Response shape | `success`, `data`, and `meta` are siblings for the collection; count, mark-one, and mark-all use fixed DTOs inside the standard success envelope. No raw entity is exposed. |
| Read-state updates | Atomic conditional `UPDATE` with `coalesce(read_at, now)`. Repeated requests preserve the first timestamp and cannot overwrite a concurrent winner. Bulk read applies to unread rows visible when the statement begins; later commits remain unread and are recovered through REST. |
| Logical identity | The notification `id` is the REST/event identity. For `NEW_MESSAGE`, the existing V19 `(conversation_id, sender_id, idempotency_key)` message uniqueness makes an exact retry create neither a second message nor a second notification. No new durable dedupe key is claimed. |
| Event payloads | `NOTIFICATION_CREATED`, `NOTIFICATION_READ`, and `NOTIFICATIONS_READ_ALL` carry only the fields documented in API §13.5. The generic body is deliberately excluded from realtime events; REST remains authoritative. |
| Publication timing | A publisher registers an after-commit callback when a transaction is active and otherwise publishes immediately. Failures are logged by exception class only and never affect the committed mutation. Exactly-once network delivery is not claimed. |
| Multi-connection behavior | `convertAndSendToUser` routes to every authorized session of the trusted recipient. Read events are recovery hints; each connection can refetch REST state. |
| Rate limiting | All four routes reuse the existing `authenticated-api` bucket. No notification-specific bucket is invented without approval. |
| Resource references | `resourceType`/`resourceId` are informational; normal resource authorization still applies and is unchanged. |

### 5.3 Explicit later-stage gates

- `S8-D08` remains `PROPOSED — PENDING OWNER APPROVAL`. No dedupe table, unique key, V20 migration, or in-memory-only business deduplication claim is introduced. Existing transactional `NEW_MESSAGE` behavior is relied upon for exact message retries only.
- `S8-D09` remains `PROPOSED — PENDING OWNER APPROVAL`. No deletion, pruning job, or retention cutoff is implemented; all historical notifications are preserved.
- Stage 8.4 backend, Stage 8.5 frontend and Stage 8.6 session verification are recorded separately.

## 6. Owner permission provisioning and recovery requirements

On 2 December 2026, the repository owner explicitly approved S8-D14 and S8-D16 through S8-D19 in the Stage 8.4 continuation, subject to the concurrency, token recovery, session revocation and documentation safeguards recorded below. This approval authorizes implementation and verification.

- The owner capability is a permission attached to an authorized `ADMIN` account. No fourth role is added.
- The permission cannot be self-granted through public registration or ordinary profile update.
- Only an already-authorized owner may grant or revoke the capability. Every grant/revocation must audit actor, target, before/after state, and request correlation.
- Initial owner provisioning must be an explicit, owner-approved, authenticated, audited bootstrap procedure. The approved operator mechanism is recorded below.
- Bootstrap, pending-owner token reissuance and break-glass recovery use the approved operator command below. The final authorized owner cannot be removed, deactivated, or have the capability revoked while it is the last owner.
- Any owner capability change must revoke affected HTTP/WebSocket sessions and must not weaken Stage 7 revocation guarantees.

### 6.1 Stage 8.4 approved implementation contract

| Item | Final decision |
|---|---|
| Permission identifier | `PLATFORM_OWNER`, evaluated only after resolving an `ACTIVE` account with exact role `ADMIN`. It is not a Spring role authority and is never read from the session or client. |
| Persistence | Additive V20 tables: `owner_authorizations` (one row per owner grant) and `account_action_tokens` (SHA-256 hashes only). V1–V19 remain immutable. |
| Grant/revoke | Owner-only `PATCH /api/v1/admin/users/{userId}/owner`. Self-grant and self-revoke are rejected. The last active owner cannot be revoked, deactivated, suspended, or assigned a non-`ADMIN` role. Grant target must be an `ACTIVE ADMIN`. |
| Bootstrap | A one-shot `owner-operator bootstrap` command requires interactive operator confirmation and forces the web application type to `none`. It creates one `INACTIVE ADMIN`, one `PLATFORM_OWNER` grant, and one `ACCOUNT_ACTIVATION` token. It refuses if any owner grant exists. The activation token appears once on the trusted interactive console. Run without console recording or redirection. |
| Recovery | The same operator runner, in recovery mode. It refuses if any active owner exists and may only grant `PLATFORM_OWNER` to an existing `ACTIVE ADMIN`. It does not create accounts, reset passwords, or create an authentication bypass. |
| Activation | `POST /api/v1/auth/reset-password` accepts only `ACCOUNT_ACTIVATION` tokens in Stage 8.4. Token is 256-bit, URL-safe, 72-hour expiry, single use; only its SHA-256 hash is stored. The new password passes the existing policy and is hashed by the existing encoder. The POST uses exact Origin/Referer and session-bound CSRF obtained from `GET /api/v1/auth/csrf`. It does not authenticate the account. |
| Activation delivery | Returned once in the owner-only creation response with `Cache-Control: no-store`; never returned by list/detail, never logged, never stored raw. The owner delivers it out of band. An owner may explicitly reissue a pending account token through `POST /api/v1/admin/users/{userId}/activation` with current-password confirmation. A non-web `owner-operator reissue` command recovers a still-pending initial owner when there is no usable owner. Reissuance revokes all outstanding credentials for that account in the issuing transaction. Email-provider integration is deferred. |
| Account APIs | `GET/POST /api/v1/admin/users`, `GET/PATCH /api/v1/admin/users/{userId}`, `PATCH .../status`, `PATCH .../role`, `PATCH .../owner`. Exact matchers are `ADMIN`-gated; every service method revalidates `PLATFORM_OWNER` and `ACTIVE` from the database. |
| Field allowlist | Create: `role` (`AGENT` or `ADMIN`), names, email, optional phone; AGENT also requires agency name and accepts bio. Profile update: first name, last name, phone only. Email is immutable. Role, status, owner capability, password, timestamps, and audit fields are not mass-assignable. |
| Status matrix | `ACTIVE -> INACTIVE`, `ACTIVE -> SUSPENDED`, `INACTIVE -> ACTIVE`, `SUSPENDED -> ACTIVE`. Credential initialization is required before ordinary activation. No `INACTIVE <-> SUSPENDED`, no same-state transition, no self-status change, no last-active-owner or last-active-ADMIN deactivation/suspension. |
| Role matrix | `AGENT -> ADMIN` only when the target has no current property assignments, no open (`NEW`/`IN_PROGRESS`) assigned inquiries, and no conversations whose private history would become unreachable to an `ADMIN`. `ADMIN -> AGENT` only for a non-owner and never for the last active `ADMIN`; create an agent profile if absent. No `BUYER` transition and no owner role change while the capability is held. |
| Recent auth | Every owner mutation requires the actor’s current password; the existing encoder verifies it. The existing `admin_mutation` rate limit also applies. Passwords are never logged or audited. |
| Revocation | Lifecycle mutations delete persisted HTTP sessions and advance a session lifecycle revision in the same transaction. HTTP and protected WebSocket boundaries reject sessions with an earlier revision. The servlet process requests socket closure after commit. Recovery executed in a separate process relies on persisted revocation and live authoritative revalidation. |
| Audit | Success is recorded in the caller’s transaction; rejected security-sensitive attempts use the independent audit sink. Payloads contain actor/target/action/time/before-after and safe reason codes only — never passwords, hashes, tokens, session IDs, or private content. |
| Historical eligibility | Existing published listings keep their status and agent assignment. New inquiries and new conversations require the current agent to be active. Existing conversations retain their original agent. The buyer keeps authorized history access while messaging is disabled during agent ineligibility. A reactivated original agent uses a fresh session to regain authorized access. |
| Buyer boundary | Buyer accounts are excluded from list/detail/mutation. Public registration remains `BUYER`-only. |
| Frontend | No Stage 8.5 UI is added. |

## 7. Decisions explicitly not made in this reconciliation

- Notification deduplication strategy and whether it requires durable storage beyond V20 (`S8-D08`).
- Notification retention/pruning schedule (`S8-D09`).
- Additional notification triggers and their exact recipients/privacy boundaries.
- P-12 production origins and the remaining multi-instance F-7 topology.
- Any email provider, sender domain, or password-reset token flow beyond the Stage 8.4 activation fallback.

## 8. Acceptance obligations preserved from prior stages

- Stage 7 multi-tab behavior: no `BroadcastChannel` or `storage` synchronization is claimed; server-authoritative REST and logout/deactivation revocation remain the guarantees.
- Original-agent reactivation: historical assignment remains immutable and its reactivation matrix remains a Stage 8 acceptance obligation.
- Stage 8.5 verified that a visible document does not advance chat read state when an incoming message is outside the viewport. Scrolling the message into view advances the read position.
- Stage 8.6 reverified Chromium chat cleanup after JDBC expiry and verified logical idle and absolute cutoffs, owner/account revocation, concurrent cap eviction and delayed-response cleanup on protected pages.
- P-12 exact production hostnames, cookie topology, and WSS origins remain Stage 9 prerequisites.

## 9. Approval ledger

| ID | Owner decision | Implementation authorization |
|---|---|---|
| S8-D01 | Approved | Stage 8.2 authorized |
| S8-D02 | Approved | Stage 8.2 authorized |
| S8-D03 | Approved | Stage 8.2 authorized |
| S8-D04 | Approved | Stage 8.2 authorized |
| S8-D05 | Approved | Stage 8.3 REST only |
| S8-D06 | Approved | Stage 8.3 secure publisher only |
| S8-D07 | Approved | Stage 8.3 generic payloads only |
| S8-D08 | Pending | Not authorized; no dedupe migration/key |
| S8-D09 | Pending | Not authorized; no pruning/deletion |
| S8-D10 | Approved | Stage 8.4 backend verified |
| S8-D11 | Approved | Stage 8.4 backend verified |
| S8-D12 | Approved | Stage 8.4 backend verified |
| S8-D13 | Approved | Stage 8.6 implementation verified |
| S8-D14 | Approved | Stage 8.4 backend verified |
| S8-D15 | Approved | Stage 8.5 frontend verified |
| S8-D16 | Approved | V20 and owner grant/revoke authorized |
| S8-D17 | Approved | Operator bootstrap/recovery authorized |
| S8-D18 | Approved | Activation token and one-time owner delivery authorized |
| S8-D19 | Approved | Lifecycle matrices and password confirmation authorized |

## 10. Entry gates for later sub-stages

- Stage 8.3 REST, publisher, and generic payloads are authorized by `S8-D05`–`S8-D07`; `S8-D08` and `S8-D09` gate only durable dedupe and retention/pruning respectively.
- Stage 8.4 is authorized by `S8-D10`–`S8-D12`, `S8-D14`, and `S8-D16`–`S8-D19`. Its V20 scope is closed to the two approved tables.
- Stage 8.5 requires no new dashboard metrics beyond §4; presentation must render only returned fields.
- Stage 8.6 uses the approved single-instance topology. F-6, remaining multi-instance F-7 and P-12 remain Stage 9 obligations.
- Every later sub-stage must preserve Stage 6, Stage 7, and Stage 8.2 acceptance evidence unless an explicitly approved change invalidates a specific claim.

## 11. Stage 8.5 frontend integration

The [Stage 8.5 frontend contract](STAGE_8_5_FRONTEND_CONTRACT.md) maps the accepted dashboards, notifications, account-management, activation and profile routes to their interfaces. Owner navigation relies on successful authorization by the existing bounded account-directory endpoint. Stage 8.5 uses the existing session and origin controls and adds no API or migration.

## 12. Stage 8 verification handoff

The [Stage 9 handoff](STAGE_9_HANDOFF.md) records production prerequisites and follow-up verification. S8-D08 and S8-D09 remain pending owner decisions. The approved session contract continues to treat STOMP traffic as passive.

Stage 8.7 passed the exact-source regression with 687 backend tests against PostgreSQL and 76 frontend tests. Live acceptance covered authenticated HTTP and WebSocket enforcement, Chromium session cleanup and packaged owner recovery. Merge, remote synchronization and production readiness are separate from this verification.
