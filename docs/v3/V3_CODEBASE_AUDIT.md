# EstateVista V3 Consolidated Codebase Audit

| Field | Value |
|---|---|
| Document | V3 Consolidated Codebase Audit |
| Status | **Audit output (Stage 1)** — findings are proposals pending owner review |
| Date | 2026-12-09 |
| Baseline | `v2.0.0-s7` (`0b0a914540974f60ccbbc9b9608794768af1b515`) |
| Branch | `v3-stage-1-initialization-audit` |

This document consolidates the Stage 1 source-level audits previously recorded
separately: backend architecture and code quality, database and persistence,
frontend structure and maintainability, and security architecture. It preserves
all findings, statistics, evidence qualifications and cross-references from the
former per-area audit files. No Stage 1 remediation was executed. Consolidated
findings with stable IDs and corrective proposals are maintained in
[V3_FINDINGS_AND_STAGE2_SCOPE.md](V3_FINDINGS_AND_STAGE2_SCOPE.md).

---

## 1. Backend architecture and code-quality audit

### 1.1 Scope and method

Reviewed areas of the complete Spring Boot backend source tree on the verified
V2 baseline (not limited to files changed during V2 remediation cycles):

- Package/module boundaries and class responsibilities.
- Controller/service/repository/DTO/entity separation.
- Dependency and transaction boundaries.
- Exception handling and error envelope.
- Configuration and cross-cutting concerns.
- Performance-sensitive read paths (public discovery, detail, favorites, dashboards).

Evidence is from source inspection at the baseline commit; severity ratings
distinguish confirmed observations from probable-but-not-fully-verified ones.

### 1.2 Coverage statistics (verified from source)

| Metric | Value |
|---|---:|
| Controllers | 14 (REST + health + error) |
| Services | 24 |
| Repositories | 22 |
| Entities | 21 |
| DTO classes | 66 |
| Flyway migrations | 20 |
| Backend test classes | 79 |
| Endpoints inventoried in this audit | 67 mapping annotations across controllers |

Controller inventory (REST prefixes and route groups):

| Controller | Primary mapping |
|---|---|
| `AuthController` | `/api/v1/auth` |
| `UserController` | `/api/v1/users` |
| `AdminUserController` | `/api/v1/admin/users` |
| `AccountActivationController` | `/api/v1/auth` (activation/reset subpaths) |
| `DashboardController` | `/api/v1/dashboard` |
| `FavoriteController` | `/api/v1/favorites` |
| `InquiryController` | `/api/v1` |
| `ConversationController` | `/api/v1` |
| `ChatSendController` | STOMP `/chat.send` |
| `NotificationController` | `/api/v1/notifications` |
| `PropertyImageController` | `/api/v1/properties/{propertyId}/images` |
| `PropertyController` | `/api/v1/properties` |
| `HealthController` | `/api/v1/health` |
| `ApiErrorController` | `${server.error.path:/error}` |

### 1.3 Findings

#### Architecture and maintainability

| ID | Title | Severity | Status |
|---|---|---|---|
| BE-01 | `PropertyService` combines DTO validation, orchestration, query specifications and mapper logic in a single large class | Medium | Confirmed |
| BE-02 | Mixed constructor injection style in `GlobalExceptionHandler` (field injection plus constructor overloads) | Low | Confirmed |
| BE-03 | `PermissionsPolicy` Spring Security config deprecation warning at compile time | Low | Confirmed |
| BE-04 | Backend module has no explicit internal layering contract beyond package conventions | Informational | Probable but not fully verified |
| BE-05 | Excessive DTO field-count/observability duplication across create/update request DTOs | Low | Probable but not fully verified |

#### Reliability and business logic

| ID | Title | Severity | Status |
|---|---|---|---|
| BE-06 | Conversation status and participant invariants are enforced application-side only | Medium | Confirmed |
| BE-07 | Audit-log writes are transactional with business writes and failures are non-fatal | Informational (approved design) | Confirmed |
| BE-08 | Favorites duplicate handling performs an extra insert/lookup retry path after conflict absorption | Low | Confirmed |

#### Performance and efficiency

| ID | Title | Severity | Status |
|---|---|---|---|
| BE-09 | Notification read path performs an extra entity read after the conditional update | Low | Confirmed |
| BE-10 | Public detail and discovery paths use Specifications; performance evidence limited to existing tests | Informational | Unverified |

#### Dependencies and configuration

| ID | Title | Severity | Status |
|---|---|---|---|
| BE-11 | Dependency versions inherited from Spring Boot 4.1.2 parent without explicit review of transitive upgrades | Low | Probable but not fully verified |

### 1.4 Detailed observations

#### Oversized class (BE-01)

`com.estatevista.property.PropertyService` performs create/update validation,
lifecycle transitions, authorization calls, audit writes, amenity handling and
query specification construction. The class is large and mixes orchestration
with query building; this is a maintainability risk for the upcoming property
comparison, recently-viewed and visit-scheduling features, which will further
expand this surface.

#### Exception handling (BE-02, BE-03)

`GlobalExceptionHandler` exposes a no-arg constructor for tests plus an
`@Autowired` constructor; constructor selection is acceptable but the pattern
should be normalized. The Spring Security `permissionsPolicy(...)` Customizer
overload is deprecated (compile-time warning), indicating a version-level API
drift risk.

#### Conversation domain (BE-06)

The schema enforces conversation uniqueness and foreign keys, but status and
participant-role constraints are not database-enforced; the domain service owns
these rules. The upcoming simplified visit scheduling should reuse the same
authorization and transaction patterns rather than duplicating invariants.

### 1.5 Conclusion

The V2 backend is structurally mature, with a deny-by-default security chain,
centralized error envelope, database-backed rate limiting, Flyway/Hibernate
consistency, and broad integration coverage. No critical or high-severity
backend defects were confirmed during Stage 1 source review. Medium-severity
maintainability observations are recorded, and the principal Stage 2
corrective themes are validation coverage completion, conversation/status
persistence hardening, and query-boundary cleanup.

---

## 2. Database and persistence audit

### 2.1 Scope and method

Reviewed all Flyway migrations V1–V20, JPA entities, repositories, and the
persistence configuration relevant to the V3 work programme (identity linking,
property coordinates, visit scheduling, audit history, retention).

### 2.2 Migration integrity

- Migration chain is linear V1–V20 with later hardening migrations
  (V18 inquiry lifecycle tightening, V19 chat idempotency).
- `application.yml` sets `flyway.validate-on-migrate: true`, `clean-disabled:
  true`, and Hibernate `ddl-auto: validate`; no schema drift is silently created.
- Baseline run in Stage 1 validated all migrations on a disposable PostgreSQL 18
  cluster (`estatevista_test`): "Successfully validated 20 migrations" and
  schema state reached version `v20`.
- Stage 1 made **no schema changes** and did not modify released migrations.

### 2.3 Constraint and integrity findings

| ID | Title | Severity | Status |
|---|---|---|---|
| DB-01 | `properties.latitude/longitude` nullable with range checks only; no lat/long pair constraint | Medium | **Resolved in V3 Stage 4.1:** Flyway V25 `ck_properties_coordinates_paired`; existing range checks retained; optional paired coordinates; no backfill |
| DB-02 | No Google identity provider/subject storage yet (`users.password_hash` NOT NULL with no identity link table) | High (for V3 readiness) | Confirmed |
| DB-03 | Conversation status/participant invariants not DB-enforced | Medium | Confirmed |
| DB-04 | No retention/purge strategy for notifications, messages, audit logs, tokens, rate-limit events, outbox dead letters | Medium | Confirmed |

### 2.4 Data growth and retention

- Spring Session JDBC cleanup is configured (expiry cleanup).
- Rate-limit events use per-key window deletes; no global expired-row purge job
  identified in the reviewed service.
- Notification, message, read-state, audit, and outbox tables lack an explicit
  retention policy; retention decisions are deferred (V3-05, V3-06, V3-15).

### 2.5 Entity-to-schema consistency

Key entity fields, nullability, lengths, and check constraints reviewed against
migrations; no critical mismatch confirmed in the inspected subset.

### 2.6 V3 schema implications (future work, no schema changes in Stage 1)

- Property coordinates: nullable lat/long with range checks exist; pairing and
  geo-index requirements are Stage 4 considerations (approved V3 direction).
- Google identity linking: requires new identity-link model/migration (V3-08).
- Visit scheduling: requires new domain model/migration (V3-05 approved feature).
- Audit history: existing `audit_logs` storage supports bounded admin summary;
  standalone history endpoint is deferred (V3-06).

### 2.7 Conclusion

Persistence architecture is consistent and hardened for V2 baseline behaviour;
identified gaps are forward-looking and should be resolved only in later stages
with owner approval and stage-specific verification.

---

## 3. Frontend structure and maintainability audit

### 3.1 Scope and method

Reviewed page inventory, script organization, CSS organization, shared
utilities, API integration patterns, auth/session handling, forms/validation/
error/loading states, and existing tests. Visual redesign is explicitly deferred
to Stages 6–8.

### 3.2 Verified inventory statistics

| Metric | Count |
|---|---:|
| HTML pages | 32 (public, auth, dashboards, dev setup-check) |
| CSS files | 14 |
| JavaScript modules/scripts | 59 (excluding vendor/tests) |
| ES module files (`.mjs`) | 1 (`dev-server.mjs`) in source inventory; test harness `.mjs` files under `tests/` |
| Frontend Node tests | 8 files (`tests/*.test.mjs`) |
| Runtime browser harness | `tests/workspace.browser.mjs` (static inspection) |

Public pages: index, properties, property-details, about, contact, favorites,
login, register, activate, 404. Authenticated area: dashboard (buyer/agent/admin),
notifications, profile.

### 3.3 Observations

- Architecture is hybrid (classic imperative scripts for public pages plus ES
  modules for auth/dashboard/chat), with shared `core/api.js`, `core/config.js`,
  auth services, and pure helpers as stable seams.
- Duplication of validators/constants across scripts is probable but quantified
  only partially during Stage 1 source review; no refactor was performed.
- Mixed global-window bridge contracts (`window.EVPublicPropertyApi`) are a
  fragility risk for the planned redesign.
- Accessibility and responsive behaviour were source-reviewed at a baseline
  level; runtime browser matrices remain deferred.

### 3.4 Conclusion

The technical foundation is suitable for the approved vanilla-stack redesign;
Stage 6 remains responsible for visual design decisions. No redesign or
framework migration was performed in Stage 1.

---

## 4. Security architecture audit

### 4.1 Scope and method

Reviewed Spring Security configuration, session/CSRF/CORS policy, password
handling, authorization services, WebSocket security, file upload/media
handling, rate limiting, and error exposure. Reviewed against OWASP security
principles as a review framework; no formal certification or compliance claim
is made.

### 4.2 Verified security posture (baseline)

- Deny-by-default filter chain with explicit allowlists.
- Session-based authentication with Spring Session JDBC (30m timeout), secure
  cookie settings, CSRF token repository/rotation, Origin/Referer validation.
- Exact-origin CORS for credentialed API use; no wildcard origins.
- BCrypt (cost 12) with delegating encoder; context-word and breached-password
  policy.
- Role-based gates for buyer/agent/admin; participant-only chat authorization;
  admin-only privileged routes.
- Rate limiting backed by PostgreSQL with advisory locks and SHA-256 key digests.
- CSP with exact Cloudinary image host; HSTS, frame deny, referrer policy,
  permissions policy; no-stack-trace error responses.
- File upload limits (5MB file / 6MB request), Cloudinary opt-in adapter.

### 4.3 Security findings

| ID | Title | Severity | Status |
|---|---|---|---|
| SEC-01 | Spring Security `permissionsPolicy` API deprecation at baseline | Low | Confirmed |
| SEC-02 | Future Google Sign-In must preserve session/CSRF/role semantics | High (future readiness) | Confirmed design requirement |
| SEC-03 | Email-recovery flows (activation/reset) token security design present; delivery mechanism Stage 3 | Medium (future readiness) | Confirmed design requirement |
| SEC-04 | Error and diagnostic exposure audit (SD-44) partially design-scoped | Low | Probable but not fully verified |

### 4.4 Risk classification

No critical or high severity *defect* was confirmed in the authenticated,
authorization, or media paths during Stage 1 source review. Risks to the
product are recorded as future-stage requirements (Google identity, email
delivery, retention, observability) with severity assigned accordingly.

### 4.5 Conclusion

The baseline security architecture is substantially hardened and suitable as
the foundation for V3 approved features. Stage 1 did not implement new security
functionality.

---

*Consolidated Stage 1 findings and Stage 2 corrective scope:
[V3_FINDINGS_AND_STAGE2_SCOPE.md](V3_FINDINGS_AND_STAGE2_SCOPE.md).*
