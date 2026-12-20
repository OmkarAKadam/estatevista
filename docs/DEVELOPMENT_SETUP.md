# EstateVista Development Setup

Use a dedicated local catalog for development and rehearsals. Run database-backed regression against the disposable cluster in the [testing strategy](TESTING_STRATEGY.md).

## 1. Prerequisites

| Tool | Minimum | Notes |
|---|---|---|
| JDK | 21 | JDK 23 was used for the recorded verification |
| Maven | 3.9 | `mvn -version` |
| PostgreSQL | 18 | Server and `psql` on `PATH` |
| Node.js | 22 | Only required for the frontend regression suite |
| Git | any recent | Repository checkout |
| Cloudinary account | optional | Required only for image seeding and provider-hosted photos |

The local demonstration runs without Docker. Hosted deployment and Linux runtime verification are tracked in the [deployment guide](DEPLOYMENT_GUIDE.md).

For the hosted candidate use the [owner quick-start](DEPLOYMENT_GUIDE.md#owner-quick-start) from the verified main revision. Reserve `estatevista_showcase` for the isolated hosted workflow. Keep local development and disposable test settings separate from the provisioning shell.

For local Google sign-in, use the packaged frontend at `http://localhost:8080` and include that origin in the local CORS and WebSocket configuration. Follow the [Google client and callback setup](DEPLOYMENT_GUIDE.md#v3-stage-31-google-configuration).

---

## 2. Database preparation

Create a dedicated demonstration catalog. The example name is
`estatevista_demo`; substitute your own.

```powershell
# Run as a PostgreSQL role that can create databases.
psql -U postgres -c "create database estatevista_demo;"
```

The application owns the schema through Flyway. Start the backend once so
migrations V1–V28 run, then stop it before seeding (the seeder validates the
schema but never migrates it):

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/estatevista_demo"
$env:DB_USERNAME = "postgres"
$env:DB_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'Local password' -AsSecureString)).Password
$env:SPRING_PROFILES_ACTIVE = "dev"

cd backend
mvn -q -DskipTests package
java -jar target/estatevista-backend-0.1.0-SNAPSHOT.jar
# Wait for "Started EstateVistaApplication", confirm the health endpoint, then Ctrl+C.
```

Verify the migration state:

```powershell
psql -U postgres -d estatevista_demo -c "select version, description, success from flyway_schema_history order by installed_rank;"
```

The final row must be version **28**.

---

## 3. Environment configuration

Export values in the shell that will run the application. Do not commit real
credentials or write them into tracked files.

```powershell
# Database (no repository default exists for DB_PASSWORD)
$env:DB_URL = "jdbc:postgresql://localhost:5432/estatevista_demo"
$env:DB_USERNAME = "postgres"
$env:DB_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'Local password' -AsSecureString)).Password

# Runtime
$env:SPRING_PROFILES_ACTIVE = "dev"
$env:SERVER_PORT = "8080"
$env:SESSION_COOKIE_SECURE = "false"

# Local browser origins (exact, comma-separated; never "*")
$env:APP_CORS_ALLOWED_ORIGINS = "http://localhost:8080,http://localhost:5500"
$env:APP_WEBSOCKET_ALLOWED_ORIGINS = "http://localhost:8080,http://localhost:5500"

# Seeder account passwords (required only for a real seed run)
$env:SEED_ADMIN_PASSWORD = "<choose-a-demo-password>"
$env:SEED_AGENT_PASSWORD = "<choose-a-demo-password>"
$env:SEED_BUYER_PASSWORD = "<choose-a-demo-password>"
```

A full template with hosted examples is in
[`backend/.env.example`](../backend/.env.example).

---

## 4. Build and start

Run the following from the `backend/` directory.

```powershell
mvn -B clean verify
```

The Maven command alone can skip the database-backed tests when `TEST_DB_URL` is unset. For a quick rehearsal without the database-backed suite, `mvn -q -DskipTests
package` is sufficient. The recommended full command uses the disposable test
cluster described in the [testing strategy](TESTING_STRATEGY.md#51-full-verification-required-for-acceptance).

Start the packaged single-origin application:

```powershell
java -jar target/estatevista-backend-0.1.0-SNAPSHOT.jar
```

Open `http://localhost:8080/`. The same origin serves the frontend, REST API and
WebSocket endpoint.

Optional frontend-only development server (separate origin, for UI work):

```powershell
cd ..\frontend
node dev-server.mjs
# Open http://localhost:5500/
```

The frontend development server uses the API on `http://localhost:8080` by default. For local credentialed requests, use the same hostname consistently in the page URL and the API target. The API and WebSocket origin allowlists must cover the frontend origin.

The port-5500 server is static-only and does not proxy Spring routes. Google sign-in launched from `http://localhost:5500/` therefore requests `/oauth2/authorization/google` on port 5500 and receives a static-server 404, even though frontend API calls target port 8080. Use `http://localhost:8080/` for the complete Google OAuth flow: Spring handles both `/oauth2/authorization/google` and `/login/oauth2/code/google` on the same origin, and local configuration registers the callback `http://localhost:8080/login/oauth2/code/google`. Do not point the OAuth callback at the static development server.

---


## Seed and verify the local demonstration

Follow the [data-seeding guide](DATA_SEEDING_GUIDE.md) for both dataset sizes, image seeding, sample accounts and refresh. Start the backend after seeding and use the smoke checks below.

### Local smoke checks

Run these checks after startup and seeding.

1. `GET /api/v1/health` returns `200` with `"status":"UP"`.
2. `GET /actuator/health` returns `200` while PostgreSQL is reachable.
3. `/` renders the public home page; `/properties.html` lists published rows.
4. An unknown public path such as `/this-page-does-not-exist` returns HTTP
   `404` and the branded page, not a JSON `401`.
5. An unknown API path such as `/api/v1/not-implemented` still returns the JSON
   `401` envelope.
6. `/actuator/beans` and `/ws` remain denied.
7. Sign in as buyer: save a favorite, submit a property inquiry and open the
   conversation from the property page.
8. Sign in as agent: review the inquiry, reply from the inquiry detail, and send
   a message.
9. Sign in as administrator: verify the dashboard counts, account management,
   property assignment and inquiry monitoring.
10. Sign out and confirm the session ends; reloading a protected dashboard page
    returns to sign-in.
11. Open browser developer tools and confirm there is no CSP violation for
    same-origin assets and, when configured, Cloudinary images.

Record the date, catalog name, seed mode and any deviations for the
demonstration log.

---


## Configuration reference

Copy `backend/.env.example` to `backend/.env` for your own reference and export
the values into the shell before starting the application. **Spring Boot does
not load `.env` automatically** in this project; either export the variables or
configure them in your IDE run configuration.

`backend/.env` is ignored by Git. Never commit real credentials.

To load the Google and Brevo settings from `backend/.env` in PowerShell, run this
from the repository root before starting the application in the same shell.
Use plain `KEY=value` entries for these settings.

```powershell
$providerKeys = 'GOOGLE_AUTH_ENABLED', 'GOOGLE_CLIENT_ID', 'GOOGLE_CLIENT_SECRET', 'GOOGLE_PUBLIC_BASE_URL',
    'BREVO_ENABLED', 'BREVO_API_KEY', 'BREVO_SENDER_NAME', 'BREVO_SENDER_EMAIL',
    'CONTACT_RECIPIENT_EMAIL', 'EMAIL_PUBLIC_BASE_URL'
foreach ($providerLine in Get-Content -LiteralPath 'backend/.env') {
    if ($providerLine -match '^\s*([A-Z_]+)\s*=(.*)$' -and $Matches[1] -cin $providerKeys) {
        [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2].Trim(), 'Process')
    }
}
```

Run Maven regression in a separate shell without the live Google or Brevo variables. The loader exports the provider settings into the same shell without echoing values. See the [email provider setup](DEPLOYMENT_GUIDE.md#v3-stage-32-transactional-email).

| Variable | Purpose | Local default / example |
| --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | Activates `dev`, `test`, or `prod` profile | `dev` |
| `SERVER_PORT` | API port | `8080` |
| `DB_URL` | JDBC URL | `jdbc:postgresql://localhost:5432/estatevista` |
| `DB_USERNAME` | Database user | `estatevista` |
| `DB_PASSWORD` | Database password | local-only value; never committed |
| `DB_POOL_SIZE` | Hikari maximum pool size | `10` |
| `TEST_DB_URL` | Isolated database for integration tests | `jdbc:postgresql://localhost:5432/estatevista_test` |
| `TEST_DB_USERNAME` | Test database user | `estatevista` |
| `TEST_DB_PASSWORD` | Test database password | local-only value; never committed |
| `APP_CORS_ALLOWED_ORIGINS` | Exact, comma-separated CORS origins; **required** in `prod` | `http://localhost:8080,http://localhost:5500` |
| `APP_WEBSOCKET_ALLOWED_ORIGINS` | Exact, comma-separated WebSocket origins; **required** in `prod` | `http://localhost:8080,http://localhost:5500` |
| `SESSION_COOKIE_SECURE` | `Secure` session cookie flag | `false` locally; must be `true` in production |
| `FORWARD_HEADERS_STRATEGY` | Proxy header handling | `none` locally; `native` behind a trusted proxy |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` | Reserved email placeholders | unused by V2; Brevo is planned for V3 |
| `CLOUDINARY_ENABLED`, `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` | Optional Cloudinary media adapter | Disabled by default |

Rules:

- CORS and WebSocket origins must be explicit comma-separated `http`/`https`
  origins. `AllowedOrigins` rejects wildcards, blank or empty lists, unresolved
  `${...}` placeholders, paths (including a trailing `/`), queries, fragments,
  user info, and non-HTTP schemes at startup.
- Production values are supplied by the hosting environment. No production
  hostname or credential is committed.
- `application-prod.yml` deliberately has no fallback for `DB_URL`,
  `DB_USERNAME`, `DB_PASSWORD`, `APP_CORS_ALLOWED_ORIGINS`, or
  `APP_WEBSOCKET_ALLOWED_ORIGINS`; startup must fail if any is missing.

---


## Troubleshooting

**Migrations do not run**
Confirm `spring-boot-starter-flyway` is on the classpath. In Boot 4,
`flyway-core` alone does not activate Flyway auto-configuration.

**Sessions are not stored in PostgreSQL**
Confirm `spring-boot-starter-session-jdbc` is on the classpath and
`spring.session.jdbc.initialize-schema` is `never`. A Tomcat-style 32-character
hex cookie instead of a Base64 UUID means Spring Session is not active.

**Startup fails on database connection**
Verify `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`. The `prod` profile has no
fallbacks by design.

**CORS preflight fails**
Use an exact origin from `APP_CORS_ALLOWED_ORIGINS`. Wildcards, trailing
slashes, paths, queries, fragments, user info, and non-HTTP schemes are rejected
at startup and will not match a browser origin. Remember that `localhost` and
`127.0.0.1` are different origins.

**Production startup fails on an origin property**
`prod` requires `APP_CORS_ALLOWED_ORIGINS` and
`APP_WEBSOCKET_ALLOWED_ORIGINS`. An unresolved placeholder or an empty list
produces `contains an invalid origin` or `must contain at least one explicit
origin` and exit code `1`. Supply comma-separated exact origins.

**Actuator returns 401**
Only GET requests to `/actuator/health` and its `/readiness` and `/liveness`
probes are public. Other Actuator paths are denied by the security chain.

**`/actuator/health` is DOWN but `/api/v1/health` is UP**
Actuator includes the database indicator; the application health endpoint is a
liveness check and does not. Check PostgreSQL connectivity and `DB_URL`.

**Port already in use**
Change `SERVER_PORT` for the API or `FRONTEND_PORT` for the dev server. Update
`APP_CORS_ALLOWED_ORIGINS` and `APP_WEBSOCKET_ALLOWED_ORIGINS` if the frontend
origin changes.

**PostgreSQL authentication fails locally**
The installed service uses `scram-sha-256`. Set a known password for the
development role instead of weakening `pg_hba.conf`. Use the isolated cluster
approach only for throwaway validation.

**Persistence tests do not run**
`ApplicationIntegrationTest` and `BusinessSchemaIntegrationTest` are disabled
unless `TEST_DB_URL` is set. Run the disposable cluster script first:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\postgres-test-cluster.ps1 -Action verify
```

Run this script from `backend/`. For a manual setup, provide `TEST_DB_URL`, `TEST_DB_USERNAME`, and
`TEST_DB_PASSWORD` for an isolated PostgreSQL database. The `test` profile
defaults the password to empty, so a password-protected test database must supply
it explicitly.

---

## Stage 9.1 verification repeatability

Stage 9.1 used only the disposable cluster and recorded its evidence under the
Git-ignored `docs/validation/v3-stage-9/` tree. From `backend/`, the backend
regression is:

```powershell
$env:MAVEN_OPTS = "-Dmaven.repo.local=C:\Users\kaize\.m2\repository"
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\postgres-test-cluster.ps1 -Action verify
```

From `frontend/`, run `node --test tests/*.test.mjs`. Coverage is read from
`backend/target/site/jacoco/jacoco.xml`; the direct HTTP verifier is
`backend/scripts/verify-http.py`, and the Postman collection is
`backend/scripts/postman/EstateVista-Stage2-Validation.postman_collection.json`.
Never point these commands at the owner's `estatevista_demo` catalog. The
Stage 9.1 execution report is local at
`docs/validation/v3-stage-9/stage-9.1-report.md`. The closure addendum and
dependency/exclusion evidence are in the same ignored validation tree. No
disposable database was retained; create a fresh isolated cluster for any
Stage 9.2 rehearsal.


## Stage 9 verification disposition

Stage 9.1, 9.2, 9.3 and overall Stage 9 were formally approved and closed by the owner on 19 December 2026. The accepted combined regression baseline is 1012/1012 (backend 832/832; frontend 180/180); no regression was rerun for closure. Final reports and execution artifacts remain in the Git-ignored `docs/validation/v3-stage-9/` directory. The Stage 9.2 isolated database and confirmed synthetic Cloudinary assets were removed. The stopped PostgreSQL cluster directory, 27 local synthetic seed images and disposable DPAPI credentials remain because automatic approval review blocked their deletion; preserve them until an approved cleanup path is available. Never target `estatevista_demo`. Hosted performance and the production deployment gates remain Stage 10 work and require separate authorization.
