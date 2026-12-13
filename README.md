# EstateVista V2

EstateVista is a full-stack real-estate discovery and communication platform
built as a modular Spring Boot monolith with a vanilla HTML/CSS/JavaScript
frontend. Buyers discover properties, save favorites, submit inquiries and chat
with assigned agents; agents manage listings and respond to inquiries;
administrators manage accounts, properties, assignments and platform activity.

V2 is the released Semester 7 local academic deliverable. The owner approved and closed V3 Stages 1–5. The owner approved and closed the Verdant Atelier design foundation. The owner approved and closed B.1 public navigation and footers. The remaining global components await consolidated Section B owner review. See the [local showcase instructions](frontend/README.md#component-showcase). Hosted verification remains open. See the [V2 release record](ESTATEVISTA_V2_FINAL_RELEASE_REPORT.md) and [V3 roadmap](docs/v3/V3_ROADMAP_AND_SCOPE.md).

---

## Stack

| Layer | Technology |
|---|---|
| Frontend | HTML5, CSS3, vanilla JavaScript ES modules, Bootstrap 5.3.3 |
| Backend | Java 21+ (tested with 23), Spring Boot 4.x, Spring MVC |
| Security | Spring Security, Spring Session JDBC, CSRF, exact-origin CORS |
| Realtime | WebSocket + STOMP |
| Persistence | PostgreSQL 18, Spring Data JPA / Hibernate |
| Migrations | Flyway (V1–V25) |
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

Follow [Development setup](docs/DEVELOPMENT_SETUP.md) to migrate a dedicated PostgreSQL catalog and start the packaged application at `http://localhost:8080/`. Use the [data-seeding guide](docs/DATA_SEEDING_GUIDE.md) to add demonstration data.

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

The local Stage 5 completion report is `docs/validation/stage-5-report.md`. The initial Stage 1 backend run and its clean-cluster follow-up are recorded in the [Stage 1 disposition](docs/v3/V3_ROADMAP_AND_SCOPE.md#stage-1-disposition).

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
