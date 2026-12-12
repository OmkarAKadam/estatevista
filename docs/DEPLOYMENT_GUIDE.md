# EstateVista Deployment and Operations Guide

> **Status: revised architecture approved for local preparation (Stage 9.3).**
> EstateVista has not been publicly deployed from this repository yet. This
> document describes the approved single-origin deployment topology, the
> configuration prepared in the repository, and the checks that must pass before
> a controlled manual promotion. It is not evidence that a deployment exists.

---

## V3 Stage 3.1 Google configuration

Google sign-in is optional. The runtime reads the following environment variables.

| Variable | Value |
|---|---|
| `GOOGLE_AUTH_ENABLED` | Defaults to `false`. Set `true` when Google sign-in is configured. |
| `GOOGLE_CLIENT_ID` | Required when enabled. Use the Google OAuth web-application client ID. |
| `GOOGLE_CLIENT_SECRET` | Required when enabled. Supply it through the process environment or deployment secret settings. |
| `GOOGLE_PUBLIC_BASE_URL` | Set the exact public origin for the packaged application, without a trailing slash, path, credentials, query or fragment. HTTPS is required outside loopback. When blank, the request origin must match an explicit `APP_CORS_ALLOWED_ORIGINS` entry and pass the same scheme and origin validation. |

In Google Cloud Console, configure the Google Auth Platform branding and audience, add authorized test users if the app is in testing, and create an OAuth **Web application** client. Under **Authorized redirect URIs**, enter the full callback for each environment. The client requests `openid email profile`. [Google's web application OAuth guide](https://developers.google.com/identity/protocols/oauth2/web-server)

| Environment | Base URL and authorized callback |
|---|---|
| Local packaged app | Set `GOOGLE_PUBLIC_BASE_URL=http://localhost:8080` and register `http://localhost:8080/login/oauth2/code/google`. Use `localhost` when opening the app. |
| Render blueprint hostname | If Render assigns `https://estatevista-api.onrender.com`, set that origin and register `https://estatevista-api.onrender.com/login/oauth2/code/google`. Use the actual assigned HTTPS hostname if it differs. The repository records no deployed production hostname. |

Set both the CORS and WebSocket origins to the application's public origin for the single-origin deployment. Use an explicit base URL behind a proxy and keep the production cookie Secure, HttpOnly and SameSite=Lax. A disabled instance starts without Google credentials. Startup fails with a sanitized configuration error when Google is enabled with invalid settings. Setting `GOOGLE_AUTH_ENABLED=false` takes effect after restart. Google-only buyers then need Google sign-in restored before they can authenticate.

## V3 Stage 3.2 transactional email

EstateVista sends transactional mail through Brevo's HTTP API. Configure a verified sender and an API key permitted to send transactional mail. Set the following values in the local process environment or the deployed service settings. [Brevo send API](https://developers.brevo.com/reference/send-transac-email)

| Variable | Value |
|---|---|
| `BREVO_ENABLED` | Defaults to `false`. Set `true` to enable email. |
| `BREVO_API_KEY` | Secret API key. Use the provider's transactional-send permission. |
| `BREVO_SENDER_NAME` and `BREVO_SENDER_EMAIL` | Display name and verified sender mailbox. |
| `CONTACT_RECIPIENT_EMAIL` | Fixed recipient for public Contact messages. |
| `EMAIL_PUBLIC_BASE_URL` | Exact application origin without a path or trailing slash. The local default is `http://localhost:8080`. Use the actual deployed HTTPS origin in production. |

Buyer activation, invitations and password recovery use the packaged `/activate.html` page. The email carries a one-time code separately from the clickable URL so rewriting or logging the link does not include the code. Privileged accounts remain inactive until the recipient chooses a password. The owner can reissue an invitation after a delivery failure. An authorized operator can still recover the platform owner's capability through the existing trusted-console workflow.

Brevo's HTTP 201 and a provider message identifier establish API acceptance. Confirm inbox receipt or check provider delivery events for delivery evidence. A provider outage, timeout, process restart or full local queue can leave a committed account pending. Use the activation resend or invitation reissue flow. Automatic retries are omitted because ambiguous requests may already have been accepted.

## 1. Approved architecture

The owner approved the following Stage 9.3 infrastructure direction for the
portfolio and internship demonstration:

| Component | Direction |
|---|---|
| Budget | Zero recurring hosting cost |
| Purpose | Portfolio and internship demonstration |
| Frontend | Served by Spring Boot |
| Backend | Render Free Web Service |
| Database | Neon Free PostgreSQL |
| Media | Cloudinary Free |
| Domain | Render-provided HTTPS subdomain |
| Architecture | Single-origin frontend, REST and WebSocket |
| Runtime | Java 21 on Linux |
| Packaging | Docker |
| CI/CD | GitHub Actions |
| Deployment | Controlled manual promotion |
| Account activation | Secure operator-based workflow |
| Data | Synthetic demonstration data |

This approval authorizes feasibility assessment and reversible local
preparation. It does not authorize paid services, external account creation,
public deployment or security compromises.

---

## 2. Same-origin routing

The approved topology serves the static frontend, the REST API and the WebSocket
endpoint from a single origin:

- Frontend pages and static assets: packaged into the Spring Boot executable
  JAR under `BOOT-INF/classes/static` (Maven resources plugin execution
  `package-frontend-static-resources`).
- REST: same origin, relative path `/api/v1` (or an absolute same-origin URL
  ending in `/api/v1`).
- WebSocket: same origin, path `/ws` (derived as `wss://<host>/ws`).

Frontend runtime configuration (`frontend/assets/js/core/config.js`) resolves:

- Local development (page hostname is `localhost` / `127.0.0.1`) to the API on
  port 8080.
- Hosted same-origin deployments to the page origin when
  `window.ESTATEVISTA_CONFIG.apiBaseUrl` is blank, or to an explicit absolute
  API origin otherwise.

The packaged site can use the default shared-origin paths. If explicit runtime values are required, load a same-origin script permitted by CSP before the modules and set `window.ESTATEVISTA_CONFIG`. Use HTTPS for an explicit hosted `apiBaseUrl` ending in `/api/v1` and WSS for the hosted `webSocketUrl` ending in `/ws`. Keep credentials, queries and fragments out of these public values.

Security boundary:

- Public GET page routes (`/`, `/index.html`, root-level pages and packaged role workspace documents)
  and static asset prefixes (`/assets/**`, `/css/**`, `/js/**`, `/images/**`,
  `/vendor/**`) are permitted without a session for the hosted same-origin
  frontend.
- Every protected REST route, the WebSocket handshake path and non-exposed
  Actuator path remains behind the deny-by-default security policy.
- Static permit patterns never match `/api/**`, `/actuator/**`, `/ws` or `/error`.

---

## 3. Runtime configuration

Required environment variable names (values are owner-supplied; no secret
values are committed):

| Variable | Example / required value |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `prod` |
| `SERVER_PORT` | hosting port (Render injects `PORT`) |
| `DB_URL` | `jdbc:postgresql://<neon-host>/estatevista?sslmode=require` |
| `DB_USERNAME` | owner-provided |
| `DB_PASSWORD` | owner-provided |
| `DB_POOL_SIZE` | `5` |
| `FORWARD_HEADERS_STRATEGY` | `native` |
| `SESSION_COOKIE_SECURE` | `true` |
| `APP_CORS_ALLOWED_ORIGINS` | exact hosted origin, e.g. `https://<render-subdomain>` |
| `APP_WEBSOCKET_ALLOWED_ORIGINS` | exact hosted origin |
| `CLOUDINARY_ENABLED` | `true` with owner-provided credentials |
| `CLOUDINARY_CLOUD_NAME` | owner-provided |
| `CLOUDINARY_API_KEY` | owner-provided |
| `CLOUDINARY_API_SECRET` | owner-provided |

Local template: `backend/.env.example`.

Production profile (`backend/src/main/resources/application-prod.yml`) has no
fallbacks for the database or origin values; startup fails rather than silently
allowing development origins.

---

## 4. Docker and Render configuration

- `backend/Dockerfile`: multi-stage build (Maven 3.9 / Eclipse Temurin 21 →
  Eclipse Temurin 21 JRE), copies the frontend sources into the build context,
  packages the JAR, exposes port 8080, sets `SPRING_PROFILES_ACTIVE=prod`,
  memory ceiling (`-XX:MaxRAMPercentage=75.0`), graceful shutdown and binds to
  `${PORT:-8080}`.
- `render.yaml`: Render Blueprint declaring only the free web service
  (`runtime: docker`, `plan: free`, `dockerfilePath: backend/Dockerfile`,
  `healthCheckPath: /api/v1/health`, `autoDeployTrigger: off`,
  `maxShutdownDelaySeconds: 120`) with environment variables (no secret values).
  No `databases:` block is declared: the approved database is external
  Neon Free PostgreSQL 18, supplied via `DB_URL` / `DB_USERNAME` / `DB_PASSWORD`.

---

## 5. Database

- Target engine: PostgreSQL 18 (Neon Free).
- Require encrypted connections and appropriate hostname verification
  with the JDBC client configured for TLS and server identity verification using the approved connection parameters.
- Evaluate direct versus pooled database connections; keep pool size within
  free-tier limits.
- Preserve Spring Session JDBC and Flyway behavior.

---

## 6. Media

- Cloudinary Free: signed server-side uploads, native WebP processing,
  transformations, delivery, deletion and cleanup, outbox retries and provider
  failure handling.

---

## 7. Deployment, maintenance, rollback and owner operations

- Deployment: controlled manual promotion; automatic production promotion is
  disabled (`autoDeployTrigger: off`).
- Single serving instance: Render Free supports a single instance; the approved
  procedure keeps one serving JVM and does not configure additional replicas.
- Measure free-tier cold start as part of hosted verification.
- Rehearse the packaged `owner-operator bootstrap|recover|reissue` commands from a trusted interactive execution environment with approved database access. Use the [owner controls](SECURITY_ARCHITECTURE.md#stage-84-privileged-account-controls) and record the authorized recovery procedure.
- Graceful shutdown: Render sends SIGTERM and waits (`maxShutdownDelaySeconds`);
  Spring Boot performs graceful shutdown.

---

## 8. Rate-limit and security runtime behaviour (unchanged)

- Public reads: bounded timeouts, single controlled retry, 429 never
  automatically retried, `Retry-After` honoured as absolute cooldown expiry,
  60-second fallback when inaccessible.
- Backend exposes `X-CSRF-TOKEN` and `Retry-After` to the approved exact origin.

---

## 9. Custom 404 behavior

`404.html` uses root-relative paths for local resources and links; verified with
a local server emulating custom-404 behaviour. Production verification on the
new topology is pending.

---

## 10. Post-deployment verification checklist (hosted, pending)

### Pages and navigation
- [ ] Homepage loads at `/` and `/index.html`.
- [ ] Primary navigation works from every page.
- [ ] Property listing and detail flows work.
- [ ] 404 page served for unmatched routes with 404 status.

### Listing and detail behaviour
- [ ] Filters, sorting, gallery, related listings work.

### Contact form
- [ ] Client-side validation only; no network request.

### Visual and runtime checks
- [ ] Pages checked at mobile/tablet/desktop widths; no horizontal overflow.
- [ ] Locally vendored Bootstrap and fonts load under CSP.

### Platform checks
- [ ] HTTPS active; site does not redirect to insecure URL.
- [ ] Cache headers appropriate for static content.
- [ ] Final deployment URL added to `README.md`.

### Security checks (P-12 hosted gates)
- [ ] Host-only Secure HttpOnly session cookies; SameSite policy.
- [ ] Session-bound CSRF; exact-origin WebSocket authorization.
- [ ] Trusted forwarded-header handling.
- [ ] Rate limiting and Retry-After behavior.
- [ ] Audit integrity and sensitive-data redaction.
- [ ] Restricted health and management endpoints.

---

## 11. Rollback

1. Confirm the rollback artifact is compatible with the applied schema. Stop the current JVM from serving protected traffic before bringing the previous artifact online. Recheck health, session boundaries, REST and WebSocket routing.
2. Database: Flyway migrations are forward-only; downgrade is not provided.
3. Media: deletion outbox handles provider-side cleanup.

---

## 12. Free-tier constraints

Verify current provider limits and platform capabilities before approval. Rehearse cold start, memory use, database pool limits, media usage and the operator workflow on an equivalent environment. Keep PostgreSQL and uploaded media on external providers because the application container is disposable.

## 13. Owner actions required before any public deployment

1. Create/confirm Render account and free resources (web service, Neon free
   Postgres). No external provisioning is performed by this repository.
2. Supply owner-provided values for `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`,
   `APP_CORS_ALLOWED_ORIGINS`, `APP_WEBSOCKET_ALLOWED_ORIGINS`,
   `CLOUDINARY_*` as Render environment variables.
3. Confirm the single origin host (`https://<subdomain>`).
4. Approve controlled manual promotion procedure.

---

## 14. Out of scope

- Paid services, external account creation, public deployment, automatic
  production promotion, frontend redesign, optional feature development.

## Hosted production security acceptance

P-12 remains open. Run these checks on isolated hosted staging after owner authorization. Record the exact hostname, proxy configuration, responsible operators and residual decisions. Public promotion requires separate authorization. Exercise allowed-origin CORS header exposure in a separately configured browser test when the split development origin is in use.

| Gate | Hosted verification and release evidence |
|---|---|
| Hostnames and TLS | Record the shared HTTPS site and API origin and the direct `wss://<api-host>/ws` endpoint. Verify browser trust, hostname, chain, expiry, redirect and renewal behavior. Rehearse reverting invalid proxy or certificate configuration. |
| Runtime frontend | Pin the final Verdant Atelier revision. Verify the frontend resolves the shared origin and `/api/v1` before modules load. Verify WSS derivation or its explicitly configured equivalent. Exercise credentialed requests on all protected pages. |
| Session and CSRF | Verify the API sets a host-only, Secure, HttpOnly cookie with approved SameSite and path attributes. Check credentialed same-origin requests, session-bound CSRF exchange and rotation, exact Origin/Referer validation, rejection of stale credentials and logout expiration matching issuance. The same-name cookie on other scopes and unrelated sessions must survive logout. |
| CORS response headers | From the application origin, verify JavaScript can read `X-CSRF-TOKEN` and the live limiter's `Retry-After`. Verify the recovery window and a subsequent successful call. Verify the unapproved origin does not receive credentialed access. |
| Trusted proxy and rate limits | Define the authorized proxy hops and prevent direct bypass of their forwarding policy. Verify effective remote address, scheme and address isolation from approved ingress. Confirm rate buckets and `Retry-After` behind the actual proxy without exposing forwarded headers or security credentials in evidence. |
| WebSocket | Verify direct WSS upgrade, exact origin and session-bound CSRF on CONNECT, denied role/origin cases, reconnect and idle timeouts with the deployed proxy. Verify final dispatch, logout/expiry/revocation closure and preservation of unrelated connections. |
| Single serving JVM | Disable scaling and automatic promotion. Prove the old JVM has stopped serving and releasing protected socket traffic before its replacement accepts requests, during deploy, maintenance and rollback. Record timestamps/process evidence and plan a maintenance window. Never infer non-overlap from replica count alone. |
| Health and metrics | Use authorized probes. Verify minimal public health responses, no public operational details or metrics and restricted diagnostic access. Check service health, database use, timeouts and abnormal revocation/denial rates after release or rollback. |
| Audit and recovery | Record credential-safe evidence for successful login, role and owner changes, expiry, rate limits, and rollback. Protect historic lifecycle revision events. Confirm the selected restore procedure and production owner rehearsal under the separately approved runbooks. |

## Stage 5.1 and historical coordinate upgrades

For environments still below V25, run the historical property-coordinate query documented in [Database Design](DATABASE_DESIGN.md#v3-stage-41-property-coordinates). It must return zero rows. Use a verified source and owner-authorized data correction for any incompatible row. Separately run normal Flyway validation to verify applied migration history and checksums. V26 through V28 add visits, reports and professional profile settings. Stage 5.1 uses the existing single-origin configuration.
