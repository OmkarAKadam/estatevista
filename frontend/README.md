# EstateVista Frontend

Static HTML, CSS and vanilla JavaScript ES modules serve the public property catalogue and the buyer, agent and administrator workspaces. There is no build step. Spring Boot packages the frontend alongside the REST and WebSocket endpoints. Listings, people and contact details are fictional.

## Local development

Start the backend using [Development setup](../docs/DEVELOPMENT_SETUP.md). Open the packaged frontend at `http://localhost:8080/`, or run `node dev-server.mjs` from `frontend/` and open `http://localhost:5500/`. Both development origins need matching backend configuration. Use the packaged origin to verify the release routing and CSP.

## Project structure

| Path | Purpose |
|---|---|
| `*.html` | Public pages, account entry and error pages |
| `buyer/`, `agent/`, `admin/` | Role workspaces |
| `assets/css/` | Design tokens, shared components and page styles |
| `assets/js/` | API client, auth, catalogue, shared UI and workspace modules |
| `vendor/` | Pinned Bootstrap and STOMP assets and attributions |
| `tests/` | Node regression tests and optional browser checks |

Run `node --test tests/*.test.mjs` from `frontend/`. The [testing strategy](../docs/TESTING_STRATEGY.md#frontend-and-release-verification) covers browser verification.

## Documentation

- [UI/UX specification](../docs/UI_UX_SPECIFICATION.md) and [frontend architecture](../docs/SYSTEM_ARCHITECTURE.md#4-frontend-architecture)
- [API specification](../docs/API_SPECIFICATION.md) and [session policy](../docs/SECURITY_ARCHITECTURE.md#current-session-policy-and-verification-obligations)
- [Deployment guide](../docs/DEPLOYMENT_GUIDE.md) and [V3 roadmap](../docs/v3/V3_ROADMAP_AND_SCOPE.md)

V3 Stage 1 is approved and closed. Stage 2 is not started. Hosted behavior, broader browser/device coverage and genuine persisted BFCache restoration remain verification obligations.
