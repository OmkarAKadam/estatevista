# EstateVista V3 — Backend

Spring Boot modular monolith that serves the EstateVista REST API v1, the
WebSocket/STOMP endpoint and the packaged static frontend from a single origin.

V3 is a release candidate pending hosted acceptance and owner approval. V2 remains the released academic baseline. See the [testing strategy](../docs/TESTING_STRATEGY.md) and the [Stage 1 disposition](../docs/v3/V3_ROADMAP_AND_SCOPE.md#stage-1-disposition).

## Quick start

Prerequisites: JDK 21+ (JDK 23 tested), Maven 3.9+, PostgreSQL 18.x.

```powershell
# 1. Create the local database (see ../docs/DEVELOPMENT_SETUP.md)
# 2. Export local environment variables. DB_PASSWORD has no repository default.
$env:DB_URL = "jdbc:postgresql://localhost:5432/estatevista"
$env:DB_USERNAME = "estatevista"
$env:DB_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host -AsSecureString)).Password
$env:APP_CORS_ALLOWED_ORIGINS = 'http://localhost:8080'
$env:APP_WEBSOCKET_ALLOWED_ORIGINS = 'http://localhost:8080'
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
[Development setup](../docs/DEVELOPMENT_SETUP.md).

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

The Stage 10 topology serves the static frontend and REST API from one
Spring Boot origin. The frontend sources in `../frontend` are copied into the
executable JAR during the Maven build. Protected design-reference assets are
excluded.

- `Dockerfile` (repository root context required): multi-stage build producing a
  Java 21 Linux runtime image with `SPRING_PROFILES_ACTIVE=prod`, heap target
  `-XX:MaxRAMPercentage=40.0`, graceful shutdown and `${PORT:-8080}` binding.
- `../render.yaml`: Render Blueprint for the approved free topology (free web
  service, Docker runtime, health check `/actuator/health/readiness`, manual promotion only).
  The database is external Neon Free PostgreSQL, supplied via `DB_URL` /
  `DB_USERNAME` / `DB_PASSWORD`.

```bash
docker build -f backend/Dockerfile -t estatevista-backend .
```

The production runtime requires explicit database and origin environment
variables; see [`.env.example`](.env.example) and the [deployment guide](../docs/DEPLOYMENT_GUIDE.md). Docker and hosted verification remain pending.

## Database schema

Flyway owns the schema and runs all migrations on startup. Hibernate is
configured with `ddl-auto: validate`; it never creates or alters tables.

Migrations **V1–V20** cover the Spring Session tables, roles and users, agent
profiles, property categories and subtypes, properties and detail tables,
images, amenities, favorites, inquiries, conversations, messages, read states,
notifications, audit logs, indexes, owner authorizations and account action
tokens. V21–V28 add notification integrity and retention indexing, external identities, token purposes, coordinates, visits, reports and professional profile and audit support. The full history is in `src/main/resources/db/migration/` and
`../docs/DATABASE_DESIGN.md`.

## API errors and security

Every REST error uses the envelope from `API_SPECIFICATION.md` `17. Security
filter failures (401/403/CSRF) and container error dispatches use the same
envelope. Unknown **public document** routes render the branded `404.html` with
HTTP 404; API, Actuator, WebSocket and static-asset paths keep the JSON
envelope. The Content Security Policy permits same-origin assets and the exact
`https://res.cloudinary.com` image host plus the OpenFreeMap tile origin for map resources.

Unknown routes and non-allowlisted Actuator/WebSocket surfaces remain denied.
Production requires exact origins and secure session cookies; see
`../docs/SECURITY_ARCHITECTURE.md`.

## Tests

The recommended full verification creates a fresh disposable PostgreSQL cluster:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\postgres-test-cluster.ps1 -Action verify
```

The script initialises `backend/.test-postgres-verify/run-*` on `localhost:55433` with trust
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
production-looking catalogs. See the [data-seeding guide](../docs/DATA_SEEDING_GUIDE.md).

## Known limitations

- Public hosting, Render/Neon provisioning, TLS/WSS and Docker runtime behaviour
  are pending hosted verification.
- The dedicated hosted showcase requires the [Windows provisioning workflow](../docs/DEPLOYMENT_GUIDE.md#safe-full-100-property-initialization). Cloudinary is required for its published media.
- Administrator audit reads use `GET /api/v1/admin/audit-history`.
- Physical-device, Firefox/WebKit/Safari and assistive-technology matrices are
  unverified.
- A persisted back-forward cache restore was not confirmed on the tested
  Chromium topology.
- Multi-instance/rolling-update coordination is not supported.

See the [V3 roadmap](../docs/v3/V3_ROADMAP_AND_SCOPE.md) for remaining obligations.
