# EstateVista V3 API Inventory and Validation-Gap Assessment

| Field | Value |
|---|---|
| Document | V3 API Inventory and Validation-Gap Assessment |
| Status | **Audit output (Stage 1)** — findings are proposals pending owner review |
| Date | 2026-12-09 |
| Baseline | `v2.0.0-s7` (`0b0a914540974f60ccbbc9b9608794768af1b515`) |

## 1. Method and scope

Inventory every application API surface (REST controllers, WebSocket messaging,
health) and evaluate validation at three layers: request/DTO validation,
service-level business validation, and database-level integrity enforcement.

This records the Stage 1 assessment. The Stage 2.1 endpoint matrix, corrections,
and direct HTTP results are recorded locally in
`docs/validation/v3/stage-2/stage-2.1-report.md`.

## 2. Endpoint inventory summary

- REST controllers: 14 (see [V3_CODEBASE_AUDIT.md](V3_CODEBASE_AUDIT.md)).
- Inventoried mapping annotations during audit: 67 across controllers.
- Key route groups covered: auth (register/login/csrf/me/logout/reset-password),
  users, admin users, admin properties/assignments, properties (public,
  management, images, related, status, featured), favorites, inquiries,
  conversations/messages/read-state, notifications, dashboards, WebSocket
  messaging (`/chat.send`), health.

## 3. Validation-layer assessment

### 3.1 Request/DTO validation (mostly present)

- Registration DTO: `@NotBlank`, `@Email`, `@Size`, `@ValidPassword`,
  `@JsonAnySetter` unknown-field capture, `@NotEmpty` password.
- Login DTO: `@NotBlank`, `@Email`, `@Size`, unknown-field capture.
- Property create DTO: `@NotNull/@NotBlank`, `@Size`, `@DecimalMin/@Digits`,
  `@Pattern`, nested `@Valid` location/residential/commercial DTOs, unknown-field
  capture.
- Inquiry DTO: `@NotBlank`, `@Size`, unknown-field capture.
- Admin managed account DTO: allowlist pattern with `@NotBlank/@Size/@Email`
  and unknown-field guard.

### 3.2 Service-level validation

- Ownership/role checks in authorization services; property lifecycle allowed
  transitions map; favorites pagination/sort/limits; inquiry status transitions;
  notification paging limits; favorites batch limits.

### 3.3 Database-level integrity

- Flyway CHECK constraints, unique constraints, FKs reviewed; app-level
  validation complements DB constraints for selected flows.

## 4. Confirmed validation gaps (Stage 2 inputs)

| ID | Gap | Affected DTOs | Severity | Stage |
|---|---|---|---|---|
| VAL-01 | Phone-number fields use length-only constraints (`@Size(max=20)`) with no format validation; alphabetic content can pass through direct API requests | `RegisterRequest`, `CreateManagedAccountRequest`, `UpdateProfileRequest`, `UserService` normalization | High | Stage 2 |
| VAL-02 | `UpdateProfileRequest` relies on service-level checks for names/phone | `UpdateProfileRequest` | Medium | Stage 2 |
| VAL-03 | Property location payload allows independent nullable latitude/longitude without pair validation | `PropertyLocationRequest` | Medium | **Resolved in V3 Stage 4.1:** strict JSON-number + paired/range/scale validation at DTO + service; merged PATCH/PUT semantics; Flyway V25 DB backstop; tests |
| VAL-04 | Query-parameter validation for property search relies on controller/service defaults plus runtime checks; no exhaustive negative matrix yet | `PropertyController`, `PropertyService` | Medium | Stage 2 |

## 5. Error handling

- Central `GlobalExceptionHandler` maps framework and application exceptions to
  the shared JSON error envelope with consistent status codes; CSRF/security
  failures routed through the same envelope; branded public 404; no stack trace or
  message leakage for server errors.
- Remaining gap: full exhaustive negative testing matrix is Stage 2 work.

## 6. Stage 2 corrective scope implication

The Stage 2 proposal will consume these VAL-* findings, add focused
direct-API validation tests, and keep database constraints unchanged unless a
confirmed defect requires otherwise.

---

*See [V3_FINDINGS_AND_STAGE2_SCOPE.md](V3_FINDINGS_AND_STAGE2_SCOPE.md).*
