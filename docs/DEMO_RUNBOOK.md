# EstateVista V2 — Clean-Machine Demo Runbook

This runbook prepares a **fresh, disposable** environment for the Semester 7
demonstration. It does not modify, reset or destroy the owner's existing
presentation database. Use a new catalog name for every rehearsal.

> **Safety rule:** never point `seed-demo`, `seed-full` or the destructive test
> cluster at the presentation database. The seeder refuses the `prod` profile
> and production-looking catalog names, but the operator remains responsible for
> choosing a disposable catalog.

---

## 1. Prerequisites

| Tool | Minimum | Notes |
|---|---|---|
| JDK | 21 | JDK 23 was used for the recorded verification |
| Maven | 3.9 | `mvn -version` |
| PostgreSQL | 18 | Server and `psql` on `PATH` |
| Node.js | 22 | Only required for the frontend regression suite |
| Git | any recent | Repository checkout |
| Cloudinary account | optional | Required only for image seeding and provider-hosted photos |

No Docker installation is required for the local demonstration. Docker is a
Stage 9.3/V3 deployment obligation and was not verified in this cycle.

---

## 2. Database preparation

Create a dedicated demonstration catalog. The example name is
`estatevista_demo`; substitute your own.

```powershell
# Run as a PostgreSQL role that can create databases.
psql -U postgres -c "create database estatevista_demo;"
```

The application owns the schema through Flyway. Start the backend once so
migrations V1–V20 run, then stop it before seeding (the seeder validates the
schema but never migrates it):

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/estatevista_demo"
$env:DB_USERNAME = "postgres"
$env:DB_PASSWORD = "<local-postgres-password>"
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

The final row must be version **20**.

---

## 3. Environment configuration

Export values in the shell that will run the application. Do not commit real
credentials or write them into tracked files.

```powershell
# Database (no repository default exists for DB_PASSWORD)
$env:DB_URL = "jdbc:postgresql://localhost:5432/estatevista_demo"
$env:DB_USERNAME = "postgres"
$env:DB_PASSWORD = "<local-postgres-password>"

# Runtime
$env:SPRING_PROFILES_ACTIVE = "dev"
$env:SERVER_PORT = "8080"
$env:SESSION_COOKIE_SECURE = "false"

# Local browser origins (exact, comma-separated; never "*")
$env:APP_CORS_ALLOWED_ORIGINS = "http://localhost:5500,http://127.0.0.1:5500"
$env:APP_WEBSOCKET_ALLOWED_ORIGINS = "http://localhost:5500,http://127.0.0.1:5500"

# Seeder account passwords (required only for a real seed run)
$env:SEED_ADMIN_PASSWORD = "<choose-a-demo-password>"
$env:SEED_AGENT_PASSWORD = "<choose-a-demo-password>"
$env:SEED_BUYER_PASSWORD = "<choose-a-demo-password>"
```

A full template with hosted examples is in
[`backend/.env.example`](../backend/.env.example).

---

## 4. Build and start

```powershell
cd backend
mvn -B clean verify
```

For a quick rehearsal without the database-backed suite, `mvn -q -DskipTests
package` is sufficient. The recommended full command uses the disposable test
cluster described in Section 8.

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

The frontend development server expects the API on `http://localhost:8080`.

---

## 5. Seed demonstration data

Build the artifact first (Section 4). Always rehearse with `--dry-run` before a
real run.

### 5.1 Dry run

```powershell
cd backend
java -jar target/estatevista-backend-0.1.0-SNAPSHOT.jar seed-demo --dry-run
```

The dry run reports projected counts without writing and does not require the
`SEED_*` passwords.

### 5.2 Demo dataset (40 properties)

```powershell
java -jar target/estatevista-backend-0.1.0-SNAPSHOT.jar seed-demo `
  --confirm-database=estatevista_demo
```

`--confirm-database` must exactly match `select current_database()`.

### 5.3 Full dataset (100 properties)

```powershell
java -jar target/estatevista-backend-0.1.0-SNAPSHOT.jar seed-full `
  --confirm-database=estatevista_demo
```

`seed-full` reuses the demo rows and adds the remainder. It is non-destructive.

### 5.4 Image mode (requires Cloudinary)

```powershell
$env:CLOUDINARY_ENABLED = "true"
$env:CLOUDINARY_CLOUD_NAME = "<owner-provided>"
$env:CLOUDINARY_API_KEY = "<owner-provided>"
$env:CLOUDINARY_API_SECRET = "<owner-provided>"
$env:SEED_IMAGE_DIR = "D:\licensed-estate-images"

java -jar target/estatevista-backend-0.1.0-SNAPSHOT.jar seed-demo `
  --images --confirm-database=estatevista_demo
```

The image directory must contain licensed images arranged as
`<subtype>/` or `<category>/<subtype>/`. The seeder never fabricates URLs.

### 5.5 When Cloudinary is unavailable

Omit `--images`. The seeder still creates properties, but it warns that the
published target was not met and **skips favorites, inquiries, conversations and
notifications** because those interactions require published properties.
Properties remain `DRAFT`. This is a genuine limitation: a fully interactive
demonstration needs a configured image adapter and licensed images.

The approved Content Security Policy permits images from
`https://res.cloudinary.com` and same-origin assets. It does not permit arbitrary
image hosts.

---

## 6. Demo accounts

| Role | Email |
|---|---|
| Administrator / platform owner | `seed.admin@estatevista.local` |
| Agent | `seed.agent@estatevista.local` |
| Buyer | `seed.buyer@estatevista.local` |

The passwords are the values supplied through `SEED_ADMIN_PASSWORD`,
`SEED_AGENT_PASSWORD` and `SEED_BUYER_PASSWORD`. They are hashed with BCrypt and
never printed.

If the seeded administrator exists without an active owner grant, the seeder
stops. Grant ownership explicitly:

```powershell
java -jar target/estatevista-backend-0.1.0-SNAPSHOT.jar owner-operator recover
```

---

## 7. Verification checklist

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

## 8. Disposable test cluster (optional, recommended)

The backend verification creates its own throwaway cluster and never touches the
installed PostgreSQL service or the demonstration catalog:

```powershell
cd backend
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\postgres-test-cluster.ps1 -Action verify
```

The cluster lives in `backend/.test-postgres` on `localhost:55433` with trust
authentication. It is Git-ignored.

Frontend regression:

```powershell
cd ..\frontend
node --test tests/*.test.mjs
```

---

## 9. Cleanup and recovery

- Stop the application with `Ctrl+C`.
- Drop only the disposable catalog you created:

  ```powershell
  psql -U postgres -c "drop database estatevista_demo;"
  ```

- Never run `drop database` against the presentation database.
- The seeded rows are deterministic and idempotent; rerunning the same seed
  command creates no duplicates.
- `seed-demo` after `seed-full` does not delete or downgrade extra rows.

---

## 10. Known limitations

- Public hosting, Render/Neon provisioning, Docker runtime, TLS/WSS and Linux
  WebP behaviour are unverified and deferred to V3.
- Provider-hosted Cloudinary upload, transformation and deletion were not
  exercised in the V2.2 cycle.
- Without Cloudinary and licensed images, properties remain draft and
  interaction data is skipped.
- Firefox, WebKit, Safari, physical-device and assistive-technology behaviour
  remain unverified.
- A persisted back-forward cache restore was not confirmed on the tested
  Chromium topology.
- Multi-instance and rolling-update coordination are out of V2 scope.
- The standalone audit-history endpoint is deferred to V3.

See [`V3_BACKLOG.md`](V3_BACKLOG.md) for the full deferred list.
