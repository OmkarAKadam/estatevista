# EstateVista V3 Backend Architecture and Code-Quality Audit

| Field | Value |
|---|---|
| Document | V3 Backend Architecture and Code-Quality Audit |
| Status | **Audit output (Stage 1)** — findings are proposals pending owner review |
| Date | 2026-12-09 |
| Baseline | `v2.0.0-s7` (`0b0a914540974f60ccbbc9b9608794768af1b515`) |
| Branch | `v3-stage-1-initialization-audit` |

## 1. Scope and method

This audit covers the complete Spring Boot backend source tree on the verified
V2 baseline and is not limited to files changed during V2 remediation cycles.

Reviewed areas:

- Package/module boundaries and class responsibilities.
- Controller/service/repository/DTO/entity separation.
- Dependency and transaction boundaries.
- Exception handling and error envelope.
- Configuration and cross-cutting concerns.
- Performance-sensitive read paths (public discovery, detail, favorites, dashboards).

Evidence below is from source inspection at the baseline commit; severity
ratings distinguish confirmed observations from probable-but-not-fully-verified
ones, as required by the Stage 1 instructions.

## 2. Coverage statistics (verified from source)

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

## 3. Findings

### 3.1 Architecture and maintainability

| ID | Title | Severity | Status |
|---|---|---|---|
| BE-01 | `PropertyService` combines DTO validation, orchestration, query specifications and mapper logic in a single large class | Medium | Confirmed |
| BE-02 | Mixed constructor injection style in `GlobalExceptionHandler` (field injection plus constructor overloads) | Low | Confirmed |
| BE-03 | `PermissionsPolicy` Spring Security config deprecation warning at compile time | Low | Confirmed |
| BE-04 | Backend module has no explicit internal layering contract beyond package conventions | Informational | Probable but not fully verified |
| BE-05 | Excessive DTO field-count/observability duplication across create/update request DTOs | Low | Probable but not fully verified |

### 3.2 Reliability and business logic

| ID | Title | Severity | Status |
|---|---|---|---|
| BE-06 | Conversation status and participant invariants are enforced application-side only | Medium | Confirmed |
| BE-07 | Audit-log writes are transactional with business writes and failures are non-fatal | Informational (approved design) | Confirmed |
| BE-08 | Favorites duplicate handling performs an extra insert/lookup retry path after conflict absorption | Low | Confirmed |

### 3.3 Performance and efficiency

| ID | Title | Severity | Status |
|---|---|---|---|
| BE-09 | Notification read path performs an extra entity read after the conditional update | Low | Confirmed |
| BE-10 | Public detail and discovery paths use Specifications; performance evidence limited to existing tests | Informational | Unverified |

### 3.4 Dependencies and configuration

| ID | Title | Severity | Status |
|---|---|---|---|
| BE-11 | Dependency versions inherited from Spring Boot 4.1.2 parent without explicit review of transitive upgrades | Low | Probable but not fully verified |

## 4. Detailed observations

### 4.1 Oversized class (BE-01)

`com.estatevista.property.PropertyService` performs create/update validation,
lifecycle transitions, authorization calls, audit writes, amenity handling and
query specification construction. The class is large and mixes orchestration
with query building; this is a maintainability risk for the upcoming property
comparison, recently-viewed and visit-scheduling features, which will further
expand this surface.

### 4.2 Exception handling (BE-02, BE-03)

`GlobalExceptionHandler` exposes a no-arg constructor for tests plus an
`@Autowired` constructor; constructor selection is acceptable but the pattern
should be normalized. The Spring Security
`permissionsPolicy(...)` Customizer overload is deprecated (compile-time
warning), indicating a version-level API drift risk.

### 4.3 Conversation domain (BE-06)

The schema enforces conversation uniqueness and foreign keys, but status and
participant-role constraints are not database-enforced; the domain service owns
these rules. The upcoming simplified visit scheduling should reuse the same
authorization and transaction patterns rather than duplicating invariants.

## 5. Conclusion of backend audit

The V2 backend is structurally mature, with a deny-by-default security chain,
centralized error envelope, database-backed rate limiting, Flyway/Hibernate
consistency, and broad integration coverage. No critical or high-severity
backend defects were confirmed during Stage 1 source review. Medium-severity
maintainability observations are recorded, and the principal Stage 2
corrective themes are validation coverage completion, conversation/status
persistence hardening, and query-boundary cleanup.

---

*See [V3_FINDINGS_AND_STAGE2_SCOPE.md](V3_FINDINGS_AND_STAGE2_SCOPE.md) for the
consolidated findings register and Stage 2 corrective scope proposal.*
