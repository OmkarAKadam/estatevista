# Stage 8 Decision Register — Dashboards, Notifications, and Account Management

**Branch:** `stage-8-dashboards-notifications`  
**Baseline:** `a8ab0af29713447210740878d082bb785e5de371` (`main` synchronized with `origin/main`)  
**Phase:** Stage 8.1 — architecture assessment and proposal preparation  
**Implementation status:** Stage 8.2 is not started.

## 1. Purpose

This register records the Stage 8 architectural decisions proposed by the Stage 8.1 assessment. It is a proposal register only. No decision below is approved, and no entry in this register authorizes implementation, schema changes, dependency changes, deployment, or progression to Stage 8.2.

Every new architectural decision in this register has the status `PROPOSED — PENDING OWNER APPROVAL`.

## 2. governing constraints carried forward

Stage 8 proposals must preserve the accepted Stage 6 and Stage 7 contracts:

- Deny-by-default route authorization and role-scoped access.
- No administrative access to private chat transcripts.
- Historical property-agent assignment remains immutable.
- Inactive original agents cannot send messages; access returns on reactivation subject to session and socket revocation.
- Single-instance deployment only for Stage 8; multi-instance support and F-6 remain Stage 9 work.
- Stage 7 WebSocket, outbound authorization, revalidation, and revocation guarantees must not be weakened.
- Approved session design: SD-04 idle timeout `30m`, absolute timeout `12h`, multiple sessions with optional cap `5`; SD-49 shorter admin idle timeout `15m`.
- F-5 dashboard work and F-8 notification work remain bounded by the Stage 6 and Stage 7 registers.
- V1–V19 are the accepted migration baseline at Stage 8.1. Any future migration requires explicit owner approval and is not part of Stage 8.1.

## 3. Decision proposals

| ID | Proposal | Rationale / boundary | Status |
|---|---|---|---|
| S8-D01 | Introduce dedicated role-specific dashboard aggregation APIs matching the documented contract: `GET /api/v1/dashboard/buyer`, `GET /api/v1/dashboard/agent`, and `GET /api/v1/dashboard/admin`. | `docs/API_SPECIFICATION.md` §14 documents these routes and states that responses should contain aggregated information, but leaves exact metrics for Stage 8. A server-side aggregate avoids multiple client calls, keeps authorization centralized, and is consistent with the existing deny-by-default API design. Exact metric names and windows require owner approval before implementation. | `PROPOSED — PENDING OWNER APPROVAL` |
| S8-D02 | Return fixed, role-scoped dashboard response DTOs with count/summary blocks and bounded recent-item lists. Do not expose raw entities or unbounded collections. | Protects privacy, makes the contract testable, and prevents accidental leakage of private chat content. Metric definitions must be finalized before Stage 8.2 and must not include private message bodies. | `PROPOSED — PENDING OWNER APPROVAL` |
| S8-D03 | Build dashboard aggregation from existing read-only repositories and services where possible; do not add a new dashboard table, materialized view, or V20 schema change in Stage 8.1. | Existing `FavoriteRepository`, `InquiryRepository`, `ConversationRepository`, `MessageRepository`, and property repositories already provide useful primitives. New persisted dashboard state is unnecessary unless an approved owner decision proves otherwise. | `PROPOSED — PENDING OWNER APPROVAL` |
| S8-D04 | Enforce dashboard access with authenticated role checks in `SecurityConfig` plus service-layer ownership checks. Admin dashboards may expose platform-level aggregate counts but must not expose private conversation messages or transcripts. | Preserves Stage 7 privacy guarantees and the accepted prohibition on admin private chat transcript access. All routes remain deny-by-default unless explicitly allowlisted. | `PROPOSED — PENDING OWNER APPROVAL` |
| S8-D05 | Add a notification center REST contract: paginated/cursor-based list, unread count, mark-one-read, and mark-all-read, scoped to the authenticated recipient. | `NotificationRepository` is currently a bare `JpaRepository`; `V14` already provides `idx_notifications_recipient_read_created (recipient_id, is_read, created_at)`, so read/list queries can use the existing index. Bounded pagination is required to prevent unbounded reads. | `PROPOSED — PENDING OWNER APPROVAL` |
| S8-D06 | Reuse the existing `/user/queue/notifications` destination allowlist and add a production publisher routed through the Stage 7 outbound authorization service. Do not create a second notification transport. | The destination is already allowed in STOMP/security/outbound code, but no production publisher exists. Reuse avoids weakening Stage 7 transport security and keeps per-destination authorization authoritative. Single-instance deployment remains required. | `PROPOSED — PENDING OWNER APPROVAL` |
| S8-D07 | Keep realtime notification payloads minimal: notification ID, type, resource type/ID, created timestamp, and a deep-link hint. Do not include private message content or sensitive account data. | The existing `NEW_MESSAGE` notification uses a generic body (`You have a new conversation message.`) and intentionally omits message content. Realtime payloads should remain safe to dispatch to an authorized session and should require a server-side authorization check before revealing the resource. | `PROPOSED — PENDING OWNER APPROVAL` |
| S8-D08 | Define a deduplication strategy before notification implementation. Prefer event-level idempotency using existing correlation data; any durable dedupe table or V20 migration requires a separate owner approval. | Stage 7 established idempotency patterns for chat (`V19`), but notifications have no dedupe key. The owner must choose whether application-level idempotency is sufficient or whether durable dedupe storage is required. | `PROPOSED — PENDING OWNER APPROVAL` |
| S8-D09 | Define a retention policy that preserves audit and account history. Do not physically delete notifications as the default lifecycle action; any automatic pruning policy requires explicit owner approval. | The `notifications` table uses `recipient_id ON DELETE CASCADE` but has no retention policy. Physical deletion would destroy evidence used by dashboards and account history. This proposal does not authorize a migration or scheduled job. | `PROPOSED — PENDING OWNER APPROVAL` |
| S8-D10 | Model the account-management “owner” capability as a permission granted to an authorized `ADMIN` account, not as a fourth role. | Only `BUYER`, `AGENT`, and `ADMIN` are seeded in `V2`. Adding a fourth role would expand the RBAC surface and conflict with the accepted role model. The exact permission name and grant mechanism require owner approval. | `PROPOSED — PENDING OWNER APPROVAL` |
| S8-D11 | Prefer account deactivation/soft deletion over physical deletion. Preserve historical properties, inquiries, conversations, messages, and audit records; define reactivation and revocation behavior before implementation. | `AccountStatus` already supports `ACTIVE`, `INACTIVE`, and `SUSPENDED`. Physical deletion would break accepted history-preservation and audit constraints and could cascade-delete notifications. | `PROPOSED — PENDING OWNER APPROVAL` |
| S8-D12 | Keep self-service `GET/PATCH /api/v1/users/me` unchanged. Add privileged account-management routes only under an owner-approved admin permission scope, with explicit status-transition and response contracts. | The existing self-service endpoints are already tested and should not be repurposed. Privileged operations need separate authorization, auditing, and revocation integration. | `PROPOSED — PENDING OWNER APPROVAL` |
| S8-D13 | Implement approved session policies in Stage 8.2 by reusing existing WebSocket revocation: idle `30m`, absolute `12h`, multiple sessions with optional cap `5`, and admin idle `15m`. Do not introduce a separate session store. | SD-04 and SD-49 are already approved. `server.servlet.session.timeout` and `spring.session.timeout` are `30m`; absolute timeout, HTTP concurrent-session enforcement, and shorter admin idle timeout are not implemented. `WebSocketSessionRevocationService` already supports account/socket revocation. | `PROPOSED — PENDING OWNER APPROVAL` |
| S8-D14 | Capture last successful login by updating `User.lastLoginAt` alongside the existing `AuditEventService.recordLoginSuccess(...)` call. Do not alter password, registration, or token semantics. | `User.lastLoginAt` exists in the entity/schema but is never written in production code. Account management needs the value, but the write path must remain minimal and auditable. | `PROPOSED — PENDING OWNER APPROVAL` |
| S8-D15 | Extend the existing vanilla HTML/CSS/JS frontend with dashboard, notification-center, and account-management modules. Do not introduce React/Vue/Angular or a build system in Stage 8.1. | The repository has no frontend framework or build tooling and vendors STOMP 7.5.0 directly. Reusing `management-shell.js`, API helpers, and Stage 7 lifecycle cleanup reduces risk. Accessibility and responsive behavior remain mandatory acceptance gates. | `PROPOSED — PENDING OWNER APPROVAL` |

## 4. Decisions explicitly not made in Stage 8.1

The following remain open and must not be treated as approved by this register:

- Exact dashboard metric definitions, time windows, chart/table layouts, and export behavior.
- Whether notification dedupe requires durable storage or a V20 migration.
- Whether any notification category receives automatic retention/pruning.
- The concrete permission name and grant mechanism for owner-level account management.
- Whether privileged account management includes role changes in addition to status transitions.
- Concrete session-cap enforcement scope for HTTP versus WebSocket sessions.
- Any Stage 8.2 implementation schedule, environment, or deployment plan.

## 5. Approval ledger

| ID | Owner decision | Approval date | Implementation authorization |
|---|---|---|---|
| S8-D01 | Pending | — | Not authorized |
| S8-D02 | Pending | — | Not authorized |
| S8-D03 | Pending | — | Not authorized |
| S8-D04 | Pending | — | Not authorized |
| S8-D05 | Pending | — | Not authorized |
| S8-D06 | Pending | — | Not authorized |
| S8-D07 | Pending | — | Not authorized |
| S8-D08 | Pending | — | Not authorized |
| S8-D09 | Pending | — | Not authorized |
| S8-D10 | Pending | — | Not authorized |
| S8-D11 | Pending | — | Not authorized |
| S8-D12 | Pending | — | Not authorized |
| S8-D13 | Pending | — | Not authorized |
| S8-D14 | Pending | — | Not authorized |
| S8-D15 | Pending | — | Not authorized |

## 6. Stage 8.2 entry gate

Stage 8.2 may start only after the owner approves or rejects each S8-D01–S8-D15 item and records the outcome in this register. Implementation must then be limited to approved decisions and must preserve all Stage 6 and Stage 7 acceptance evidence unless a new, explicitly approved change invalidates a specific claim.
