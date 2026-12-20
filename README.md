# EstateVista V3

Buyers discover and compare fictional properties, save favorites, send inquiries, request visits and chat with assigned agents. Agents manage listings, visits and inquiries. Administrators manage users, publication, assignments, reports and audit history.

**Release candidate for v3.0.0.** Repository preparation and local verification are complete. Hosted deployment, security and performance acceptance, and final owner approval are pending. Stage 10 and V3 remain open. See the [V2 academic release](ESTATEVISTA_V2_FINAL_RELEASE_REPORT.md) and [V3 roadmap](docs/v3/V3_ROADMAP_AND_SCOPE.md).

## Draft release notes for v3.0.0

- Verdant Atelier brings discovery, account flows and role workspaces into one 41-page site. Search includes geographic bounds, maps, comparison and recent history.
- Optional Google sign-in supports explicit buyer account linking. Brevo delivers activation, invitations, recovery and Contact messages.
- Visits, listing reports, professional profiles, audit history and notification updates extend the V2 workflows. Server-side validation, conversation integrity, deduplication and bounded retention support them.
- Upgrade from V2 with a verified backup. Check [historical coordinates](docs/DEPLOYMENT_GUIDE.md#stage-51-and-historical-coordinate-upgrades) before V25. The JAR applies V21–V28 through Flyway. The hosted Full initializer is only for a fresh dedicated showcase.

## Stack

| Layer | Technology |
|---|---|
| Frontend | HTML5, CSS3, vanilla JavaScript ES modules, Bootstrap 5.3.3, MapLibre GL JS 6.21.0, OpenFreeMap |
| Backend | Java 21+ (tested with 23), Spring Boot 4.1.2, Spring MVC |
| Security | Spring Security, Spring Session JDBC, CSRF, exact-origin CORS |
| Realtime | WebSocket + STOMP |
| Persistence | PostgreSQL 18, Spring Data JPA / Hibernate |
| Migrations | Flyway (V1–V28) |
| Media | Cloudinary adapter (opt-in) |
| Tests | JUnit, Spring Boot Test, Node.js test runner, Playwright evidence |

## Repository layout

```text
EstateVista/
├── backend/            Spring Boot application, migrations, tests, Dockerfile
├── frontend/           Static pages, assets, browser tests
├── docs/               Product, architecture, security, operations and V3 programme
├── .github/workflows/  Backend and frontend verification
├── render.yaml         Render Blueprint for the approved single-origin topology
└── README.md
```

## Quick start

Install JDK 21+, Maven 3.9+, PostgreSQL 18 and Node 22+ for frontend tests. Create a dedicated local database per [Development setup](docs/DEVELOPMENT_SETUP.md). From the repository root in PowerShell run

~~~powershell
$env:DB_URL = 'jdbc:postgresql://localhost:5432/' + (Read-Host 'Local database name')
$env:DB_USERNAME = Read-Host 'Local database owner'
$env:DB_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'Database password' -AsSecureString)).Password
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:APP_CORS_ALLOWED_ORIGINS = 'http://localhost:8080'
$env:APP_WEBSOCKET_ALLOWED_ORIGINS = 'http://localhost:8080'
mvn -B -f backend/pom.xml package -DskipTests
if ($LASTEXITCODE) { throw 'Package failed' }
java -jar .\backend\target\estatevista-backend-0.1.0-SNAPSHOT.jar
~~~

Open `http://localhost:8080/` after Flyway and Hibernate validation. The packaged site requires no separate frontend build. A fresh database has no users or listings. Stop the server, follow the [local seeding guide](docs/DATA_SEEDING_GUIDE.md) for demo data and restart. Close the credential-bearing shell when done.

See the [Google Sign-In setup](docs/DEPLOYMENT_GUIDE.md#v3-stage-31-google-configuration) to enable optional Google authentication and register the exact OAuth callback.

See the [transactional email setup](docs/DEPLOYMENT_GUIDE.md#v3-stage-32-transactional-email) for buyer activation, invitations, password recovery and the Contact form.

## Verification

```powershell
# Backend: disposable PostgreSQL cluster, full Maven verification
cd backend
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\postgres-test-cluster.ps1 -Action verify

# Frontend: Node regression suite
cd ..\frontend
node --test tests/*.test.mjs
```

Use a separate shell without provider credentials for regression. See [testing strategy](docs/TESTING_STRATEGY.md) for the evidence and limits.

## Owner deployment

Follow the [owner quick-start](docs/DEPLOYMENT_GUIDE.md#owner-quick-start) after confirming the exact main SHA. Render hosts the Spring Boot Docker service, frontend, REST and WebSockets at one origin. Neon hosts PostgreSQL. Provision from Windows before creating the public service. Vercel is unnecessary.

## Demonstration accounts

The demo seeder creates deterministic accounts:

| Role | Email |
|---|---|
| Administrator / platform owner | `seed.admin@estatevista.local` |
| Agent | `seed.agent@estatevista.local` |
| Buyer | `seed.buyer@estatevista.local` |

Passwords are supplied only through `SEED_ADMIN_PASSWORD`,
`SEED_AGENT_PASSWORD` and `SEED_BUYER_PASSWORD`; they are never committed.

## Documentation

| Topic | Documents |
|---|---|
| Product and UX | [PRD](docs/PRD.md), [FRD](docs/FRD.md), [UI/UX](docs/UI_UX_SPECIFICATION.md) |
| Implementation | [System architecture](docs/SYSTEM_ARCHITECTURE.md), [database](docs/DATABASE_DESIGN.md), [API](docs/API_SPECIFICATION.md), [security](docs/SECURITY_ARCHITECTURE.md), [property lifecycle](docs/PROPERTY_DOMAIN_DESIGN.md) |
| Local work | [Development setup](docs/DEVELOPMENT_SETUP.md), [seeding](docs/DATA_SEEDING_GUIDE.md), [testing](docs/TESTING_STRATEGY.md), [backend README](backend/README.md), [frontend README](frontend/README.md) |
| Release and operations | [Deployment](docs/DEPLOYMENT_GUIDE.md), [V2 release record](ESTATEVISTA_V2_FINAL_RELEASE_REPORT.md) |
| V3 | [Roadmap](docs/v3/V3_ROADMAP_AND_SCOPE.md), [decisions](docs/v3/V3_DECISION_RECORD.md), [codebase audit](docs/v3/V3_CODEBASE_AUDIT.md), [API validation inventory](docs/v3/V3_API_VALIDATION_INVENTORY.md), [findings and Stage 2 proposal](docs/v3/V3_FINDINGS_AND_STAGE2_SCOPE.md), [Stage 4.1→4.2 handoff](docs/v3/V3_STAGE4_1_TO_4_2_HANDOFF.md) |
| Academic materials | [Report sourcebook](docs/academic/ESTATEVISTA_REPORT_SOURCEBOOK.md), [diagrams](docs/academic/DIAGRAM_SOURCEBOOK.md), [figure checklist](docs/academic/SCREENSHOT_CHECKLIST.md) |

## Known limitations

- Linux Docker capacity, WebP, hosted Neon TLS, proxy behavior and hosted provisioning remain unverified. Free capacity depends on actual usage.
- Stage 9 accepted deferrals include detail-page blocking and Lighthouse misses, exhaustive manual and accessibility review, Firefox/Safari, physical devices and controlled load testing. See the [findings register](docs/v3/V3_FINDINGS_AND_STAGE2_SCOPE.md).
- Multiple serving JVMs and overlapping protected traffic during deployment are unsupported.

Demonstration listings and account identities are fictional.
