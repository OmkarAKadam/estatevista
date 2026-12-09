# EstateVista V2

EstateVista is a full-stack real-estate discovery and communication platform
built as a modular Spring Boot monolith with a vanilla HTML/CSS/JavaScript
frontend. Buyers discover properties, save favorites, submit inquiries and chat
with assigned agents; agents manage listings and respond to inquiries;
administrators manage accounts, properties, assignments and platform activity.

**Deliverable status:** V2 local demonstration release candidate for Semester 7.
The application is runnable and tested locally. Public hosting, Docker runtime
verification and production cutover are deferred to V3; no hosted deployment is
claimed. See [`docs/V2_2_COMPLETION_REPORT.md`](docs/V2_2_COMPLETION_REPORT.md).

---

## Stack

| Layer | Technology |
|---|---|
| Frontend | HTML5, CSS3, vanilla JavaScript ES modules, Bootstrap 5.3.3 |
| Backend | Java 21+ (tested with 23), Spring Boot 4.x, Spring MVC |
| Security | Spring Security, Spring Session JDBC, CSRF, exact-origin CORS |
| Realtime | WebSocket + STOMP |
| Persistence | PostgreSQL 18, Spring Data JPA / Hibernate |
| Migrations | Flyway (V1–V20) |
| Media | Cloudinary adapter (opt-in) |
| Tests | JUnit, Spring Boot Test, Node.js test runner, Playwright evidence |

## Repository layout

```text
EstateVista/
├── backend/            Spring Boot application, migrations, tests, Dockerfile
├── frontend/           Static pages, assets, browser tests, deployment guide
├── docs/               Product, architecture, security, stage and V3 documents
├── .github/workflows/  Backend and frontend verification
├── render.yaml         Render Blueprint for the approved single-origin topology
└── README.md
```

## Quick start

A complete clean-machine procedure is in
[`docs/DEMO_RUNBOOK.md`](docs/DEMO_RUNBOOK.md). The short version:

1. Install JDK 21+, Maven 3.9+, PostgreSQL 18 and Node.js 22+.
2. Create a local database and export `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`
   and `SPRING_PROFILES_ACTIVE=dev`. There is no repository password default.
3. Build and run the backend; Flyway creates the schema:

   ```powershell
   cd backend
   mvn clean verify
   mvn spring-boot:run
   ```

4. Open `http://localhost:8080/`. The same origin serves the packaged frontend,
   the REST API and the WebSocket endpoint.
5. Optionally seed demonstration data with `seed-demo`; see the runbook and
   [`docs/DEMO_DATA_SEEDER.md`](docs/DEMO_DATA_SEEDER.md).

## Verification

```powershell
# Backend: disposable PostgreSQL cluster, full Maven verification
cd backend
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\postgres-test-cluster.ps1 -Action verify

# Frontend: Node regression suite
cd ..\frontend
node --test tests/*.test.mjs
```

Current on-disk baseline: **733 backend tests** and **80 frontend tests**, all
passing. JaCoCo reports **87.57% line / 69.39% branch** coverage. Exact results
and limitations are recorded in the V2.2 completion report.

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

- Product and requirements: [`docs/PRD.md`](docs/PRD.md), [`docs/FRD.md`](docs/FRD.md)
- Architecture: [`docs/SYSTEM_ARCHITECTURE.md`](docs/SYSTEM_ARCHITECTURE.md)
- Security: [`docs/SECURITY_ARCHITECTURE.md`](docs/SECURITY_ARCHITECTURE.md)
- API: [`docs/API_SPECIFICATION.md`](docs/API_SPECIFICATION.md)
- Setup: [`docs/DEVELOPMENT_SETUP.md`](docs/DEVELOPMENT_SETUP.md)
- Demo runbook: [`docs/DEMO_RUNBOOK.md`](docs/DEMO_RUNBOOK.md)
- Evidence manifest: [`docs/evidence/EVIDENCE_MANIFEST.md`](docs/evidence/EVIDENCE_MANIFEST.md)
- V3 backlog: [`docs/V3_BACKLOG.md`](docs/V3_BACKLOG.md)

## Known limitations

- No public deployment or hosted verification has been performed.
- Docker/Linux runtime, TLS/WSS and Render/Neon/Cloudinary behaviour are
  unverified and deferred to V3.
- Cloudinary-hosted image rendering requires provider credentials; without them
  the application fails closed for new uploads and uses existing seeded data.
- The standalone audit-history endpoint is deferred to V3.
- Cross-browser, physical-device and assistive-technology matrices, and a
  persisted BFCache restore, remain unverified.
- Multi-instance and rolling-update coordination are out of V2 scope.

All company details, listings, prices and contact details are fictional.
