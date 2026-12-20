# EstateVista V3 Consolidated Findings Register and Stage 2 Corrective Scope

| Field | Value |
|---|---|
| Document | V3 Consolidated Findings Register and Stage 2 Corrective Scope |
| Status | Consolidated V3 findings through Stage 10 local preparation. Hosted gates remain open. |
| Date | 2026-12-09 |
| Baseline | `v2.0.0-s7` (`0b0a914540974f60ccbbc9b9608794768af1b515`) |
| Revision note | F-01 classification corrected; F-02–F-10 reviewed for severity, evidence, verification status, stage assignment, duplicates, corrective recommendation and acceptance criteria; complete proposed Stage 2 corrective scope added. F-01 is an approved future Stage 3 requirement, not inherently a V2 defect. |

## 1. Purpose

This consolidated register converts verified, probable and unverified audit
observations from Stage 1 into actionable findings with stable identifiers, then
derives a prioritized Stage 2 corrective scope. Stage 1 made no application
changes. Stage 2.1 dispositions appear below. The original findings retain their
Stage 1 evidence and classification.

| Stage 2.1 item | Implementation disposition |
|---|---|
| S2-01 | Shared phone format and normalization policy covers registration, self-service profiles, and managed account creation and edits. |
| S2-02 | Runtime request validation covers strict JSON types, explicit nulls, property updates and discovery filters, pagination, and multipart fields. The endpoint inventory and verification are in `docs/validation/v3/stage-2/stage-2.1-report.md`. |
| S2-04 | New conversations check distinct active participants and current property eligibility under lock. The original participants can retrieve permanent history through its authorized routes, and REST and STOMP share the participant role guard. Existing Flyway constraints continue to enforce relationships and uniqueness. |
| S2-05 | Public property discovery specifications moved to a package-private class. Transaction orchestration stays in `PropertyService`. |
| S2-06 | The installed Spring Security version's `permissionsPolicyHeader` API configures the existing header. |
| S2-07 | `GlobalExceptionHandler` has one Spring-injected audit provider. Malformed-request and validation errors retain the shared API envelope. |

### Stage 2.2 implementation dispositions (proposed; owner review pending)

| Item | Disposition |
|---|---|
| Notification deduplication | V21 `event_key` + unique `(recipient_id,event_key)`; `ON CONFLICT DO NOTHING`; stable `chat.message:{messageId}`; original transaction; conflict retries skip duplicate realtime hints; historical per-id `legacy:` keys preserve V1-V20 data; concurrency/recipient/repeated-event/replay/rollback tests. |
| Notification retention | Scheduled bounded `NotificationRetentionWorker`; read-only aging; unread indefinite; `retention-days=365`, `batch-size=500`, `max-batches-per-run=10`, hourly + 1h initial delay, `enabled=true`; `FOR UPDATE SKIP LOCKED`; notification-only deletion; restart-safe; failure-safe. |
| S2-08 | **Implemented additive ordering index** V22 `(recipient_id,created_at DESC,id DESC)` based on PostgreSQL `EXPLAIN ANALYZE` at 50,000 disposable rows; existing read filters/count adequate; no API, ordering, pagination, permission, N+1, cache, denormalized-counter or speculative infrastructure change. |
| Observability | Safe message + throwable rendering; preserve request correlation/redaction; readiness/liveness/health with DB readiness; safe scheduled cleanup + WebSocket scheduled failure logging; existing security/audit + image retry observability retained; secrets/private content excluded. |
| Operational retention | Notifications + expired `auth_rate_limit_events` implemented; rate-limit retention config `app.rate-limit.retention`, `retention-seconds=86400`, `batch-size=1000`, `max-batches-per-run=10`, hourly + 1h, `enabled=true`, effective retention at least longest active window. Sessions use framework expired cleanup + explicit revocation; logs use external retention; expired/consumed account tokens, completed media cleanup, administrative/security audit and all protected history are preserved; unresolved durations documented. |
| Verification | Reusable verification cluster + `backend/scripts/verify-http.py`; Postman v2.1 + Newman; original 49 + Stage 2.2 direct checks; migration V1-V22 checks; fresh + populated upgrade + seeders; full regression. |
| Clean disposable DB | Unique per-run cluster/data/log; ownership sentinel; actual identity/data_directory; empty schema; protected database rejection; atomic overlap lock; connection/cache bounds; `estatevista_test*`; no reset/delete; owned shutdown; diagnostics; accurate exits; Windows Administrator limitation; cross-platform tool discovery. |
| Documentation | Existing API/Database/Security/Testing/V3 docs updated; no competing hierarchy; Stage 2.2 consolidated report at ignored `docs/validation/v3/stage-2/stage-2.2-report.md`; validation housekeeping recorded only there. |

## 2. Findings summary

### 2.1 Severity and verification-status counts

| Severity | Count | Status notes |
|---|---:|---|
| Critical | 0 | None confirmed |
| High | 1 confirmed in-scope validation gap (F-02); 1 approved future-stage requirement (F-01, not a V2 defect) | F-01 reclassified; F-02 confirmed source-level |
| Medium | 5 | DB pair constraint, conversation status/participant enforcement, retention, oversized class + cohesion, validation breadth |
| Low | 5 | Deprecated API, DI pattern, error handling nuance, performance note, query-parameter negative coverage |
| Informational | 4 (see §2.4) | Architectural observations/deferred items recorded in the consolidated codebase audit |

### 2.2 All actionable findings (Stage 1 register)

| ID | Category | Title | Severity | Verification | Dev-stage | Duplicates / cross-references |
|---|---|---|---:|---|---|---|
| F-01 | Security/Identity | Google Sign-In identity-link storage absent from V2 baseline | Not a V2 defect; **approved future Stage 3 requirement** (readiness gap, formerly High (future readiness)) | Confirmed (source-level): `users.password_hash` NOT NULL, no identity-link table; no OAuth2/OIDC relying party in baseline | **Stage 3** (approved Google authentication + account linking; Spring Security OAuth2/OIDC; session/CSRF/role semantics preserved) | `DB-02`, `SEC-02`, approved backlog `V3-08`, roadmap Stage 3, `V3_DECISION_RECORD` Google sign-in; scope §2.3/2.4 V3 roadmap |
| F-02 | Validation | Phone-number format validation missing at DTO layer | **High** | Confirmed (source-level): `RegisterRequest.phone`, `CreateManagedAccountRequest`, `UpdateProfileRequest` use `@Size(max=20)`/service checks only; no format rejection of alphabetic input; `UserService` normalization only | **Stage 2** | `VAL-01`, `VAL-02`, approved backlog `V3-09`, `FR-VAL-001`, mandatory faculty-requested validation (Google Sign-In + phone digit validation in V3 backlog preamble) |
| F-03 | Database | Property latitude/longitude pair constraint absent | **Medium** | **Resolved in V3 Stage 4.1:** app + DB both-or-neither, range, strict representation, precision, omitted/null semantics; **Flyway V25** `ck_properties_coordinates_paired`; conservative populated migration check | **Stage 4.1 implemented** | `DB-01`, `VAL-03`, roadmap Stage 4; corrective-scope S2-03 |
| F-04 | Database/Architecture | Conversation status/participant enforcement application-only | **Medium** | Confirmed (source-level): schema enforces uniqueness + FKs only; status and participant-role invariants owned by domain service | **Stage 2** (persistence/service hardening where owner-approved) with **Stage 5** relevance (visit scheduling must reuse, not duplicate, invariants) | `DB-03`, `BE-06`, original register assignment Stage 2/5 |
| F-05 | Data/Ops | Retention policy missing for notifications/messages/audit/outbox and other operational data | **Medium** | Confirmed (source-level): no explicit retention/purge for notifications, messages, read states, `audit_logs`, tokens, rate-limit events, outbox dead letters; Spring Session + per-key window deletes only | **Later owner-approved retention scope**: approved backlog `V3-05` (notification dedup + retention), `V3-15` (production observability + retention), `V3-06` (audit-history + retention); original register shorthand "Stage 9/3" is superseded by these approved backlog IDs; original register assignment requires owner confirmation | `DB-04`, `V3-05`, `V3-06`, `V3-15`, roadmap §2.4 notification retention/pruning + administrator audit history; **not** Stage 2 |
| F-06 | Architecture | `PropertyService` oversized class | **Medium** | Confirmed (source-level): ~1,370 lines; combines create/update validation, lifecycle, authorization, audit, amenity handling, query specifications, mapping; compile-time observation, maintainability risk not a runtime defect | **Stage 2** (optional refactor; preparatory for Stage 5 features); assignment review: register said Stage 2, corrective scope lists it as optional | `BE-01`, corrective scope §3.1 item 2, roadmap Stage 2 |
| F-07 | Security/Quality | Spring Security `permissionsPolicy` API deprecation warning | **Low** | Confirmed (build-level): compile-time deprecation warning at `SecurityConfig.java` `.permissionsPolicy(...)`; no security impact demonstrated | **Stage 2** optional backend-quality hygiene (original register shorthand "Stage 9/2"; corrective scope places it in backend quality stage; recommend Stage 2 hygiene within Stage 2, not feature scope; owner to confirm stage target) | `BE-03`, `SEC-01`, `V3-01`/`V3-09` only insofar as regression; **not** a confirmed security defect |
| F-08 | Quality | Mixed constructor/no-arg DI pattern in exception handler | **Low** | Confirmed (source-level): `GlobalExceptionHandler` has no-arg constructor (for standalone tests) + `@Autowired` constructor; functionally acceptable; maintainability only | **Stage 2** (optional hygiene); original "Optional → Stage 2" | `BE-02`; no duplicate finding |
| F-09 | Performance | Notification read path double entity read | **Low** | Confirmed (source-level): `markRead` performs a pre-check read, conditional `markOneReadIfUnread`, then re-read; extra read is not shown to affect correctness; no performance measurement | **Stage 2** (optional, only after profiling or a correctness conflict) + **Stage 9** verification relevance; original register assignment Stage 2/9 | `BE-09`, `V3-13`, roadmap Stage 9; preserve forbidden-vs-already-read-vs-read-own semantics documented in source comment |
| F-10 | Requirements | Standalone admin audit-log endpoint deferred (V2.2 disposition retained) | **Informational** | Confirmed (documentation + source): standalone paginated read-only `GET /admin/audit-logs` deferred; existing `audit_logs` storage supports bounded admin summary; V2.2 disposition retained | **V3-06** (not Stage 2); owner-approved audit-history functionality + retention | approved backlog `V3-06`, `FRD` `FR-AUDIT-004`, `API_SPECIFICATION` §15, `DB-04`, `F-05`, roadmap §2.4 administrator audit history; **not** a Stage 2 defect |

### 2.3 Severity classification key

- Critical: severe security compromise, data loss, or fundamental failure — **none confirmed**.
- High: significant security/integrity/reliability/core-function defect — phone format gap (direct-API correctness). F-01 is *not* counted here: it is approved future-stage capability, not a V2 defect.
- Medium: meaningful functional/maintainability/performance problem.
- Low: limited-impact defect or worthwhile improvement.
- Informational: observation/architectural consideration, deferred item.
- F-01 nuance: absence of Google identity-link storage in V2 is expected baseline state; it is **not inherently a V2 defect**. It is an approved future Stage 3 implementation requirement. No Stage 2 correction; no Stage 3 work started.

### 2.4 Informational observations (from consolidated codebase audit; not separate actionable F-IDs)

- `BE-04` no explicit internal layering contract (probable; informational).
- `BE-05` DTO field-count duplication (probable; low/informational).
- `BE-07` audit-log writes transactional with business writes; failures non-fatal (approved design; informational).
- `BE-08` favorites duplicate retry path after conflict absorption (low; F-09's sibling cleanup not merged into F-09 because it concerns favorites insertion, not notification reads).
- `BE-10` public detail/discovery performance evidence limited (unverified; F-09 covers confirmed notification read extra read only).
- `BE-11` transitive dependency review pending (probable; low).
- `SEC-03` email-recovery token security design present; delivery mechanism Stage 3 (future readiness; not F-01 duplicate; not Stage 2).
- `SEC-04` error/diagnostic exposure partially design-scoped (probable; low).
- Frontend maintainability observations (hybrid architecture, possible validator duplication, `window` bridges) recorded in consolidated audit §3; redesign deferred to Stages 6–8; not Stage 2 findings.

### 2.5 Verification-status vocabulary used

Confirmed; Probable but not fully verified; Unverified; Future enhancement.
Speculative concerns are not represented as confirmed defects. Source-level
confirmation ≠ runtime verification; no exhaustive Postman/negative testing
campaign was executed in Stage 1.

## 3. Finding detail and corrective recommendations

Each finding states current accuracy, recommendation and practical acceptance
criteria. No corrective work is executed in Stage 1; owner approval and the
appropriate later stage are required.

### F-01 — Google Sign-In identity-link storage (approved future Stage 3 requirement; not a V2 defect)

- **Current accuracy:** earlier wording "missing in baseline / High" is retained
  as history only if quoted; corrected classification removes implication of a
  V2 shipped-defect. V2 has no Google identity provider/subject storage;
  `users.password_hash` is NOT NULL; no identity-link table; that is expected
  for V2, and V3 Stage 3 approves Google Sign-In with account linking.
- **Corrective recommendation (Stage 3, not Stage 2; not implemented):** add
  OAuth2/OIDC Google relying party; persist provider + provider subject
  (identity-link model/migration; decision `V3-08`); account linking by verified
  email or explicit linking flow per owner decision; preserve role/status
  checks, session creation/revocation, CSRF, secure cookies, origin checks,
  admin/agent/buyer roles; never auto-create privileged roles; never bypass
  existing `AccountStatus`. Secrets via environment only. Schema change only in
  Stage 3 with migration + Flyway checks; released migrations untouched.
- **Acceptance criteria:** Google login creates/links identity safely; unknown
  user policy implemented per owner; role/status enforced; session/CSRF model
  intact; CSRF + origin + session tests; account-linking negative tests;
  no password-hash downgrade; security review; regression green.

### F-02 — Phone-number format validation missing

- **Current accuracy:** High, Confirmed; in-scope Stage 2; duplicates merged
  (`VAL-01`, `VAL-02`, `V3-09`, `FR-VAL-001`). Phone fields are optional where
  blank/null permitted; when supplied, only length checks exist; alphabetic
  content passes via direct API. Requirement in approved backlog `V3-09`:
  reject alphabetic characters in mobile/phone fields via direct API; reject
  alphabetic in phone number fields submitted through Postman; normalization;
  consistent field-level errors; negative tests.
- **Corrective recommendation:** add reusable phone-format validation applied
  at DTO layer for `RegisterRequest`, `CreateManagedAccountRequest`,
  `UpdateProfileRequest`, and any other in-scope phone-carrying DTOs; mirror
  checks at service layer; reject (not silently strip) alphabetic content;
  normalize only per approved rules (e.g. trim, single leading `+`, spaces/
  hyphens policy per owner); consistent `VALIDATION_ERROR` field-level
  messages; database constraints unchanged unless a confirmed defect requires
  owner-approved change. Keep `@Size(max=20)` as well as format check.
- **Acceptance criteria:** direct-API alphabetic phone submissions return
  HTTP 400 `VALIDATION_ERROR` with `phone` field error; blank/null handling
  preserved where optional; valid in-scope formats accepted; over-length
  rejected; service-layer rejection for non-DTO callers; positive + negative
  tests at DTO + service + direct-API; no regressions.

### F-03 — Property latitude/longitude pair constraint absent

- **Current accuracy:** **Resolved in V3 Stage 4.1** (starting finding was
  Medium, Confirmed; duplicates `DB-01`, `VAL-03`, `@DecimalMin/@DecimalMax`;
  F-03 concerns half-set coordinates, while per-column ranges already existed).
- **Implemented:** require latitude+longitude together or neither at DTO +
  service; reject `latitude`-only or `longitude`-only payloads; preserve
  per-field range checks; strict JSON-number type; `NUMERIC(10,7)` scale;
  accurate field-level errors; merged PATCH/PUT validation; explicit
  omitted/null/clearing semantics. **Flyway V25** adds `CHECK ((latitude IS NULL)
  = (longitude IS NULL))`. No historical invalid value is invented or
  discarded; V25 fails conservatively if a half-set row exists and prints
  operator remediation. Existing both-null and valid paired values are
  preserved. Populated + fresh migration, checksums, direct DB, API, seeder and
  regression tests verify the change.

### F-04 — Conversation status/participant enforcement application-only

- **Current accuracy:** Medium, Confirmed; Stage 2 + Stage 5 relevance;
  duplicates merged (`DB-03`, `BE-06`). Schema has conversation uniqueness +
  FKs; status values, participant membership, and role constraints are enforced
  in the domain service; not DB-enforced. Not a demonstrated current defect;
  hardening opportunity. Original assignment recorded Stage 2/5.
- **Corrective recommendation:** enumerate invariants from source; add
  service-layer enforcement where gaps exist; decide (owner-approved) DB
  CHECK/FK/trigger/RLS vs application-only, preferring app + DB backstop
  without breaking existing flows; keep authorization model; reuse invariants
  for Stage 5 visit scheduling; no silent behavior change; test cross-participant
  access, invalid status transitions, foreign IDs, buyer/agent/admin.
- **Acceptance criteria:** invariant list documented; violating transitions
  rejected with consistent errors; DB backstop added only if safe with migration
  + existing-data check; conversation/message authorization regression; no
  disclosure of existence; regression green.

### F-05 — Retention policy missing for operational data

- **Current accuracy:** Medium, Confirmed; **not** Stage 2; scope expanded
  accurately: notifications, messages, read states, `audit_logs`, activation/
  recovery tokens, rate-limit events, outbox dead letters, Spring Session
  (handled for session expiry); no global purge jobs; retention decisions
  deferred. Approved backlog: `V3-05`, `V3-06`, `V3-15`. Original register
  shorthand "Stage 9/3" is likely inaccurate; recommend owner confirm mapping
  to `V3-05` (notification retention/dedup) + `V3-15` (observability/retention)
  + `V3-06` (audit retention) + roadmap Stage 9 verification; do not silently
  reassign.
- **Corrective recommendation:** owner-approved retention policy per data
  type; scheduled pruning with bounds; archival vs delete; preserve legal /
  academic requirements; test pruning; document operational runbook; no
  indiscriminate deletion. Corrective rec for Stage 2 excludes this.
- **Acceptance criteria:** policy decisions recorded per table; retention
  durations + legal constraints; pruning job tested; no deletion of retained
  business history; observability + audit retention decisions; runbook.

### F-06 — `PropertyService` oversized class

- **Current accuracy:** Medium, Confirmed (~1,370 lines; mixed
  responsibilities); maintainability, not a runtime defect; optional Stage 2;
  preparatory for approved Stage 5 features. No rewrite authorized; corrective
  scope says "only with measurements rather than speculative rewrites" (that
  phrase in backlog `V3-10`; corrective scope §3.1 lists refactor preparatory
  for Stage 5; owner to approve).
- **Corrective recommendation:** incremental extract (not rewrite):
  request/service validation, lifecycle transitions, authorization calls,
  audit writes, amenity handling, query specification construction, response
  mapping; preserve transaction boundaries; run full regression per slice;
  measure complexity before/after.
- **Acceptance criteria:** smaller cohesive collaborators; no behavior change;
  existing + added tests green; no authorization weakening; no unrelated
  renames; diffs reviewable; regression evidence.

### F-07 — Spring Security `permissionsPolicy` deprecation warning

- **Current accuracy:** Low, Confirmed at build level; no runtime/security
  failure shown; version-level API drift. Original register assignment says
  Stage 9/2; corrective scope §3.1 puts security deprecation remediation in
  backend quality stage; recommend Stage 2 optional hygiene (owner confirms
  final stage); not a security defect.
- **Corrective recommendation:** migrate `.permissionsPolicy(...)` to the
  supported replacement API for the project Spring Security version; keep
  policy content `camera=(), microphone=(), geolocation=()` (or owner-approved
  equivalent); verify emitted `Permissions-Policy` header; no header weakening.
- **Acceptance criteria:** deprecation warning removed; header present with
  same or stricter policy; security-header regression test; full backend
  regression; no unrelated security config change.

### F-08 — Mixed constructor/no-arg DI pattern in exception handler

- **Current accuracy:** Low, Confirmed; optional; no functional defect.
  `GlobalExceptionHandler` no-arg constructor retained for standalone tests;
  `@Autowired` constructor used by Spring.
- **Corrective recommendation:** prefer single constructor with test fixtures
  or field injection per project convention; keep standalone handler tests
  working without weakening; verify audit provider optional handling.
- **Acceptance criteria:** single idiomatic injection; standalone + Spring
  tests pass; no change to error-envelope behavior; no hidden audit gaps.

### F-09 — Notification read path double entity read

- **Current accuracy:** Low, Confirmed; no measured user impact; optional.
  `markRead` pre-checks ownership/existence to distinguish foreign/nonexistent
  vs already-read vs read-own without disclosing existence; conditional
  `markOneReadIfUnread`; re-reads entity for response + publish. The phrase
  "double read" in register shorthand means extra read(s) around update, not
  necessarily a correctness defect.
- **Corrective recommendation:** only with profiling or a correctness conflict:
  combine pre-check + update + return using `RETURNING`, or reduce re-read
  when `updated == 0` by returning current read state safely; preserve
  forbidden-vs-already-read-vs-read-own semantics; preserve publish only when
  transitioned to read; transaction correctness first.
- **Acceptance criteria:** no extra read on the unread-transition path (if
  pursued); already-read returns current; foreign/nonexistent forbidden
  without disclosure; realtime `read` event published only on transition;
  tests + measurement; regression green.

### F-10 — Standalone admin audit-log endpoint deferred

- **Current accuracy:** Informational; correctly recorded as deferred, not a
  Stage 2 defect; V2.2 disposition retained; approved backlog `V3-06`;
  `FRD` `FR-AUDIT-004`; `API_SPECIFICATION` §15; existing `audit_logs`
  bounded admin summary exists; standalone paginated read-only
  `GET /admin/audit-logs` not implemented; retention linked F-05.
- **Corrective recommendation (V3-06, owner-approved):** paginated,
  read-only admin-only endpoint + optional UI; filters per approved contract;
  append-only; redaction; retention decision; security tests; no private
  conversation content; no physical deletion of retained business history.
- **Acceptance criteria:** endpoint contract; admin-only; pagination/filters;
  no mutation; redaction; retention policy; tests; docs; regression.

## 4. Complete proposed Stage 2 corrective scope

**Stage 2 is not started.** Scope below is a complete proposal derived from
confirmed findings and validation-layer gaps; owner review/approval of Stage 1
and Stage 2 scope is required. Priorities: **P0** = mandatory for Stage 2
entry (faculty validation requirement); **P1** = recommended core corrective;
**P2** = optional hygiene/quality; **P3** = profiling-triggered optional.
"IDs" are proposed Stage 2 item IDs; "Linked findings" map back to §2.

| ID | Affected functionality | Linked findings / duplicates | Priority | Rationale |
|---|---|---|---|---|
| S2-01 | **Phone-number format validation.** `RegisterRequest`, `CreateManagedAccountRequest`, `UpdateProfileRequest`, any in-scope phone DTOs, `UserService` normalization; reject alphabetic content; retain optional blank/null; field-level errors; normalization; direct-API negative tests | F-02, VAL-01, VAL-02, V3-09, FR-VAL-001 | **P0 mandatory** | Confirmed in-scope validation gap; explicitly required for Stage 2 entry; currently length-only; direct API can inject non-phone data |
| S2-02 | **Complete backend validation coverage matrix + direct-API negative testing.** Every in-scope endpoint: required, null, blank, enum, range, date, format cases; DTO → service → DB layers; query-parameter validation; consistent `VALIDATION_ERROR` envelope | F-02, F-03, F-04?, VAL-01..VAL-04, F-02 duplicates, SEC-04, V3-09, Stage 2 purpose | **P0 mandatory** | Stage 2 purpose; faculty requirement; confirmed remaining gap; VAL-04 shows query-param negative matrix not exhaustive; no weakening existing tests |
| S2-03 | **Property location pairing.** latitude + longitude both-or-neither at DTO + service; preserve ranges; accurate field errors; optional owner-approved DB `CHECK` migration + backfill verification | F-03, VAL-03, DB-01, Stage 4 cross-ref | **P1** | **Resolved in V3 Stage 4.1:** application pairing/range/precision checks; **Flyway V25** `ck_properties_coordinates_paired`; conservative fail-before-alter scan; no backfill; verified half-set rejection at API + DB |
| S2-04 | **Conversation status + participant invariant hardening.** Enumerate and enforce invariants at service; evaluate DB backstop (owner-approved); authorization + status-transition + participant tests | F-04, BE-06, DB-03, Stage 5 cross-ref | **P1** | Confirmed app-only enforcement; integrity hardening; Stage 5 scheduling must reuse, not duplicate, invariants; avoid breaking flows |
| S2-05 | **PropertyService decomposition / cohesion.** Incrementally extract validation, lifecycle, authorization, audit, amenities, query-specification, mapping; preserve transactions + behavior; regression per slice; measure | F-06, BE-01, Stage 5 prep, V3-10 cross-ref | **P1** | Confirmed oversized class; reduce regression risk; prepare approved Stage 5 features; not a rewrite; optional per register but recommended core |
| S2-06 | **Spring Security `permissionsPolicy` API migration + backend hygiene.** Replace deprecated `.permissionsPolicy` API; verify `Permissions-Policy` header unchanged or stricter; regression test | F-07, BE-03, SEC-01 | **P2 optional** | Confirmed deprecation; version drift; no security downgrade; keep scope hygiene |
| S2-07 | **`GlobalExceptionHandler` injection normalization.** Single idiomatic constructor injection; keep standalone tests; verify audit provider | F-08, BE-02 | **P2 optional** | Confirmed mixed pattern; maintainability; no error-envelope change |
| S2-08 | **Notification `markRead` read-path cleanup.** Reduce extra read (e.g. `RETURNING` / branch on `updated`); preserve no-disclosure + already-read + transition-publish semantics; tests + measurement | F-09, BE-09, V3-13, Stage 9 cross-ref | **P3 optional (profiling-triggered)** | Confirmed extra read; low severity; correctness must not regress; no measured impact today |
| S2-09 | **Flyway/Hibernate + regression safety net maintained.** No migration in Stage 2 unless specifically approved; verify historical Flyway integrity; full PostgreSQL backend + frontend regression after corrective changes; docs reconciliation | F-01? no; F-03/F-04/F-05 conditional, DB findings, Stage 1 verification | **P0 verification obligation** | Required verification for any corrective work; no schema changes by default; historical Flyway checksums + V2 release tag verified |
| S2-10 | **Validation evidence + docs for Stage 2.** Validation matrix, direct-API negative tests, acceptance evidence, docs reconciliation; no release tag; no Stage 3+ | V3-09, execution-report policy, roadmap Stage 2/9 cross-ref | **P0/P1** | Complete corrective scope requires evidence; docs must stay accurate; no scope creep |

### 4.1 Suggested execution order (recommended; owner to approve)

1. **S2-01 + S2-02** (validation remediation + exhaustive direct-API negative
   matrix) — mandatory Stage 2 entry; independent, test-first.
2. **S2-04 + S2-03** (conversation + location invariant hardening; S2-03 DB
   portion only with owner-approved migration; S2-04 DB backstop only if safe)
   — order with verification-gated increments.
3. **S2-05** (PropertyService cohesion refactor) — incremental, after invariant
   behavior is pinned by tests; preparatory for Stage 5; not blocking P0.
4. **S2-06 + S2-07 + S2-08** — hygiene; S2-08 only on evidence.
5. **S2-09 + S2-10** — run throughout; final regression + evidence.

(This order matches §4 recommended priority in earlier version; "Property
lifecycle/service cohesion refactor" = S2-05; "Database invariant hardening" =
S2-03 + S2-04; "Notification read-path query cleanup" = S2-08; "Retention
groundwork" (F-05) is **not** Stage 2; F-05 retention + F-10 audit-history are
deferred to owner-approved later stages; F-01 Stage 3; F-03/F-04 partial
cross-stage relevance noted.)

### 4.2 Original recommended-priority cross-reference

- Priority 1: **VAL remediation and direct-API negative validation matrix**
  (F-02, VAL-*) → S2-01, S2-02.
- Priority 2: **Property lifecycle/service cohesion refactor** (F-06, F-04) →
  S2-05 + S2-04; preparatory for comparison/recently-viewed/visits.
- Priority 3: **Database invariant hardening where justified** (F-03, F-04) →
  S2-03 + S2-04; only with confirmed defects + owner-approved migration
  strategy; Stage 1 made no schema changes.
- Priority 4: **Notification read-path query cleanup** (F-09) + retention
  groundwork (F-05) → S2-08; retention **not** Stage 2; F-05 retention
  groundwork only after Stage 5 feature scope approval in original register;
  recommend owner confirm mapping to `V3-05`/`V3-15`.
- Priority 5: **Security deprecation remediation** (F-07) + hygiene (F-08) →
  S2-06 + S2-07.

### 4.3 Mandatory vs optional

- **Mandatory for Stage 2 entry (faculty validation requirement):** complete
  backend validation coverage (DTO → service → DB); direct-API negative tests
  for in-scope endpoints; invalid phone formats rejected with HTTP 400 at DTO
  and service; F-02; VAL-01; V3-09; no regression in existing suites after
  corrective changes; S2-01 + S2-02 + S2-09.
- **Optional:** refactoring (S2-05, S2-06, S2-07, S2-08); performance cleanup;
  DB backstops requiring migration + owner approval (S2-03 DB part, S2-04 DB
  part); no speculative rewrites.

### 4.4 Acceptance criteria sketch for Stage 2 (combined)

- Invalid phone formats rejected with 400 at DTO layer and service layer.
- Direct-API negative tests cover required/null/blank/enum/range/date/format
  cases for in-scope endpoints + query parameters.
- Invalid phone numbers including alphabetic content rejected; normalization
  per approved rules; consistent field-level errors.
- Latitude/longitude pair rules (if in scope) enforced; range checks retained.
- Conversation invariants have persistence-level or service-level guarantees
  sufficient for V3 features.
- No regression in existing suites after corrective changes.
- Historical Flyway migrations unchanged; `flyway_schema_history` intact;
  Hibernate validate; full PostgreSQL backend + frontend regression.
- No new V3 functionality; no Stage 3+; no security weakening; no tests
  weakened to pass; no secrets in docs/logs.

### 4.5 Explicitly deferred (not Stage 2)

- **F-01** Google Sign-In identity-link storage + OAuth2/OIDC + account
  linking → approved **Stage 3**; not a V2 defect; not Stage 2.
- Email delivery (Stage 3); activation/recovery provider (`V3-03`, `SEC-03`).
- Map/location work + Stage 4 maps; F-03 DB pairing may cross-check at Stage
  4; no PostGIS.
- **F-05** retention + F-10 admin audit-history endpoint + audit retention →
  owner-approved later stages (`V3-05`, `V3-06`, `V3-15`, roadmap Stage 9).
- New features (Stage 5); frontend redesign (Stages 6–8); production
  deployment (Stage 10).
- Google Sign-In, email, maps, comparison, recently viewed, visit scheduling,
  EMI, sharing, public agent profiles, recommendations, moderation and gallery
  remain outside Stage 2.

### Stage 3.1 update for F-01

Stage 3.1 V23 identity storage, optional Google OIDC and explicit buyer linking passed real provider verification and were approved and closed by the owner. Stage 3.2 implements email-based password establishment for active Google-only buyers using their verified local address. See the [V3 roadmap](V3_ROADMAP_AND_SCOPE.md#7-progress) and the [deployment configuration](../DEPLOYMENT_GUIDE.md#v3-stage-32-transactional-email).

## 5. Duplicate-consolidation note

Findings are recorded once with stable IDs; cross-references list duplicates
rather than restating them: F-02 ⇄ VAL-01/VAL-02 ⇄ V3-09 ⇄ FR-VAL-001;
F-03 ⇄ DB-01 ⇄ VAL-03; F-04 ⇄ BE-06 ⇄ DB-03; F-05 ⇄ DB-04 ⇄ V3-05/V3-06/
V3-15; F-06 ⇄ BE-01; F-07 ⇄ BE-03 ⇄ SEC-01; F-08 ⇄ BE-02; F-09 ⇄ BE-09;
F-01 ⇄ DB-02 ⇄ SEC-02 ⇄ V3-08; F-10 ⇄ V3-06 ⇄ FR-AUDIT-004.

---

*Consolidated codebase audit (evidence): [V3_CODEBASE_AUDIT.md](V3_CODEBASE_AUDIT.md).*
*API inventory + validation: [V3_API_VALIDATION_INVENTORY.md](V3_API_VALIDATION_INVENTORY.md).*
*Approved V3 requirements/roadmap: [V3_ROADMAP_AND_SCOPE.md](V3_ROADMAP_AND_SCOPE.md) + [V2 carryovers and V3 obligations](V3_ROADMAP_AND_SCOPE.md#8-deferred-v2-items-and-v3-verification-obligations).*
*Stage 1 completion and verification records are delivered for owner review
under `docs/validation/` (execution-report policy; not committed); this
register remains the authoritative findings and Stage 2 scope proposal.*

## Stage 5.1 disposition of transferred findings

F-10 and V3-06's read-access obligation are implemented through the paginated read-only `GET /api/v1/admin/audit-history` API and the administrator Audit History page. The administrative projection uses established owner boundaries for privileged account records and security events. F-05 audit retention remains a separate operational obligation. The Stage 4 V25 coordinate preflight guidance is corrected in the database and deployment documents. Stage 5.1 verification and outstanding findings are recorded in `docs/validation/stage-5.1-report.md`.

## Stage 5.2 verification findings

The owner approved and closed Stage 5.2 following local verification. Browser acceptance identified overlapping click targets around recent-history removal. The layout fix passed the extended Edge suite. Property sharing supplies browser-rendered metadata. Crawlers that skip JavaScript receive generic metadata from the static document.

## Stage 5.3 closure findings

Demo and Full previously seeded pending, under-review and dismissed reports. The seeder now adds a stable resolved report fixture and preserves the existing reports on reruns. The consolidated verification and redesign handoff are recorded in `docs/validation/stage-5-report.md`. Stage 9.1 ran the curated `Stage 5.1 business workflows` and `Stage 5.2 ranked related properties` Newman folders with local disposable fixtures and verified local security/CSP/CORS/rate-limit behavior; the remaining Newman collection folders are explicitly deferred to Stage 9.2 with prepared role, fixture and provider states; hosted release security and external-provider verification remain assigned to later Stage 9/10 obligations.

## Stages 6–8 A-IV disposition

A-IV corrected the inverted radius token, aligned shared foundation contrast and feedback roles, consolidated four shimmer animations, and provided shared typography, layout and icon utilities. The inventory findings for shell overrides, pagination, dialogs, page-level colours and map CSS carry forward to global component and page redesign. Stage 9 retains application-wide accessibility and cross-browser verification. See the [decision record](V3_DECISION_RECORD.md#5-verdant-atelier-frontend-foundation) and the local verification report at `docs/validation/v3-redesign-a-iv-report.md`. The owner approved and closed Section A.

## Stages 6–8 B.1 disposition

B.1 resolves public navigation and footer drift through the shared templates and the auth-aware public navigation enhancement. Existing workspace navigation remains assigned to B.2. Large text exposed pre-existing About content grid overflow at narrow widths. That grid belongs to the About page redesign. See the [decision record](V3_DECISION_RECORD.md#b1-public-navigation-and-footer) and the local `docs/validation/v3-redesign-b-1-report.md` for evidence. The owner approved and closed B.1.

## Stages 6–8 B.2–B.5 disposition

The remaining shared component work consolidates the workspace shell across roles, applies the property card and existing favorite service to their current consumers, and standardizes table, pagination, dialog and feedback presentation. The B.1 footer remains as approved for this assignment. Visual refinement is deferred to the public-page redesign at the owner's direction. Application-wide accessibility and real backend integration remain release verification obligations. See the [V3 decision record](V3_DECISION_RECORD.md#b2b5-workspace-and-global-components) and local `docs/validation/v3-redesign-b-2-to-b-5-report.md`. The C.1 assignment subsequently confirmed owner approval and closure of consolidated Section B.


## Stages 6–8 C.1 disposition

The homepage now integrates public navigation into four architectural scenes and groups search, live listings and eligible personal collections above the editorial sections. Browser refinement addressed an enlarged-text overflow, the open mobile toggle and light text over bright hero photographs. The frontend suite passed 117 tests. Local Spring Boot and demo PostgreSQL served ten live results, and separate fixture runs exercised conditional, failure, identity and interaction states. The owner formally approved and closed C.1 when assigning C.2. C.2-R1 corrected search-panel alignment, sizing and responsive grouping; C.2-R2 added container-aware map-mode card columns and sticky map positioning. Final frontend regression passed 123/123, the offline package passed with tests skipped, and packaged assets matched checkout hashes. Responsive fixture measurements include 320px and 200% text with no overflow. C.2 was formally approved and closed by the owner on 14 December 2026. The later consolidated C.1–C.3 correction verified that the initially attempted `estatevista` database was not the seeded demo database; it left that database untouched and used the pre-existing `estatevista_demo`, whose V1–V28 Flyway history validates. Real property API rows were served from the production JAR. The correction fixed pointer-induced hero pause, the 1280px map-mode card collapse and unbounded detail gallery height. Full regression, live database/API, packaged-resource comparisons, screenshots and exact external-network blockers are recorded in ignored `docs/validation/v3-redesign-c-correction/report.md`. The owner formally approved and closed C.3 when assigning C.4/C.5 on 14 December 2026. C.4 Property Comparison and C.5 Public Agent Profile are implemented and await owner review; neither is formally approved or closed. Live comparison and agent data came from the existing `estatevista_demo` catalog. Targeted refinement softened the matrix and replaced the shared feedback strip with a count-based tray across public consumers. Browser fixtures covered exceptional selection states; Cloudinary blocks live portrait/property imagery, and fallback presentation was verified. The 135-test run, package hashes and browser evidence are in ignored `docs/validation/v3-redesign-c-4-to-c-5-refinement/report.md`. About visual review occurred under C.6-C.7; C.7 Contact is refined and verified but awaits owner review, while C.8 footer remains pending.

## Stages 6-8 Section C closure and Section D disposition

The owner formally approved and closed C.4 Property Comparison and C.5 Public Agent Profile on 14 December 2026 when assigning the consolidated C.6-C.7 redesign. The owner formally approved and closed C.6 About and C.7 Contact on 14 December 2026 when assigning C.8. About has a typographic hero, refined story photography, compact forest principles, two scroll narratives, a disclosed illustrative collage and no closing CTA. Contact retains its backend form contract, compact pathways and refined FAQ. C.8 implements the shared brand-led footer while preserving role-aware account links and compact authentication/error variants. The final C.8 refinement restores bronze Vista in the dark wordmark and sets compact authentication/error footers on Linen. The owner formally approved and closed C.8 and Section C on 15 December 2026; final Section C checkpoint is `c8dac27c4a97f7bef3785f9f34f1255cd7a75364`. Its final focused frontend suite passed 142 tests and production packaging copied 187 frontend files. Consolidated C-L05 (cross-page footer consistency), C-L06 (Section C final regression), and C-L07 (record C.6-C.7 closure) are resolved.

Remaining release verification obligations: C-L01 live Contact backend/email-provider acceptance was not exercised; C-L02 historical full backend 832/832 baseline was not rerun because backend source is unchanged; C-L03 native browser 200% zoom/physical-device verification remains open; C-L04 Cloudinary and external MapLibre/OpenFreeMap access remain environment-dependent. Section D browser flows used isolated local API fixtures, so live Google OAuth, real authentication/session persistence, recovery/activation delivery, invitation tokens and Brevo delivery were not exercised. Application-wide WCAG 2.2 AA and hosted integration checks remain open. C.4-C.5 package inventory reports reconcile to 183 allowlisted files plus 40 ZIP directory entries (223 total archive entries) at the historical checkpoint and 185 copied frontend files in the C.6-C.7 package; two frontend runtime files explain the file-count difference. The C.4-C.5 archive was not preserved, so this is a reconstruction from its source commit and current Maven resource allowlist, not a direct archive recount. C.8 consolidated evidence is in ignored `docs/validation/v3-redesign-c-8/report.md`; the final focused refinement evidence and screenshots are in ignored `docs/validation/v3-c-8-refinement/report.md`.

Section D starts on branch `v3-stage-6-8-frontend-redesign` at the closed C.8 checkpoint `c8dac27c4a97f7bef3785f9f34f1255cd7a75364`; the pre-existing untracked `debug.log` was excluded. D.1-D.4 use one shared authentication stylesheet and shell, existing page routes and controllers, the local Studio Court photo and a local Google brand mark. Login, registration, account email (recovery request and buyer activation resend) and activation (buyer, invitation, recovery/password establishment and managed-account setup) retain their API, token, role, CSRF, OAuth and redirect contracts. Browser fixtures exercised field errors, password visibility, login failure and rate limiting, privacy-preserving email responses, recovery/invitation/activation states, keyboard focus, reduced motion and responsive layouts. Full frontend regression passes 149/149. The final Section D execution report and screenshots are retained in ignored `docs/validation/v3-redesign-d/`. D.1-D.4 were formally approved and closed by the owner on 16 December 2026 when assigning E.1-E.5; stages 9 and 10 remain not started.

Final frontend regression passed 137/137. Packaged Chromium checks covered desktop, tablet, narrow mobile and landscape, including forward/reverse chapter selection, keyboard interaction, FAQ, hover, reduced motion and 200% root-font enlargement emulation; no horizontal overflow or broken local images were observed. Contact success/failure fixtures intercepted the form POST in-browser and did not reach the email provider. Offline production packaging succeeded; the new JAR's seven relevant page/controller resources match source hashes, frontend tests are excluded, same-origin health is UP and Flyway validates V1-V28 on the pre-existing `estatevista_demo` database. Actual Contact backend acceptance/provider delivery was not tested. Detailed current evidence is retained in ignored `docs/validation/v3-redesign-c-6-to-c-7-refinement/`; first-pass evidence remains at `docs/validation/v3-redesign-c-6-to-c-7/`.

## Stages 6-8 Section D closure and E.1-E.5 disposition

The owner formally approved and closed Section D when assigning E.1-E.5 and explicitly approved and closed E.1-E.5 when assigning E-II. The login, registration, account-email and activation corrections remain in the shared auth shell; D's final frontend baseline was 149/149. E.1-E.5 provide Buyer-scoped presentation for Overview, Favorites, Inquiries, Visits and Reports while preserving existing authorization and API contracts. Their complete frontend regression passed 152/152 and fixture browser coverage included 200% text enlargement without horizontal overflow. E-I evidence remains in ignored `docs/validation/v3-redesign-e-i/`.

E.6-E.7 redesign the Buyer conversation collection and active thread from the committed E-I checkpoint `4be9ba4864adfd459b2d6a0c29a8c3cbd7e4463a`. Shared workspace messaging selectors now support both Buyer and Agent while retaining the Buyer appearance. Existing role-scoped REST, cursor paging, message scroll behavior, STOMP user queues, explicit retry and privacy boundaries remain intact. Browser fixture checks passed for desktop through 320px, short landscape and 200% root-font enlargement, list empty/failure/retry, session expiry, message acknowledgment/failure/retry, duplicate realtime events, older-history scroll preservation, mobile return navigation, reduced motion and Agent-scope compatibility. Frontend regression passed 154/154. Browser writes and realtime delivery were controlled fixture simulations, not live backend integration; no DB or real account was used. Visual evidence and machine-readable results are in ignored `docs/validation/v3-redesign-e-ii/`. The owner formally approved and closed Section E on 17 December 2026 at the Section F assignment.

Section F implements F.1-F.9 across the existing Agent overview, properties, property edit, images, inquiries, visits, professional profile, conversation collection and message thread. Styling adopts the approved light Buyer workspace shell and form/table/workflow presentation while preserving role-specific behavior. The Agent dashboard uses existing assigned-property and inquiry metrics and visit totals from API pagination metadata; no unsupported commercial metrics are fabricated. Profile grouping retains all existing controls and the same PUT request. Agent messaging reuses the E-II Buyer/Agent presentation hooks; APIs, subscriptions, role restrictions, paging, and retry remain in the current controllers. The owner approved the final Section F property-table refinement and formally approved and closed Section F at the Section G assignment. The final checkpoint is `c880bcd3690c79e144b34800758fb7ddb8be26a7`, implementation commit `642c99d`, documentation commit `c880bcd`, and frontend baseline 162/162. Earlier F browser evidence and limitations remain in ignored `docs/validation/v3-redesign-f-report.md` and `docs/validation/v3-redesign-f/`.

The focused My Properties refinement started at `6fac66aca03206851bb0bcbb7a1f41a88292fc57` and refined only the Agent property list. It consolidates the table to Property, Location, Price, Status and Actions and adds the reusable body-portaled action-menu component later adopted by Admin. Desktop layout fits at 1280px and wider in the fixture, 1024px retains focusable horizontal scrolling, mobile uses compact records, and 200% text enlargement at 390px has no page overflow. Four new frontend tests raised the full suite from 158 to 162 passing. Menu calls and status writes were controlled browser fixtures, not persisted backend operations. Screenshots and machine-readable checks are in ignored `docs/validation/v3-redesign-f-property-table/`.

Section G redesigns G.1-G.11 across all eleven existing Administrator routes. It adopts the approved light workspace shell, shared compact five-column property table and action menu, grouped create/edit forms, existing image gallery, assignment interface, inquiry/report/visit workflows, read-only audit history and a semantic responsive account table. The overview derives counts only from the existing dashboard response and API `meta.totalElements`; property summaries do not provide primary-Agent identity, so assignment identity remains in the existing detail dialog. Owner-only access and account safeguards remain unchanged. The deferred property Edit hover issue is fixed consistently for Admin and Agent. The full frontend regression passed 167/167. Chromium fixture browser verification captured all eleven Admin pages at 1440px and 390px, measured 320, 390, 768, 991, 992, 1440 and 1920px (no document overflow), and covered 200% root-font enlargement, short mobile height, property action-menu focus/permissions, role denial, residential/commercial fields, assignment context, audit expansion, report moderation, inquiry status and image alt-text save. Four fixture PATCH requests returned 200; these are not live persistence tests. The fixture supplied a synthetic OpenFreeMap style, stubbed notification WebSocket and synthetic API data. No browser page/console errors, failed requests, CSP violations reported by the browser, failed assets or HTTP errors occurred. Full report and screenshots are in ignored `docs/validation/v3-redesign-g-report.md` and `docs/validation/v3-redesign-g/`. No backend, database, API, security, dependency or package was changed. The owner formally approved and closed Section G when assigning Section H. Section H and I are subsequently recorded below; Stage 9.1 verification is complete and its executed results were accepted, with formal approval pending, while Stage 9.2, Stage 9.3 and Stage 10 remain unstarted. All recorded backend, persistence, Cloudinary, real OpenFreeMap, WebSocket, OAuth/email, hosted production, cross-browser/device, native zoom and application-wide accessibility obligations remain open.

### Section H shared pages

The owner approved Section H and closed its development scope when assigning I. H.1-H.3 reuse the shared authenticated workspace shell and notification modules and present a restrained branded 404. The initials avatar uses only current account name fields; existing profile fields, Google/password actions, permission checks, notification paging/read actions, safe destination resolution, refresh signaling and server APIs were preserved. Exact commits: implementation `a77d148d26a5f7248fd2f2c54d7cb015f7433eb5`; documentation `fe78445d07525822d6bbb34e30342ffda9c6e70b`.

Section I completed the remaining frontend fixture checks for Profile role presentation, validation, controlled update success/failure, Notifications populated/read/unread/mark-all/pagination/empty/retry/refresh reconciliation, unread-counter synchronization, mobile drawer focus restoration, safe role-specific destinations, 200% root text, and 404 navigation/CSP. These are isolated browser fixtures, not real account persistence, event delivery or Spring Boot status checks. The static same-origin fixture configured its API explicitly on its own origin; no production CSP was weakened. The browser also loaded all 41 existing product HTML routes with identifiers where required and recorded 41/41 HTTP 200 responses. Package and final regression evidence are in ignored `docs/validation/v3-stage-6-8-final-report.md`.

Section I found no confirmed obsolete CSS/JavaScript rules or assets safe to remove and no genuine visual defect requiring a source correction. Development-only HTML remains excluded. Full backend regression, real cross-role persistence, WebSocket/notification delivery, Cloudinary, OpenFreeMap, OAuth/email providers, actual Spring Boot 404 status, hosted deployment, cross-browser/device/native zoom, and application-wide accessibility/performance/security work remain in the existing Stage 9-10 register. Sections A-H are approved/closed; Section I and the consolidated Stages 6-8 programme await final owner acceptance.

### Stage 9.1 verification record

On 18 December 2026, Stage 9.1 executed the complete 832-test backend and 169-test frontend regressions, JaCoCo reporting, Flyway V1-V28 checksum verification, disposable database integrity checks, Demo/Full seeder dry-run/apply/rerun and safety-refusal checks, the 151-check direct HTTP suite, two curated Newman folders, and packaged-runtime security, CORS, rate-limit, static-delivery and health checks. All executed checks passed; no application source, test, migration or dependency was changed. No confirmed product defect was found in the executed scope. Limitations remain: image seeding and publication were disabled without Cloudinary/licensed images; Brevo and Google providers were disabled; hosted/production-profile, TLS/WSS, multi-instance, external map, real WebSocket delivery, full browser/device/assistive-technology, performance and full-collection Newman checks were not executed. These obligations remain deferred with their existing owners. The local consolidated report is `docs/validation/v3-stage-9/stage-9.1-report.md`; the owner approved and closed Stage 9.1. Dependency review queried 118 exact resolved/vendored component versions through OSV with no exact-version advisory matches; tooling and frontend-manifest limitations prevent an absolute zero-vulnerability claim. Package exclusions and secret review found no packaged `.env`/credential file, frontend tests, dev HTML, preview/fixture scripts, validation artifacts or temporary DB configuration, and no secret-like literal in representative logs. Temporary application and database resources were removed; `estatevista_demo` was untouched. The accepted API evidence remains the 151-check direct HTTP verifier plus the two curated Newman folders. This entry records the Stage 9.1 checkpoint; subsequent Stage 9.2/9.3 results and formal Stage 9 closure are recorded in the Stage 9.3 execution finding below.
On 18 December 2026, Stage 9.1 executed the complete 832-test backend and 169-test frontend regressions, JaCoCo reporting, Flyway V1-V28 checksum verification, disposable database integrity checks, Demo/Full seeder dry-run/apply/rerun and safety-refusal checks, the 151-check direct HTTP suite, two curated Newman folders, and packaged-runtime security, CORS, rate-limit, static-delivery and health checks. All executed checks passed; no application source, test, migration or dependency was changed. No confirmed product defect was found in the executed scope. Limitations remain: image seeding and publication were disabled without Cloudinary/licensed images; Brevo and Google providers were disabled; hosted/production-profile, TLS/WSS, multi-instance, external map, real WebSocket delivery, full browser/device/assistive-technology, performance and full-collection Newman checks were not executed. These obligations remain deferred with their existing owners. The local consolidated report is `docs/validation/v3-stage-9/stage-9.1-report.md`; the owner approved and closed Stage 9.1. Dependency review queried 118 exact resolved/vendored component versions through OSV with no exact-version advisory matches; tooling and frontend-manifest limitations prevent an absolute zero-vulnerability claim. Package exclusions and secret review found no packaged `.env`/credential file, frontend tests, dev HTML, preview/fixture scripts, validation artifacts or temporary DB configuration, and no secret-like literal in representative logs. Temporary application and database resources were removed; `estatevista_demo` was untouched. The accepted API evidence remains the 151-check direct HTTP verifier plus the two curated Newman folders. This entry records the Stage 9.1 checkpoint; subsequent Stage 9.2/9.3 results and formal Stage 9 closure are recorded in the Stage 9.3 execution finding below.

### Stage 9.2 owner closure

The owner formally approved and closed Stage 9.2 on 19 December 2026 and authorized Stage 9.3. Its consolidated execution report is `docs/validation/v3-stage-9/stage-9.2-report.md`. The initial Stage 9.2 report marked Buyer authentication with the recovered password and the newly assigned Agent's authenticated management view as owner actions. The owner subsequently confirmed both successful browser checks on 19 December 2026; the Stage 9.2 report records this follow-up. No passwords, tokens or personal values were requested or recorded. Stage 9.2's accepted 832/832 backend baseline, 169/169 frontend baseline, 40/40 Validation matrix, owner-confirmed Contact/Brevo, Google, map and lifecycle evidence, and distinct reassignment results remain preserved.


### Stage 9.3 execution findings (19 December 2026)

The owner formally approved and closed Stage 9.3 and overall Stage 9 on 19 December 2026. Targeted corrections stabilized workspace geometry/loading and addressed accessible names, list semantics, decorative icon semantics, Buyer target sizing/contrast, 404 numeral contrast, duplicate map attribution, and profile/catalogue/detail loading. Frontend regression: 180/180; accepted unchanged-backend regression: 832/832 with 88.40% line and 70.54% branch coverage; combined 1012/1012. Chrome/Edge covered 34 shared-role routes and all seven authenticated Buyer routes passed on the exact final JAR, giving the accepted 41/41 product route baseline. Newman: 10/10 folders; Validation matrix: 40/40; packaged frontend parity: 189/189. Owner explicitly accepted F9.3-06 (Property Details TBT 834ms) and F9.3-07 (proposed Lighthouse score misses), incomplete exhaustive human walkthrough, unavailable Firefox/Safari and physical-device verification, incomplete comprehensive human accessibility assessment, and unexecuted controlled load/scalability testing. These remain limitations, not passed checks. Hosted performance remains in Stage 10. Cleanup removed 270 exact manifest-matched synthetic Cloudinary assets and the isolated database; both app runtimes and the owned PostgreSQL server were stopped. Automatic approval review blocked deletion of the stopped cluster directory, 27 synthetic source images and disposable DPAPI credential file; those remain locally. `estatevista_demo`, owner credentials and unrelated assets were untouched. Final report/evidence: ignored `docs/validation/v3-stage-9/stage-9-final-report.md` and `stage-9.3/`. Stage 10 was unstarted at that checkpoint.

## Stage 10 predeployment findings

The local candidate preserves the accepted [Stage 9 disposition](V3_ROADMAP_AND_SCOPE.md#7-progress) and earlier cleanup restrictions. Batch A fixtures validated the fixed 100-property plan and repeat safety. Batch B verified disposable dump and restore. See [final local checks](../TESTING_STRATEGY.md#stage-10-release-candidate) and [hosted gates](../DEPLOYMENT_GUIDE.md#hosted-production-security-acceptance).

| Finding | Disposition |
|---|---|
| 512 MB Docker service | Pending Linux build, non-root startup, native WebP, peak memory and upload checks. Windows heap sizing is only local evidence. |
| Idle cost | Five-second outbox polling while awake can keep Neon active. Confirm actual usage, remaining transfer and compute budget. Maintain scheduled controls. |
| Deployment overlap | Mandatory hosted gate for V3-02. Render may run old and new instances concurrently. Verify cessation of protected traffic and socket delivery on the previous JVM before replacement. |
| Hosted behavior | Verify Neon TLS, proxy trust, authentication, email, media ownership, maps, WSS, startup, persistence, backup, rollback and Lighthouse. Stage 9 deferrals remain in force. |

No hosted acceptance or release decision is recorded by this handoff.
