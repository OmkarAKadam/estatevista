# EstateVista V2 — Backend

Spring Boot modular monolith that serves the EstateVista V2 REST API, the
WebSocket/STOMP endpoint and the packaged static frontend from a single origin.

**Current status (V2.2 remediation, 9 December 2026):** local demonstration
release candidate. The backend foundation, authentication, authorization,
property, favorite, inquiry, chat, notification, dashboard and administrative
modules are implemented. The on-disk verification baseline is **721 tests, 0
failures, 0 errors, 0 skipped**, with JaCoCo line coverage **87.34%** and branch
coverage **69.06%**. Public hosting, Docker runtime verification and Linux
behaviour remain unverified and are V3 obligations. This is not a
production-readiness claim.

## Quick start

Prerequisites: JDK 21+ (JDK 23 tested), Maven 3.9+, PostgreSQL 18.x.

```powershell
# 1. Create the local database (see ../docs/DEVELOPMENT_SETUP.md)
# 2. Export local environment variables. DB_PASSWORD has no repository default.
$env:DB_URL = "jdbc:postgresql://localhost:5432/estatevista"
$env:DB_USERNAME = "estatevista"
$env:DB_PASSWORD = "<your-local-password>"
$env:SPRING_PROFILES_ACTIVE = "dev"

# 3. Build and run
mvn clean verify
mvn spring-boot:run
```

The same origin serves the frontend once packaged:

- `http://localhost:8080/` — packaged static application
- `http://localhost:8080/api/v1/health` — liveness document
- `http://localhost:8080/actuator/health` — database-aware health

For a clean-machine demonstration, follow
[`../docs/DEMO_RUNBOOK.md`](../docs/DEMO_RUNBOOK.md).

## Profiles and configuration

| Profile | File | Purpose |
|---|---|---|
| `dev` | `application-dev.yml` | Local debug logging and Flyway console output |
| `test` | `application-test.yml` | Isolated test database; no production defaults |
| `prod` | `application-prod.yml` | Secure cookie, native forwarded headers, no DB or origin fallbacks |

Shared settings live in `application.yml`. `DB_PASSWORD` and
`TEST_DB_PASSWORD` have **no usable repository default**; local development and
tests must supply them explicitly (the disposable trust-auth test cluster uses
an empty value). The `prod` profile has no fallback for `DB_URL`,
`DB_USERNAME`, `DB_PASSWORD`, `APP_CORS_ALLOWED_ORIGINS`, or
`APP_WEBSOCKET_ALLOWED_ORIGINS`; startup fails if any is missing or invalid.
Comma-separated origins are validated as exact `http`/`https` origins. Blank
entries, wildcards, unresolved `${...}` placeholders, paths, queries, fragments
and user info are rejected at startup.

## Single-origin packaging and Docker

The approved Stage 9.3 topology serves the static frontend and REST API from one
Spring Boot origin. The frontend sources in `../frontend` are copied into the
executable JAR during the Maven build. Protected design-reference assets are
excluded.

- `Dockerfile` (repository root context required): multi-stage build producing a
  Java 21 Linux runtime image with `SPRING_PROFILES_ACTIVE=prod`, memory ceiling
  `-XX:MaxRAMPercentage=75.0`, graceful shutdown and `${PORT:-8080}` binding.
- `../render.yaml`: Render Blueprint for the approved free topology (free web
  service, Docker runtime, health check `/api/v1/health`, manual promotion only).
  The database is external Neon Free PostgreSQL, supplied via `DB_URL` /
  `DB_USERNAME` / `DB_PASSWORD`.

```bash
docker build -f backend/Dockerfile -t estatevista-backend .
```

The production runtime requires explicit database and origin environment
variables; see `backend/.env.example` and `../frontend/DEPLOYMENT.md`. Docker was
not executed in the V2.2 cycle and no hosted deployment is claimed.

## Database schema

Flyway owns the schema and runs all migrations on startup. Hibernate is
configured with `ddl-auto: validate`; it never creates or alters tables.

Migrations **V1–V20** cover the Spring Session tables, roles and users, agent
profiles, property categories and subtypes, properties and detail tables,
images, amenities, favorites, inquiries, conversations, messages, read states,
notifications, audit logs, indexes, owner authorizations and account action
tokens. The full history is in `src/main/resources/db/migration/` and
`../docs/DATABASE_DESIGN.md`.

## API errors and security

Every REST error uses the envelope from `API_SPECIFICATION.md` §17. Security
filter failures (401/403/CSRF) and container error dispatches use the same
envelope. Unknown **public document** routes render the branded `404.html` with
HTTP 404; API, Actuator, WebSocket and static-asset paths keep the JSON
envelope. The Content Security Policy permits same-origin assets and the exact
`https://res.cloudinary.com` image host only.

Unknown routes and non-allowlisted Actuator/WebSocket surfaces remain denied.
Production requires exact origins and secure session cookies; see
`../docs/SECURITY_ARCHITECTURE.md`.

## Tests

The recommended full verification reuses one disposable PostgreSQL cluster:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\postgres-test-cluster.ps1 -Action verify
```

The script initialises `backend/.test-postgres` on `localhost:55433` with trust
authentication, creates `estatevista_test`, exports `TEST_DB_*`, and runs
`mvn -B clean verify`. It never modifies the installed PostgreSQL service. The
cluster directory and log are Git-ignored.

Manual equivalent:

```powershell
# Web-layer tests only; database-backed integration tests are skipped
mvn clean verify

# Full run including real-PostgreSQL integration tests
$env:TEST_DB_URL = "jdbc:postgresql://localhost:5432/estatevista_test"
$env:TEST_DB_USERNAME = "estatevista"
$env:TEST_DB_PASSWORD = "<your-test-password>"
mvn clean verify
```

The suite covers security-chain behaviour, CSRF, CORS, authorization, business
modules, Flyway migration state, Hibernate validation, WebSocket transport and
real-PostgreSQL persistence. The frontend regression suite is separate:

```powershell
cd ..\frontend
node --test tests/*.test.mjs
```

CI runs `backend-verify.yml` for Maven and `frontend-verify.yml` for the Node
suite.

## Seeding

`seed-demo` and `seed-full` are non-web commands that require an explicitly
confirmed disposable catalog, all three account passwords and, for image mode,
`CLOUDINARY_ENABLED=true` with credentials. They refuse the `prod` profile and
production-looking catalogs. See [`../docs/DEMO_DATA_SEEDER.md`](../docs/DEMO_DATA_SEEDER.md)
and [`../docs/FULL_DATA_SEEDER.md`](../docs/FULL_DATA_SEEDER.md).

## Known limitations

- Public hosting, Render/Neon provisioning, TLS/WSS and Docker runtime behaviour
  are unverified and deferred to V3.
- Cloudinary upload/deletion and provider-hosted image rendering were not
  exercised in this cycle. Offline/provider-independent image storage is V3.
- The standalone `GET /admin/audit-logs` endpoint is deferred to V3; audit
  writes and the dashboard `recentActivity` summary are implemented.
- Physical-device, Firefox/WebKit/Safari and assistive-technology matrices are
  unverified.
- A persisted back-forward cache restore was not confirmed on the tested
  Chromium topology.
- Multi-instance/rolling-update coordination is not supported.

See [`../docs/V3_BACKLOG.md`](../docs/V3_BACKLOG.md) for the consolidated backlog.
