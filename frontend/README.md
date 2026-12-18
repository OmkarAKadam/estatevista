# EstateVista Frontend

Static HTML, CSS and vanilla JavaScript ES modules serve the public property catalogue and the buyer, agent and administrator workspaces. There is no build step. Spring Boot packages the frontend alongside the REST and WebSocket endpoints. Listings, people and contact details are fictional.

## Local development

Start the backend using [Development setup](../docs/DEVELOPMENT_SETUP.md). Open the packaged frontend at `http://localhost:8080/`, or run `node dev-server.mjs` from `frontend/` and open `http://localhost:5500/`. Both development origins need matching backend configuration. Use the packaged origin to verify the release routing and CSP.

## Component showcase

Run `node frontend/dev-server.mjs` from the repository root, or `node dev-server.mjs` from this directory. Open [Verdant Atelier Design Foundation](http://localhost:5500/dev/design-foundation.html). The showcase uses the same application assets and runs without an API connection. See the [V3 decision record](../docs/v3/V3_DECISION_RECORD.md#5-verdant-atelier-frontend-foundation) for the shared class and token reference.

## Public navigation and footer

Edit the shared markup in `dev/sync-public-chrome.mjs` and run `node frontend/dev/sync-public-chrome.mjs` from the repository root. Review the resulting HTML with `node --test tests/public-chrome.test.mjs` from `frontend/`. The checked-in HTML provides static navigation and footer links. The public enhancement in `assets/js/auth/public-navigation.js` uses the existing auth bootstrap and state. See the [V3 decision record](../docs/v3/V3_DECISION_RECORD.md#b1-public-navigation-and-footer) for the component variants and behavior.

## Project structure

| Path | Purpose |
|---|---|
| `*.html` | Public pages, account entry and error pages |
| `dashboard/{buyer,agent,admin}/` | Role workspaces |
| `assets/css/` | Design tokens, shared components and page styles |
| `assets/js/` | API client, auth, catalogue, shared UI and workspace modules |
| `vendor/` | Pinned Bootstrap, MapLibre, STOMP, local font assets and attributions |
| `dev/` | Local setup check and component showcase, outside the production resource allowlist |
| `tests/` | Node regression tests and optional browser checks |

Run `node --test tests/*.test.mjs` from `frontend/`. The [testing strategy](../docs/TESTING_STRATEGY.md#frontend-and-release-verification) covers browser verification.

## Documentation

- [UI/UX specification](../docs/UI_UX_SPECIFICATION.md) and [frontend architecture](../docs/SYSTEM_ARCHITECTURE.md#4-frontend-architecture)
- [API specification](../docs/API_SPECIFICATION.md) and [session policy](../docs/SECURITY_ARCHITECTURE.md#current-session-policy-and-verification-obligations)
- [Deployment guide](../docs/DEPLOYMENT_GUIDE.md) and [V3 roadmap](../docs/v3/V3_ROADMAP_AND_SCOPE.md)

Stages 1-5 are approved and closed. The consolidated Stages 6-8 frontend programme delivered Sections A-I across the Verdant Atelier foundation, public pages, authentication, Buyer/Agent/Administrator workspaces, Profile, Notifications and branded 404. Sections A-H development scopes are approved and closed; Section I is implemented and awaits final owner acceptance with the consolidated programme. The original Stage 6, 7 and 8 identifiers remain in the [V3 roadmap](../docs/v3/V3_ROADMAP_AND_SCOPE.md). The 41-page inventory excludes the two development-only HTML pages. The final report and browser/package evidence are local and Git-ignored under `docs/validation/`. Stage 9.1 has executed the full frontend suite (169/169), backend regression, Flyway/database/seeder checks, direct HTTP and Newman workflows, and packaged-runtime security checks; the results were accepted and formal approval remains pending. Live persistence, notification/WebSocket delivery, external integrations, hosted deployment, cross-browser/device and application-wide accessibility checks remain Stage 9-10 obligations.

### Section H and I evidence

Section H Profile, Notifications and 404 implementation is in `a77d148d26a5f7248fd2f2c54d7cb015f7433eb5`; its development closure and checkpoint are recorded in `fe78445d07525822d6bbb34e30342ffda9c6e70b`. Section I required no additional product source changes. The final regression, browser fixture results, 41-page inventory and production JAR evidence are in `docs/validation/v3-stage-6-8-final-report.md`. Stage 9.1 re-ran the frontend suite and verified the fresh production JAR/source parity at `docs/validation/v3-stage-9/stage-9.1/`. Section I and consolidated Stages 6-8 await final owner acceptance; Stage 9.1 verification is complete, its results were accepted, and formal approval remains pending.
