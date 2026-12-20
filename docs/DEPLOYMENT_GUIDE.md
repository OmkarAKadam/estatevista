# EstateVista Deployment and Operations Guide

## Stage 10 deployment foundation (hosted verification pending)

This is the chronological procedure for the approved personal demonstration
deployment. The application remains a single-origin Spring Boot Docker service
on Render, with PostgreSQL on Neon. Vercel is unnecessary: splitting static
pages from the API would add cross-origin cookies, CSRF, OAuth, CSP and WSS
configuration without providing a needed capability. Do not put this Hobby
project on Vercel for commercial use.

### Provider limits and design decision

Use the Render Free Docker Web Service and Neon Free project only after checking
the account's remaining quota in its dashboard. Render's free service has 512
MB RAM, 0.1 CPU, a shared 750 monthly instance-hour pool, sleeps after 15 idle
minutes and typically wakes in about a minute; it has no shell or one-off jobs
and loses local files on restart/redeploy. It supports HTTPS and WebSockets.
Neon quotas and plan terms can change; confirm the current plan in the account.
Do not rely on a free-tier database for durable backups. Cloudinary Free has 25
monthly credits shared by transformations, storage and bandwidth. Brevo
quotas/sender rules also vary by account. No provider allocation is assumed
available. Sources: [Render Free](https://render.com/docs/free),
[Neon plans](https://neon.tech/pricing), [Cloudinary billing](https://cloudinary.com/documentation/billing_and_plans),
[Brevo pricing](https://www.brevo.com/pricing/), [Google OAuth](https://developers.google.com/identity/protocols/oauth2/web-server),
[OpenFreeMap](https://openfreemap.org/), [Vercel Hobby terms](https://vercel.com/legal/terms).
The free arrangement is suitable only as a best-effort personal demonstration,
not a production service with availability or recovery guarantees.

### Create the database and web service

1. Once the intended revision is available on GitHub main, create a Neon Free
   project at https://console.neon.tech/ with PostgreSQL 18 near the Render
   region. Under Roles create `estatevista_app` with a generated password.
   Under Databases create `estatevista_showcase` owned by this role so Flyway
   can create schema objects. Use a dedicated project and branch.
2. Choose **Connect**, the intended branch, database and role. Disable pooling.
   Use the exact direct host in the JDBC URL below, without user info or extra
   parameters. Keep the password separate. The Java trust store verifies the CA
   and verify-full checks the hostname. Fix trust or endpoint errors at source.
   See [pgJDBC SSL](https://jdbc.postgresql.org/documentation/ssl/) and
   [Neon transport security](https://neon.com/docs/connect/connect-securely).
   Use direct connections for Flyway, the operator and the small Hikari pool.

   `jdbc:postgresql://HOST:5432/estatevista_showcase?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory&connectTimeout=10`

3. In Render at https://dashboard.render.com/, choose **New > Web Service**,
   connect the GitHub repository, select `main`, runtime **Docker**, root
   directory left blank (repository root), Dockerfile path `backend/Dockerfile`, and instance **Free**.
   The build context must be repository root because the Dockerfile copies
   `frontend/`. Do not add a disk. Use the assigned `https://NAME.onrender.com`
   URL as the public origin. The image listens on Render's `PORT`.
4. Set Render variables in **Environment** as below. Required: `DB_URL`,
   `DB_USERNAME`, `DB_PASSWORD`, `APP_CORS_ALLOWED_ORIGINS`,
   `APP_WEBSOCKET_ALLOWED_ORIGINS`, `GOOGLE_PUBLIC_BASE_URL`,
   `EMAIL_PUBLIC_BASE_URL`, and `SPRING_PROFILES_ACTIVE=prod`.
   Set both allowed-origin values and both public URLs to the exact Render
   origin, without trailing slash. Optional integration credentials can remain
   disabled/blank until ready. Set health check path `/actuator/health/readiness`.
5. Google Cloud Console > Google Auth Platform: configure branding, audience,
   authorized domains you control,
   and consent-screen publishing/testing. Create/reuse a Web application OAuth
   client and register `https://NAME.onrender.com/login/oauth2/code/google`.
   Enter its ID and secret in Render, set `GOOGLE_AUTH_ENABLED=true`, then
   redeploy. Verify login and account linking without changing existing roles.
6. Brevo dashboard: verify a sender/domain, create a transactional API key,
   and set `BREVO_ENABLED=true`, `BREVO_API_KEY`, `BREVO_SENDER_NAME`,
   `BREVO_SENDER_EMAIL`, `CONTACT_RECIPIENT_EMAIL`. Set
   `EMAIL_PUBLIC_BASE_URL` to the Render origin. Exercise activation, recovery,
   invitation and contact delivery; API acceptance is not inbox delivery.
7. Cloudinary Console: use the approved account and a dedicated EstateVista
   folder/prefix. Generate a media ID once with PowerShell
   `[guid]::NewGuid().ToString("N")` and save it. Set
   `CLOUDINARY_FOLDER=estatevista/showcase-<media-id>`. Set `CLOUDINARY_ENABLED=true`, cloud name, API key and secret
   in Render. Check remaining credits first. Do not upload until the dataset
   dry run and image license/ownership inventory are ready.
8. Deploy and wait for `/actuator/health/readiness` to return HTTP 200. Render
   Free has no shell/one-off command, so never plan provisioning there.

### Environment variable reference

| Exact variable | Required | Where / purpose |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | yes | Render: `prod` |
| `PORT` | platform | Render supplies it; Docker maps it to Spring port |
| `DB_URL` | yes | Render JDBC URL with Neon TLS; local seeder uses direct-host URL |
| `DB_USERNAME`, `DB_PASSWORD` | yes | Render Neon app role; local seeder process for seed run |
| `DB_POOL_SIZE` | optional | Render, default 5 in prod; keep small for one instance |
| `APP_CORS_ALLOWED_ORIGINS`, `APP_WEBSOCKET_ALLOWED_ORIGINS` | yes | Render exact public origin, no wildcard |
| `SESSION_COOKIE_SECURE` | profile | prod profile sets secure cookie; do not override insecurely |
| `FORWARD_HEADERS_STRATEGY` | profile | prod profile uses native proxy headers |
| `GOOGLE_AUTH_ENABLED` | optional | Render, `true` only after OAuth setup; defaults false |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `GOOGLE_PUBLIC_BASE_URL` | conditional | Render Google client; origin exact |
| `BREVO_ENABLED`, `BREVO_API_KEY`, `BREVO_SENDER_NAME`, `BREVO_SENDER_EMAIL`, `CONTACT_RECIPIENT_EMAIL`, `EMAIL_PUBLIC_BASE_URL` | conditional | Render Brevo HTTP API and public origin |
| `CLOUDINARY_ENABLED`, `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` | conditional | Render dashboard and local masked prompts |
| `CLOUDINARY_FOLDER`, `CLOUDINARY_TIMEOUT_SECONDS` | required prefix, optional timeout | Same prefix on Render and workstation, timeout defaults to 10 seconds |
| `SEED_ADMIN_PASSWORD`, `SEED_AGENT_PASSWORD`, `SEED_BUYER_PASSWORD` | local one-time only | Generated unique account passwords; set in a temporary PowerShell process environment, never Render |
| `SEED_IMAGE_DIR` | conditional local | Licensed source images grouped by subtype for `--images` |
| `SERVER_PORT` | local only | Local default 8080; Render uses `PORT` |
| `TEST_DB_URL`, `TEST_DB_USERNAME`, `TEST_DB_PASSWORD` | test only | Disposable test cluster only |

### Safe Full 100-property initialization

Use the matching checkout on a trusted Windows workstation with Java 21+, Maven
3.9 and Windows PowerShell 5.1+. Normal web startup runs Flyway and never seeds.
Keep the service out of public use. After initial migration, suspend the
service during provisioning so no registrations, other writes or maintenance
jobs race the seed. Verify the selected branch in Neon **Connect**, then run
this in **SQL Editor** with the same role and database. Expect the dedicated
catalogue and role, 28 successful versioned migrations through 28 and zero
users and properties on first use.

~~~sql
select current_database(), current_user,
       (select count(*) from flyway_schema_history where success and version is not null) as applied,
       (select max(version::integer) from flyway_schema_history where success) as latest,
       (select count(*) from users) as users, (select count(*) from properties) as properties;
~~~

1. In a password manager generate and save **three different random passwords**
   of 32 printable ASCII characters without spaces. Use the entries for
   `seed.admin@estatevista.local`, `seed.agent@estatevista.local` and
   `seed.buyer@estatevista.local` respectively. The new administrator receives
   PLATFORM_OWNER in the same transaction. Keep that password private. Do not
   separately bootstrap another owner. Seed mailboxes are fictional and cannot
   receive recovery mail. Keep the trusted owner recovery procedure available.
2. Prepare exactly three licensed JPG, PNG or WebP files in each of nine
   directories directly inside the image root. Name the directories
   `Apartment`, `Villa`, `Independent House`, `Penthouse`, `Office Space`,
   `Retail Shop`, `Showroom`, `Warehouse` and `Commercial Plot`. Keep files
   unchanged throughout. Confirm capacity for 270 sanitized uploads and delivery.
3. Use the same Cloudinary product environment and media ID as Render. Verify
   the new public ID prefix is empty before first use. Run from repository root.
   Replace the placeholders with the direct endpoint hostname alone, cloud
   name, saved 32-character media ID and actual local directory.

~~~powershell
mvn -B -f backend/pom.xml clean package -DskipTests
if ($LASTEXITCODE -ne 0) { throw 'Build failed' }
$target = @{
    NeonHost = '<direct-host-from-Neon-Connect>'
    CloudName = '<cloud-name>'
    MediaId = '<saved-media-id>'
    ImageRoot = 'D:\EstateVistaLicensedImages'
}
.\backend\scripts\provision-showcase.ps1 @target
~~~

The script prompts privately for database and Cloudinary credentials. The
non-web `showcase` process uses a read-only connection for preview, validates
Flyway checksums and checks the connected role, URL, catalogue and input
counts. It writes the planned public IDs under
`%LOCALAPPDATA%\EstateVista\showcase\<cloud>-<media-id>.txt`. Expect DRY RUN,
100 projected properties, 90 published, 10 draft and zero uploads. Preview
does not test provider credentials or decode every file. Stop on a blocker.
After checking the destination, run in the same PowerShell window.

~~~powershell
.\backend\scripts\provision-showcase.ps1 @target -Apply
~~~

This repeats preview. Compare the displayed host against the intended project
and branch independently, then enter the exact confirmation phrase and the
three saved passwords at the masked prompts. Allow the process to finish.
It runs only the fixed image-enabled Full plan. Email and maintenance workers
are disabled. The ordinary `prod` seeder prohibition stays in force. Keep
`SHOWCASE_HOST`, `SHOWCASE_CONFIRM_HOST`, `SHOWCASE_MANIFEST` and all
`SEED_*` variables local to the script. Never use `--refresh` for initialization.

Expect APPLIED, three accounts, 100 listings, 270 new images and the interaction
totals below. Verify in Neon before reopening traffic.

~~~sql
select c.name, count(*) from properties p join property_categories c on c.id=p.category_id group by c.name;
select status, count(*) from properties group by status;
select count(*), count(distinct storage_public_id), count(distinct property_id)
from property_images where storage_provider='CLOUDINARY';
select (select count(*) from favorites), (select count(*) from inquiries),
       (select count(*) from conversations), (select count(*) from messages),
       (select count(*) from notifications);
select storage_public_id from property_images order by storage_public_id;
~~~

Expect 65 residential and 35 commercial, 90 published and 10 draft,
270/270/90 for media and 20/15/8/80/30 for interactions. Compare the exported
ID set to the saved manifest and Cloudinary. Resume Render, verify readiness,
owner access, sample listings and images. Preserve the inventory privately.

**Interrupted runs.** Keep traffic suspended and wait for the process and
transaction to end. Check the database first. A completed run reuses stable
IDs, credentials and images on an immediate retry. Once real activity starts,
retire provisioning. A failed transaction rolls back rows. The seeder attempts
to delete newly uploaded images on an in-run exception, but crashes, timeouts
and commit errors can leave remote assets. The planned list alone does not
prove ownership. Match it to the previously empty prefix, provider creation
times, account and remaining database references. Remove only confirmed
unreferenced uploads from this attempt in Cloudinary, then retry with identical
inputs after the prefix is clear. Stop on ambiguous ownership, mixed state or
checksum mismatch. Never clear the database, overwrite assets or repair history.

### Hosted acceptance and operations

Use the checklist at the end of this guide after deployment. Include catalogue,
search, map attribution/geolocation, Google sign-in/linking, activation and
recovery, buyer favorites/inquiries/visits, agent management, administrator
publication/assignment, media, chat/notifications, contact mail, mobile layout,
secure cookie, WSS, cold start, readiness, and persistence after restart. Use
only fictional accounts and data; avoid sending mail to third parties.

For every deployment inspect Render build/runtime logs and `/actuator/health`,
`/actuator/health/liveness`, `/actuator/health/readiness`. If cold start fails,
allow the documented wake period then inspect sanitized startup logs. If memory
is exceeded, capture Render memory evidence and assess paid/non-free alternatives
before changing JVM settings. If Flyway fails, stop; inspect migration error and
schema history before any retry. Never manually edit Flyway history.

Back up Neon from a trusted workstation using `pg_dump` with a password prompt
or `PGPASSFILE` protected by Windows ACLs; do not put passwords in the command:

```powershell
$env:PGSSLMODE = 'verify-full'
$env:PGSSLROOTCERT = 'system' # PostgreSQL 18 client with trusted system roots
pg_dump --format=custom --no-owner --no-acl --host=DIRECT_NEON_HOST --username=estatevista_app --dbname=estatevista_showcase --file=estatevista-YYYYMMDD.dump
pg_restore --list .\estatevista-YYYYMMDD.dump
```

Restore only to a separate disposable database first (`createdb`, then
`pg_restore --no-owner --no-acl --dbname=estatevista_restore ...`). Verify
application compatibility before considering recovery. Render rollback only
restores an application image; it does not reverse Flyway migrations. Review
migration compatibility before rollback. Rotate provider secrets in their
dashboards and redeploy. Free allocations, availability, backups and quotas
must be checked in each dashboard; no hosted backup/restore or rollback has
been executed as part of repository preparation.

> **Status: Stage 10 local preparation.**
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

Use the environment variable reference above. The [template](../backend/.env.example)
includes shared tuning defaults. Set the two origins identically. The container
uses native proxy headers and Secure, HttpOnly, SameSite=Lax cookies. Keep
traffic behind Render TLS and verify proxy handling at hosted acceptance.
Hikari defaults to five connections, zero minimum idle, no keepalive, a 30 s
acquisition timeout and 5 s validation timeout. Database probes and scheduled
jobs can wake Neon even when user traffic is low.

Production profile (`backend/src/main/resources/application-prod.yml`) has no
fallbacks for the database or origin values; startup fails rather than silently
allowing development origins.

---

## 4. Docker and Render configuration

- `backend/Dockerfile`: multi-stage build (Maven 3.9 / Eclipse Temurin 21 →
  Eclipse Temurin 21 JRE), copies the frontend sources into the build context,
  packages the JAR, exposes port 8080, sets `SPRING_PROFILES_ACTIVE=prod`,
  heap ceiling (`-XX:MaxRAMPercentage=40.0`), graceful shutdown and binds to
  `${PORT:-8080}`. Java runs as UID/GID 10001 with an ephemeral writable
  /tmp. The heap target leaves room for class metadata, native codecs, stacks
  and JIT. The 512 MiB limit still needs Linux verification, especially with
  concurrent or high-resolution uploads. Use modest demonstration images.
- `render.yaml`: Render Blueprint declaring only the free web service
  (`runtime: docker`, `plan: free`, `dockerfilePath: backend/Dockerfile`,
  `healthCheckPath: /actuator/health/readiness`, `autoDeployTrigger: off`,
  `maxShutdownDelaySeconds: 120`) with environment variables (no secret values).
  No `databases:` block is declared: the approved database is external
  Neon Free PostgreSQL 18, supplied via `DB_URL` / `DB_USERNAME` / `DB_PASSWORD`.

---

## 5. Database

- Target engine: PostgreSQL 18 (Neon Free).
- Require encrypted connections and appropriate hostname verification
  with the JDBC client configured for TLS and server identity verification using the approved connection parameters.
- Use direct connections with the small production pool described above.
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
