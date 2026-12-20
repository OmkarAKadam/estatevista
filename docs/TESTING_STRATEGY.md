# EstateVista Testing Strategy

## Stage 10 release candidate

Start with the [full regression commands](../README.md#verification). Use a fresh disposable cluster with separate empty catalogues for Maven, the [direct HTTP verifier](#44-reusable-direct-http-verification) and the production-profile smoke test. Confirm the cluster sentinel and PostgreSQL data directory before use. Preserve the exact executable JAR and hash from clean verification before another build. Count Surefire XML suites and tests and read JaCoCo's top-level counters.

Compare packaged pages, assets, vendor files, production configuration and SQL byte for byte with the checkout. Use the same JAR on loopback with external providers off, explicit origins and the production profile. Check probes, pages, catalogue, CSRF bootstrap, cookie attributes, response headers and denial of unauthenticated access. Compare all database migration checksums with independently computed values. Restart against that schema and verify no pending migrations or automatic demo accounts, properties or images.

Keep the [showcase procedure](DEPLOYMENT_GUIDE.md#safe-full-100-property-initialization) separate. The automated tests substitute media storage and hosted connection metadata. They exercise target refusal, dry run, a 100-property Full apply, 270 image IDs, demonstration interactions, failure cleanup and repeat execution on disposable PostgreSQL.

The first Batch C run exposed a test isolation error. The showcase guard correctly refused the shared schema after other suites committed accounts. The Full integration test now migrates a unique schema, selects it only for the test transaction and removes it after rollback. It also adds an unrelated user after the successful retry to verify refusal. The production guard is unchanged.

The clean PostgreSQL 18.3 rerun on 20 December 2026 passed 837 tests in 98 suites with zero failures, errors or skips. JaCoCo covered 9,619 of 10,882 lines (88.39%) and 3,625 of 5,140 branches (70.53%). All 180 frontend tests and 151 direct HTTP checks passed. The production JAR served 189 matching static files including 41 HTML pages. Fresh migration and restart matched all 28 checksums and created no demo data.

Windows JDK 23 startup took 22.583 seconds, then 22.584 seconds on restart. Peak working sets were 455.55 and 463.17 MiB with a 512 MiB JVM sizing input and a 40% heap target. Docker was unavailable. No OS memory limit was enforced. Local evidence is in `docs/validation/v3-stage-10/batch-c-report.md` and `docs/validation/v3-stage-10/stage-10-predeployment-report.md`.

Use the [hosted checklist](DEPLOYMENT_GUIDE.md#8-hosted-acceptance-checklist) for Linux Docker capacity, native WebP, actual ingress, database TLS, providers, one serving JVM, performance and recovery. Keep earlier owner-confirmed Stage 9 provider results distinct from hosted evidence.

Stage 3.2 uses a loopback HTTP server for the Brevo contract and email lifecycle tests. The full disposable-cluster suite covers V24, controlled acceptance and rejection, purpose and replay guards, database concurrency, password and session behavior, and Contact validation. Keep live Brevo and Google credentials out of regression processes. The packaged direct verifier runs with both providers disabled. Record live acceptance and inbox receipt independently in the ignored Stage 3 execution report.

The Stage 3.2 clean regression passed 805 backend tests and 84 frontend tests. JaCoCo reported 87.99% line coverage and 69.48% branch coverage. The packaged direct verifier passed 71 checks. The detailed database, seeder, Chromium and live provider evidence is recorded in `docs/validation/v3/stage-3/stage-3-completion-report.md`.

V3 Stage 3.1 adds full PostgreSQL-backed Google-on and Google-off application checks and a misconfigured-startup case. The HTTP integration suite uses a local issuer with signed ID tokens and a controlled authorization-code exchange. It exercises Spring Security's OIDC checks and the real JDBC session, identity and audit paths. It also covers link expiry, cross-session and cross-account rejection, replay, session and CSRF rotation, rate limiting, and role and status enforcement. PostgreSQL tests cover registration and linking races, a populated V22-to-V23 upgrade and V23 constraints. The Node regression covers feature visibility and link start, retry and redirect handling. Live Google verification is tracked separately in the local Stage 3.1 report.

Use the disposable PostgreSQL cluster for full backend verification and Node for the frontend. The original V3 Stage 1 backend run had one failure. The clean-cluster rerun passed all 733, with 87.57% line and 69.39% branch coverage, and frontend regression passed all 80 tests. See the [Stage 1 disposition](v3/V3_ROADMAP_AND_SCOPE.md#stage-1-disposition) and [V2 release record](../ESTATEVISTA_V2_FINAL_RELEASE_REPORT.md) for the distinct verification records.

## 1. Principles

1. **Test real behaviour, not mocks of it.** Security, CORS, Actuator, Flyway,
   Hibernate validation, and persistence behavior are exercised through real
   Spring contexts and a real PostgreSQL server wherever practical.
2. **Never substitute H2 for PostgreSQL.** Database-specific types, constraints,
   indexes, and Flyway behavior must be verified on the production database
   engine family.
3. **Do not inflate or silently skip.** PostgreSQL tests are enabled only when an
   isolated test database is supplied. A database-free run reports the skipped
   tests as skipped; it is never reported as persistence coverage.
4. **Test the contract, not the implementation.** Error envelopes, status codes,
   configuration properties, security decisions, and schema constraints are the
   observable contracts.
5. **Coverage is evidence, not a score.** JaCoCo reports what executed. A
   percentage does not prove correctness, and no arbitrary threshold is used.
6. **Fixed migrations stay fixed.** Tests may read `V1`–`V14`; they must not
   modify, renumber, or clean them.

---

## 2. Test layers

| Layer | Purpose | Database | Examples |
|---|---|---|---|
| Unit | Pure model, mapping, and helper contracts | No | `ErrorCodeTest`, `ApiErrorResponseTest`, `AllowedOriginsTest`, composite-ID tests |
| Web slice | HTTP contract with the real security/CORS/error chain, no database context | No | `SecurityFilterChainTest`, `ApiErrorControllerTest`, `GlobalExceptionHandlerTest`, `CorsConfigTest` |
| Configuration | Parse and assert shared/production YAML contracts | No | `ApplicationConfigurationTest` |
| Full context | Complete application with Flyway, Hibernate validation, Spring Session, security, Actuator | Real PostgreSQL | `ApplicationIntegrationTest` |
| Persistence | Schema, metadata, repository wiring, mappings, and database constraints | Real PostgreSQL | `BusinessSchemaIntegrationTest` |

The suite intentionally mixes unit and integration layers: fast tests protect
contracts that do not need a database, while a smaller set of higher-value tests
proves that the real stack works together.

---

## 3. Test inventory

Backend tests live under [backend/src/test](../backend/src/test). Coverage includes API errors and authorization, account and session lifecycle, property and image management, favorites, inquiries, conversation persistence and WebSocket security, dashboards, notifications, database migrations and seeding. The [frontend tests](../frontend/tests) cover feature and session lifecycle behavior.

## 4. Database strategy

### 4.1 Local and developer runs

`backend/scripts/postgres-test-cluster.ps1` provisions a disposable PostgreSQL
cluster. The installed PostgreSQL service on `5432` is never touched, no
pre-existing cluster is adopted, and no test-named database is reset/truncated.

- `start/stop/status`: explicitly created cluster, default `backend/.test-postgres`
  (Git-ignored); `-ClusterDir`, `-Database`, `-Port`, `-PostgresBin`, and
  `-MavenCommand` are supported. Defaults are port `55433`, `estatevista_test`,
  localhost `trust`, not development or production data. A cluster directory
  must contain this script's disposable ownership sentinel; actual
  `current_database()` and `current_setting('data_directory')` are checked;
  database names are restricted to `estatevista_test` / `estatevista_test_*`;
  protected names are refused. Stop checks ownership before shutdown.
- `verify`: **fresh per-run** data directory under
  `backend/.test-postgres-verify/run-<id>`; cluster-specific data and log paths;
  a fresh `estatevista_test` database; empty `public` schema check; `TEST_DB_URL`,
  `TEST_DB_USERNAME`, `TEST_DB_PASSWORD`; `mvn -B clean verify
  -Dspring.test.context.cache.maxSize=8`. An atomic `.verify.lock` rejects
  overlapping verification runs; stale locks whose PID no longer exists are
  reclaimed. An explicitly supplied verify cluster directory must not already
  exist. Unique runs plus rejection of conflicting runs prevent shared
  connection/log interference. The per-test-context Hikari pool maximum is 5 in
  `application-test`, cache maximum 8, matching disposable `max_connections=50`.
- Owned clusters are stopped in `finally`; only clusters created/started through
  this script are stopped. Failed runs retain cluster data, PostgreSQL logs,
  diagnostic directory and Maven `target/surefire-reports`, `target/site/jacoco`
  evidence; no failed run is counted as passed. Successful runs stop PostgreSQL
  but leave per-run disposable diagnostic data for inspection; cleanup requires
  explicit verified removal. No reset/delete operation exists in this workflow.
- Windows PostgreSQL `initdb` runs as Administrator are rejected because
  PostgreSQL itself refuses elevated initialization. Run verification as a
  non-administrator; existing non-admin environments need no platform-specific
  database reset. PostgreSQL tool names do not hard-code `.exe`; Windows
  `C:\\Program Files\\PostgreSQL` discovery is only a fallback on Windows.
- Cross-platform PowerShell is used. `mvn`, Java/PostgreSQL paths come from
  PATH or explicit parameters; generated cluster/log/lock paths are unique per
  run. Required prerequisites: PostgreSQL 18+ server binaries, Java 21+,
  Maven 3.9+, PowerShell 5.1+ or PowerShell Core, repository checkout, and a
  non-elevated user for new cluster initialization. No Docker is required.
- Failed earlier Maven test contexts caused by contaminated shared state,
  overlapping suites, shared sibling logs, connection exhaustion, and manual
  cleanup are addressed by this workflow; do not run a second overlapping suite.

Manual execution against an explicitly owned empty disposable cluster is
supported by setting `TEST_DB_URL`, `TEST_DB_USERNAME`, `TEST_DB_PASSWORD`
and running `mvn -B clean verify`. Never point tests at development/production.
See [development setup](DEVELOPMENT_SETUP.md).

### 4.4 Reusable direct HTTP verification

Tracked reusable client: `backend/scripts/verify-http.py`. It preserves all 49
Stage 2.1 cases (required fields, invalid phone/numeric/format/UUID/property,
malformed JSON, unknown fields, authorization, lifecycle, valid controls,
CSRF/session, recipient read-state checks where present) and can extend it;
Stage 2.2 behavior has JUnit and Postman coverage. It uses generated disposable
accounts/fixtures and generated passwords; no real credentials, cookies,
session IDs, tokens, hardcoded `C:\` temporary paths, cluster names, ports, or
fixture-only database identity are required.

Prerequisites: Python 3, `psql`, Java 21+, built backend JAR, disposable owned
PostgreSQL cluster, empty disposable database; `mvn package -DskipTests` in
`backend`. **Do not run against development or production.** No data is reset,
truncated or deleted. Generated results/logs belong under ignored
`docs/validation`; set `ESTATEVISTA_VERIFICATION_DIR`.

```powershell
cd backend
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\postgres-test-cluster.ps1 `
    -Action start -ClusterDir .test-postgres-verify\http `
    -Database estatevista_test_http -Port 55433

mvn -q package -DskipTests

$env:ESTATEVISTA_DISPOSABLE = '1'
$env:ESTATEVISTA_TEST_DATABASE = 'estatevista_test_http'
$env:ESTATEVISTA_PG_HOST = 'localhost'
$env:ESTATEVISTA_PG_PORT = '55433'
$env:ESTATEVISTA_PG_USER = 'postgres'
$env:ESTATEVISTA_PG_PASSWORD = ''       # disposable local cluster only
$env:ESTATEVISTA_EXPECTED_DATA_DIRECTORY = (Resolve-Path .test-postgres-verify\http).Path
# Optional: ESTATEVISTA_PSQL, ESTATEVISTA_JAVA, ESTATEVISTA_JAR,
# ESTATEVISTA_APP_PORT, ESTATEVISTA_ORIGIN, ESTATEVISTA_BASE_URL,
# ESTATEVISTA_TEST_EMAIL_DOMAIN, ESTATEVISTA_VERIFICATION_DIR.
$env:ESTATEVISTA_LAUNCH_APP = '1'       # verifies empty schema; applies Flyway
python ..\backend\scripts\verify-http.py

powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\postgres-test-cluster.ps1 `
    -Action stop -ClusterDir .test-postgres-verify\http `
    -Database estatevista_test_http -Port 55433
```

Accuracy checks are `subprocess` PostgreSQL `current_database()`,
`current_setting('data_directory')`, sentinel ownership/magic,
`clusterDir`, optional `ESTATEVISTA_EXPECTED_DATA_DIRECTORY`, explicit
`ESTATEVISTA_DISPOSABLE=1`, allowed disposable name, actual empty schema,
requested vs actual identity. With `ESTATEVISTA_LAUNCH_APP=0`, verification
runs `run()` against `ESTATEVISTA_BASE_URL` and an already-running disposable
app; schema need not be empty then, but all other safety checks still apply.
Nonzero process exit codes reflect failed checks; results are written on normal
app shutdown in `http-results.txt`. Origin, base URL, CSRF/session configuration,
credentials and all secrets come from runtime environments, never committed
fixtures. Results must be distinguished from actual Postman execution.

### 4.5 Reusable Postman verification

Collection:
`backend/scripts/postman/EstateVista-Stage2-Validation.postman_collection.json`
(Postman Collection v2.1). It contains valid controls; required fields; invalid
phone, numeric, enum, nested, malformed JSON; unexpected fields; invalid UUIDs;
invalid property updates; unauthorized operations; invalid property/inquiry
lifecycle; notification recipient isolation; unread/filter/read/single/read-all
read-state; readAt first-write preservation; idempotent repeated reads/read-all;
recipient-owned vs foreign notifications. It does not contain committed
passwords, tokens, cookies, session IDs, real personal data, real base URLs or
fixture credentials. Postman's disposable session cookie jar holds cookies at
runtime only.

Invocation (Newman verified as a supported runner; installed ephemerally with
`npx --yes newman` when not on PATH):

```powershell
npx --yes newman run backend/scripts/postman/EstateVista-Stage2-Validation.postman_collection.json `
    -e .local-estatevista-postman.environment.json `
    --reporters cli,json `
    --reporter-json-export docs/validation/v3/stage-2/postman-results.json
```

The local environment file is **not committed**. It needs `baseUrl` (including
`/api/v1`), `origin`, `adminEmail`, `adminPassword`, `agentEmail`,
`agentPassword`, `buyerEmail`, `buyerPassword`, `otherBuyerEmail`,
`otherBuyerPassword`, `verificationEmail`, `verificationPassword`, `csrfToken`
(overwritten by session scripts), `propertyId`, `categoryId`, `subtypeId`,
`agentUserId`, `notificationId`, `otherNotificationId`, `conversationId`, and
`inquiryId`. Seed only disposable fixtures matching those IDs/recipient and
resource relationships; `notificationId` belongs to the logged-in notification
recipient, `otherNotificationId` belongs to another recipient, property is
appropriately assigned/owned, inquiry is assigned, conversation/control fixture
is appropriate. `origin` must match backend CORS allowed origins. `baseUrl` is
not claimed to be production. `Valid control - registration` uses generated
disposable verification identity.

Folder smoke test needs no business fixtures:
```powershell
npx --no-install newman run backend/scripts/postman/EstateVista-Stage2-Validation.postman_collection.json `
    --folder "Session controls" --reporters cli `
    --env-var "baseUrl=http://127.0.0.1:8080/api/v1" `
    --env-var "origin=http://localhost:5500"
```
Full collection requires seeded fixtures above. A generated collection or an
imported collection is not executed verification. Actual Newman execution
results are reported separately; when no supported runner/fixtures are
available, equivalent direct HTTP evidence is not mislabeled as Postman.

### 4.2 Why not Testcontainers

Testcontainers was evaluated and rejected for this environment because Docker is
not installed or available. It remains a reasonable future option; the test code
does not depend on the provisioning mechanism, only on `TEST_DB_URL`.

### 4.3 Test data isolation

- Integration tests use `@Transactional` and roll back.
- Flyway seeds roles and property categories; tests read them and do not mutate
  them.
- Every created row uses a random suffix to avoid collisions.
- The script's cluster is disposable and must never contain development or
  production data.

Do not point `TEST_DB_URL` at a development or production database.

---

## 5. Running the tests

### 5.1 Full verification (required for acceptance)

```powershell
cd backend
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\postgres-test-cluster.ps1 -Action verify
```

Expect `BUILD SUCCESS` and no skipped database tests. Review the current Surefire totals.

### 5.2 Database-free run

```powershell
cd backend
mvn clean verify
```

Without `TEST_DB_URL` this run skips the database-backed tests. Record it as a partial run.

### 5.3 Reports

- Surefire: `backend/target/surefire-reports/`
- JaCoCo HTML/CSV: `backend/target/site/jacoco/`

---

## 6. Coverage policy

JaCoCo 0.8.13 runs `prepare-agent` and `report` during `verify`. At the last
validation:

| Metric | Covered / Total | Percentage |
|---|---:|---:|
| Instructions | 1720 / 2454 | 70.09% |
| Branches | 83 / 110 | 75.45% |
| Lines | 517 / 784 | 65.94% |

There is **no enforced threshold**. Stage 2 has no approved coverage gate, and
an arbitrary threshold would create a false quality signal. Coverage is used to
find untested production classes, not to declare the backend correct.

Known low-coverage areas are mostly JPA entity accessors that are exercised only
through repository paths, and not every branch of the exception handler. New
behavior should add targeted tests rather than chase a global percentage.

---

## 7. Continuous integration

`.github/workflows/backend-verify.yml`:

- triggers on backend changes to `main` and `stage-2-backend-foundation`, on pull
  requests, and manually;
- runs on `ubuntu-latest` with Temurin Java 21;
- starts a `postgres:18` service container;
- runs `mvn -B clean verify` from `backend/` with `TEST_DB_*` pointing at the
  service;
- uploads Surefire and JaCoCo reports even on failure;
- has read-only repository permissions and a 20-minute timeout.

**Status: configured but not executed.** The branch has not been pushed, so CI
behavior is unverified. Do not claim a green pipeline until it runs.

---

## 8. What the tests do not cover

The current regression covers Java unit tests, MVC security, live PostgreSQL and selected transport/browser flows. Hosted Linux/Docker and provider media, production proxy and TLS/WSS, broader browser and device coverage, assistive technology, persisted BFCache and representative load remain V3 verification obligations. See the [V3 roadmap](v3/V3_ROADMAP_AND_SCOPE.md#8-deferred-v2-items-and-v3-verification-obligations).

## 9. Maintenance rules

1. Add or update tests with every behavior change; do not lower the suite by
   deleting assertions to make a build pass.
2. Keep PostgreSQL integration tests enabled in full verification; do not mark
   them `@Disabled` to get a green local build.
3. Never modify `V1`–`V14`. Add a new migration for schema changes and update
   the persistence tests.
4. Keep `ddl-auto: validate`; Hibernate must not own schema creation.
5. Keep production configuration fail-fast tests aligned with
   `application-prod.yml`.
6. If a coverage threshold is ever approved, add it together with a documented
   rationale and a baseline; do not add an arbitrary number.
7. When CI is first pushed, record the run URL and result in the next validation
   report.

## 10. Stage 6 approved acceptance matrix

The owner-approved architecture is recorded in the historical Stage 6 decision record.
The matrix below records the Stage 6 verification obligations and their scoped
Stage 6.7 disposition. It does not extend Stage 7–9 scope or claim deferred work
is complete.

| Decision | Required verification and Stage 6 disposition |
|---|---|
| 1 — Inquiry lifecycle | All statuses and transitions, invalid-transition `409`, idempotent same-status `200` with no audit/timestamp change, `resolved_at` rules, audit records without content, serialized concurrency, buyer read-only status, active AGENT/ADMIN authority, and no transcript access. |
| 2 — Duplicate inquiry | One active `NEW`/`IN_PROGRESS` inquiry per buyer/property; inactive statuses allow a new inquiry; duplicate active submission returns `409`; concurrent submissions cannot bypass the Stage 6.4 partial unique index; no merge/overwrite/delete. |
| 3 — Favorite mutations | `201` new, `200` existing published, `204` existing/nonexistent removal, `404` nonexistent/non-public add, principal-derived buyer, preserved unique constraint, safe concurrency, and no soft delete. |
| 4 — Favorite retention/privacy | Retention through non-public property states, generic unavailable placeholder with no unpublished fields, continued removal, republish restoration, and no automatic deletion. |
| 5 — Favorite API/state sync | Approved route set, 100-UUID comma-separated batch cap, duplicate de-duplication, nonexistent/non-public batch state as `isFavorite:false`, one batch request per collection, paginated favorites page, no public personalized flags, bounded queries without N+1, stale-response control, in-memory reset, and private `no-store` responses. |
| 6 — Assignment/deactivation | Immutable historical `assigned_agent_id`, current eligible active assignment on new inquiries, deactivation denial, reactivated-agent access, admin inactive-agent management, transactional rechecks, and retained history. |
| 7 — API contracts | Standard envelope, exact DTO field sets, `400/401/403/404/409/429`, equivalent generic `404` for unauthorized/missing records, subject ≤200, message ≤5,000, rejected client identity/status fields, exact pagination/sort/status filters, and deterministic UUID tiebreak. |
| 8 — Rate limits | Overlapping `300/min/user`, `60/min/admin`, `60/min/user` favorite mutations, `5/min` and `30/hour` inquiry submissions, shared-bucket semantics, server-derived identity, `429` envelope, longest-block `Retry-After`, CORS exposure of that header, and no automatic mutation retry. |
| 9 — Frontend scope | Functional inquiry CTA replacing the illustrative link, auth prompt, buyer-only submission, role-aware controls, buyer read-only status, accessible loading/empty/error/validation/success states, shared Vanilla JS client, safe DOM rendering, no browser storage of inquiry content, no chat UI/handlers/FK, and no `retryOnCsrfFailure` on mutations. |
| 10 — V18 gate | No V18 file in Stage 6.1; V1–V17 unchanged; in Stage 6.4 verify data inspection, clean V1→V18, V17→V18, Flyway validation, status CHECK, partial unique index, concurrency behavior, and updated migration inventory tests. |
| 11 — Security schedule | Stage 6.2 evidence for F-1, F-2, F-4, and F-7 before mutations; F-3 design approved Stage 7.1 with implementation in Stage 7.2; F-5 Stage 8; F-6 Stage 9; F-8 remainder in Stage 8/9. Scheduling is not resolution. |
| 12 — Boundaries | No chat, dashboard/account management, deployment, featured endpoint, or other Stage 7–9 work is tested as part of Stage 6 acceptance. |

Stage 6.7 closed rows 1–10 and the Stage 6.2 portion of row 11 within the approved boundary. F-3 is design-approved at Stage 7.1, but its implementation remains deferred to Stage 7.2; F-5, F-6, the F-8 remainder, and all other Stage 7–9 work in rows 11–12 remain deferred and are not claimed as verified here.

## Frontend and release verification

Run `node --test tests/*.test.mjs` from `frontend/`. The optional [Playwright workspace driver](../frontend/tests/workspace.browser.mjs) requires a local application with an isolated database, installed Playwright/Chromium, an assigned published fixture and authorized isolated buyer/agent/admin credentials. See its `EV_QA_*` inputs. Its scenario writes test data. Point optional screenshot output at an ignored subdirectory of `docs/validation/`. Keep automated checks for session invalidation, CSRF, protected route guards, passive polling and stale-response suppression. Browser acceptance covers role navigation, focus and keyboard operation, responsive overflow, real-time reconnection and private-state cleanup. The remaining browser/device/assistive-technology matrix and genuine persisted BFCache restoration are tracked in the [V3 roadmap](v3/V3_ROADMAP_AND_SCOPE.md#8-deferred-v2-items-and-v3-verification-obligations).

Use the [V2 release record](../ESTATEVISTA_V2_FINAL_RELEASE_REPORT.md) for V2 results and the [V3 roadmap](v3/V3_ROADMAP_AND_SCOPE.md#stage-1-disposition) for Stage 1 results. Keep output under `docs/validation/`.

## Stage 5.1 verification

From `backend/`, run `powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\postgres-test-cluster.ps1 -Action verify`. From `frontend/`, run `node --test tests/*.test.mjs`. The disposable PostgreSQL tests exercise simultaneous visit requests and confirmations, concurrent report actions, the rolling report quota, public projection and owner audit access. The migration suite verifies populated upgrades through V28. `backend/scripts/verify-http.py` includes the stage workflow regression and verifies the database belongs to the disposable cluster before sending requests. Run the `Stage 5.1 business workflows` folder in the existing Postman collection with `baseUrl` ending in `/api/v1`, the allowed Origin, a published fixture, its agent ID, a valid future IST date and disposable role credentials. The folder writes visits, reports and moderation outcomes. Use fresh fixtures or terminalize prior active records before reruns.

## Stage 5.2 verification

The standard disposable PostgreSQL Maven verification covers ranked related properties and the existing Stage 5.1 and migration regressions. Run `node --test tests/*.test.mjs` from `frontend/` for browser-local storage, compatibility, EMI, sharing and gallery media tests. The direct HTTP verifier adds five recommendation checks after the Stage 5.1 baseline. The `Stage 5.2 ranked related properties` folder in the existing Postman collection uses disposable reference, best-match, rental, and hidden listing IDs. Disposable browser acceptance exercises the packaged single-origin application on desktop and mobile. Controlled local media fixtures cover gallery behavior.

## Stage 9.1 verification

Stage 9.1 consolidated the existing checks without changing them. Backend regression runs through `backend/scripts/postgres-test-cluster.ps1 -Action verify` on a disposable cluster with `MAVEN_OPTS` pointing to a writable local repository. JaCoCo is read from `backend/target/site/jacoco/jacoco.xml`; no coverage gate or exclusion was introduced. Frontend regression remains `node --test tests/*.test.mjs`. Flyway V1-V28 checksums, disposable database integrity, seeder dry-run/apply/rerun and refusal checks, the 151-check direct HTTP verifier, the two curated Newman workflow folders, and packaged-runtime security/CORS/rate-limit/health checks all use disposable databases and local-only evidence. Full-collection Newman with live providers, hosted production, real image publication, external maps/OAuth/email, broad browser/device/assistive-technology coverage and performance measurement remain deferred. The closure review queried all 118 exact resolved/vendored component versions through OSV with no exact-version advisory matches and made no dependency changes; OWASP Dependency-Check, Trivy and osv-scanner were unavailable and no frontend package manifest exists, so this is not an absolute zero-vulnerability claim. The verified JAR was rescanned for excluded environment/credential files, tests, dev HTML, preview/fixture scripts, validation artifacts and temporary DB configuration, with none found; representative tracked config and verification logs contained no literal secret-like values. Stage 9.2 retains the remaining Newman folders with prepared role, fixture and provider states, plus image-backed Demo/Full publication, actual interaction fixtures and Full Seeder idempotency. See the ignored local report and closure evidence in `docs/validation/v3-stage-9/stage-9.1-report.md` and `docs/validation/v3-stage-9/stage-9.1/`.
