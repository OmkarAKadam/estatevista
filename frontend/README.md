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

V3 Stages 1-5 and Sections A-F are approved and closed by the owner. Section F implements the nine Agent workspace pages using the approved Buyer shell, shared workflow patterns and Buyer/Agent messaging presentation; Agent-specific API contracts and role guards remain in their existing controllers. Its final property-table refinement and reusable action menu are recorded in the local-only [Section F property-table report](../docs/validation/v3-redesign-f-property-table-report.md). Section G implements all eleven Administrator workspace pages using the shared Verdant Atelier shell and existing role-specific workflows; it is pending owner visual/functional review. See the [V3 roadmap](../docs/v3/V3_ROADMAP_AND_SCOPE.md), [decision record](../docs/v3/V3_DECISION_RECORD.md#section-g-administrator-workspace-redesign), local-only [Section F execution report](../docs/validation/v3-redesign-f-report.md) and [Section G execution report](../docs/validation/v3-redesign-g-report.md). Sections H-I and Stages 9-10 have not started. Live backend, account/property persistence, Cloudinary, OpenFreeMap, cross-role messaging/STOMP, email/OAuth, packaging and hosted verification remain deferred integration obligations.

### Section H shared pages

The Profile and Notifications routes reuse the authenticated role-aware workspace shell and current API-backed modules. Profile identity now uses initials derived from the signed-in account name; account fields, Google linking, password entry, validation and role guards retain their existing contracts. Notifications retain the existing paging, unread filter, read actions, safe destination resolver and refresh event integration. The 404 uses the approved public navigation and compact footer with a lightweight responsive recovery composition. Section G was formally approved and closed by the owner when assigning Section H. The production page inventory is 41 HTML product pages; the two files under dev/ are development-only and excluded. Section H fixture and screenshot evidence is local under ignored docs/validation/v3-redesign-h/; Stage 9-10 integration and accessibility obligations remain open.

### Section H shared pages

The Profile and Notifications routes reuse the authenticated role-aware workspace shell and current API-backed modules. Profile identity now uses initials derived from the signed-in account name; account fields, Google linking, password entry, validation and role guards retain their existing contracts. Notifications retain the existing paging, unread filter, read actions, safe destination resolver and refresh event integration. The 404 uses the approved public navigation and compact footer with a lightweight responsive recovery composition. Section G was formally approved and closed by the owner when assigning Section H. The production page inventory is 41 HTML product pages; the two files under dev/ are development-only and excluded. Section H fixture and screenshot evidence is local under ignored docs/validation/v3-redesign-h/; Stage 9-10 integration and accessibility obligations remain open.
