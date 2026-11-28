# Stage 8 Decision Register — Dashboards, Notifications, and Account Management

**Branch:** `stage-8-dashboards-notifications`  
**Baseline:** `4eb22b50b06ac72df57f3da7a147e100aed4a7ee` (Stage 8.1 documentation commit)  
**Phase:** Stage 8.1 reconciliation completed; Stage 8.2 dashboard backend authorized  
**Implementation status:** Stage 8.2 dashboard backend is authorized by this register. Stage 8.3–8.6 remain gated as recorded below; implementation evidence is recorded separately in the Stage 8.1/8.2 completion report.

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
- F-5 dashboard work and F-8 notification work remain bounded by the Stage 6 and Stage 7 registers.
- V1–V19 are the accepted migration baseline. No V20 was added or authorized here.
- Stage 7 acceptance obligations remain open where they were not proven: visible-tab messages outside the actual viewport, chat-specific private-state cleanup after session expiry, and the combined original-agent reactivation matrix. The absence of `BroadcastChannel`/`storage` synchronization is an accepted Stage 7 limitation; each tab relies on server-authoritative REST state and socket revocation.

## 3. Owner authorization map and decision ledger

| ID | Proposal / owner direction | Disposition | Rationale and implementation boundary |
|---|---|---|---|
| S8-D01 | Dedicated role-specific dashboard aggregation APIs: `GET /api/v1/dashboard/buyer`, `GET /api/v1/dashboard/agent`, `GET /api/v1/dashboard/admin`. | `APPROVED FOR STAGE 8.2` | Owner authorized dedicated role-specific dashboard APIs. Metrics were finalized under delegated technical discretion in §4. |
| S8-D02 | Fixed, authorization-scoped dashboard response DTOs with count/summary blocks and bounded recent-item lists. No raw entities or unbounded collections; no private message bodies. | `APPROVED FOR STAGE 8.2` | Owner authorized fixed authorization-scoped response contracts. Final field shapes are recorded in §4. Admin responses contain no conversations, messages, message bodies, or transcripts. |
| S8-D03 | Build dashboard aggregation from existing read-only repositories/services; no dashboard table, materialized view, or V20 schema change. | `APPROVED FOR STAGE 8.2` | Owner authorized reuse of the existing architecture and prohibited unauthorized schema expansion. Aggregation must be query/projection based; V1–V19 remain unchanged. |
| S8-D04 | Enforce dashboard access with authenticated role checks plus service-layer ownership checks. Admin receives platform aggregates only. | `APPROVED FOR STAGE 8.2` | Owner authorized strict role and resource-level authorization and the administrator privacy boundary. Exact matchers and no-store protection are required by §4. |
| S8-D05 | Notification center REST contract: recipient-scoped list, unread count, mark-one-read, mark-all-read. | `APPROVED — GATED TO STAGE 8.3` | Owner authorized REST as the authoritative notification source and individual/mark-all read functionality. No notification REST controller is implemented in Stage 8.2. |
| S8-D06 | Reuse `/user/queue/notifications` with a production publisher routed through Stage 7 outbound authorization; no second transport. Administrators use REST polling and retain the existing WebSocket restriction. | `APPROVED — GATED TO STAGE 8.3` | Owner authorized secure WebSocket updates for eligible buyers/agents and REST polling for administrators. No notification publisher or WebSocket role change is implemented in Stage 8.2. |
| S8-D07 | Minimal realtime notification payloads; generic content only; no private message content or sensitive account data. | `APPROVED — GATED TO STAGE 8.3` | Owner authorized generic notification content and preservation of chat privacy. Dashboard recent activity reuses only generic stored notification metadata and never returns message bodies. |
| S8-D08 | Notification deduplication strategy; durable dedupe/V20 requires separate approval. | `PROPOSED — PENDING OWNER APPROVAL` | Owner required this decision to be identified for later approval. No dedupe table, key, or publisher is implemented in Stage 8.2. |
| S8-D09 | Notification retention/pruning policy; no physical deletion by default. | `PROPOSED — PENDING OWNER APPROVAL` | Owner required this decision to be identified for later approval. No pruning job or deletion workflow is implemented in Stage 8.2. |
| S8-D10 | Owner capability as an authorized permission within the existing `ADMIN` role, not a fourth role. | `APPROVED — GATED TO STAGE 8.4` | Owner explicitly authorized this model. Provisioning and recovery requirements are recorded in §5; the concrete permission identifier and grant mechanism remain owner decisions before Stage 8.4. |
| S8-D11 | Prefer deactivation/soft deletion over physical account deletion; preserve history; define reactivation and revocation. | `APPROVED — GATED TO STAGE 8.4` | Owner explicitly authorized deactivation preference. No account status mutation is implemented in Stage 8.2. |
| S8-D12 | Keep self-service `/users/me` unchanged; add privileged owner-scoped account management under an approved ADMIN permission. | `APPROVED — GATED TO STAGE 8.4` | Owner authorized owner-restricted creation and management of `AGENT` and `ADMIN` accounts, privilege-escalation protection, final-owner protection, and explicit auditing. No privileged account route is implemented in Stage 8.2. |
| S8-D13 | Session policy: buyer/agent idle `30m`, admin idle `15m`, absolute `12h`, max five concurrent HTTP sessions, proactive HTTP/WebSocket revocation, no separate session store. | `APPROVED — GATED TO STAGE 8.6` | Owner explicitly authorized these values and behaviors. Current WebSocket limits do not authorize changing admin socket eligibility in Stage 8.2. |
| S8-D14 | Capture `User.lastLoginAt` on successful login alongside the existing audit event. | `PROPOSED — PENDING OWNER APPROVAL` | Not included in the owner's explicit authorization list. Carried as a Stage 6 F-8 obligation; implementation gate is Stage 8.4 or Stage 8.6 after owner approval. |
| S8-D15 | Extend the existing vanilla HTML/CSS/JavaScript frontend; no framework or build system. | `APPROVED — GATED TO STAGE 8.5` | Owner explicitly authorized the existing HTML/CSS/Bootstrap/Vanilla JavaScript architecture. No frontend dashboard implementation is included in Stage 8.2. |

Approved count: 12. Pending count: 3 (`S8-D08`, `S8-D09`, `S8-D14`). No decision was self-approved.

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
| `conversations.unreadMessages` | Sum of visible messages from other participants after the buyer's read state; zero when no read state exists. |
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
| `conversations.unreadMessages` | Sum of visible messages from other participants after the agent's read state; zero when no read state exists. |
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

## 5. Owner permission provisioning and recovery requirements

These requirements are authorized architecture for Stage 8.4; they are not implemented in Stage 8.2.

- The owner capability is a permission attached to an authorized `ADMIN` account. No fourth role is added.
- The permission cannot be self-granted through public registration or ordinary profile update.
- Only an already-authorized owner may grant or revoke the capability. Every grant/revocation must audit actor, target, before/after state, and request correlation.
- Initial owner provisioning must be an explicit, owner-approved, authenticated, audited bootstrap procedure. The concrete mechanism remains a pending owner decision before Stage 8.4.
- Recovery requires owner-approved break-glass or multi-owner procedure. The final authorized owner cannot be removed, deactivated, or have the capability revoked while it is the last owner.
- Any owner capability change must revoke affected HTTP/WebSocket sessions and must not weaken Stage 7 revocation guarantees.

## 6. Decisions explicitly not made in this reconciliation

- Notification deduplication strategy and whether it requires durable storage or V20 (`S8-D08`).
- Notification retention/pruning schedule (`S8-D09`).
- Whether `lastLoginAt` capture is approved (`S8-D14`).
- Concrete owner permission identifier, grant store, bootstrap mechanism, and recovery procedure (§5).
- Stage 8.3 notification publisher/deep-link details beyond the approved generic-payload boundary.
- Stage 8.6 deployment-time session enforcement topology and P-12 production origins.

## 7. Acceptance obligations preserved from prior stages

- Stage 7 multi-tab behavior: no `BroadcastChannel` or `storage` synchronization is claimed; server-authoritative REST and logout/deactivation revocation remain the guarantees.
- Original-agent reactivation: historical assignment remains immutable and its reactivation matrix remains a Stage 8 acceptance obligation.
- Visible-tab messages outside the actual viewport must not advance unread state; Stage 7 only proved hidden-tab and visible-return behavior.
- Chat-specific private-state cleanup after session expiry remains open; generic 401 and logout/deactivation cleanup do not close it.
- P-12 exact production hostnames, cookie topology, and WSS origins remain Stage 9 prerequisites.

## 8. Approval ledger

| ID | Owner decision | Implementation authorization |
|---|---|---|
| S8-D01 | Approved | Stage 8.2 authorized |
| S8-D02 | Approved | Stage 8.2 authorized |
| S8-D03 | Approved | Stage 8.2 authorized |
| S8-D04 | Approved | Stage 8.2 authorized |
| S8-D05 | Approved | Stage 8.3 only |
| S8-D06 | Approved | Stage 8.3 only |
| S8-D07 | Approved | Stage 8.3 only |
| S8-D08 | Pending | Not authorized |
| S8-D09 | Pending | Not authorized |
| S8-D10 | Approved | Stage 8.4 only |
| S8-D11 | Approved | Stage 8.4 only |
| S8-D12 | Approved | Stage 8.4 only |
| S8-D13 | Approved | Stage 8.6 only |
| S8-D14 | Pending | Not authorized |
| S8-D15 | Approved | Stage 8.5 only |

## 9. Entry gates for later sub-stages

- Stage 8.3 requires owner decisions on `S8-D08` and `S8-D09` before dedupe, retention, general notification REST APIs, or publishers are implemented.
- Stage 8.4 requires owner approval of §5 provisioning and recovery details before privileged account-management routes are implemented.
- Stage 8.5 requires no new dashboard metrics beyond §4; presentation must render only returned fields.
- Stage 8.6 requires deployment/session topology decisions; P-12 remains Stage 9.
- Every later sub-stage must preserve Stage 6, Stage 7, and Stage 8.2 acceptance evidence unless an explicitly approved change invalidates a specific claim.
