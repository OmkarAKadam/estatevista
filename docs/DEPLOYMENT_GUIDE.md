# EstateVista deployment and operations guide

Start from the verified GitHub main commit. **Hosted acceptance is pending.** One Render Free Docker service serves the frontend, REST, sessions, Google callback and STOMP at the same HTTPS origin. Neon stores PostgreSQL data and Cloudinary stores images. Follow the quick-start in order for a fresh installation. Values in angle brackets are placeholders. For an existing service, use [operations](#9-operations-and-recovery).

[Budget and build](#1-check-the-budget-and-the-exact-release-revision) · [Neon](#2-create-the-isolated-neon-database) · [Images](#3-reserve-media-and-prepare-the-27-source-files) · [Migrations](#4-initialize-the-empty-schema-with-public-traffic-excluded) · [Full provisioning](#5-provision-the-full-dataset-from-windows) · [Render](#6-create-the-render-service-manually) · [Integrations](#7-configure-integrations-and-start-the-application) · [Variables](#environment-variable-reference) · [Acceptance](#8-hosted-acceptance-checklist) · [Backup](#backup-and-restore-rehearsal) · [Security](#production-security-review)

## Owner quick-start

The repository is prepared for local use and manual deployment. Hosted deployment, hosted security acceptance and owner release approval remain pending. Use the numbered sections below for the exact commands, credential prompts, isolation checks and recovery instructions. Keep the application on one Render origin. Do not deploy a separate frontend to Vercel.

1. Compare GitHub main with the full SHA in the owner handoff. Check out that revision and confirm a clean tree.
2. Check remaining free quotas, payment settings and reset dates on every provider account.
3. Prepare 27 licensed files, three per [subtype](#3-reserve-media-and-prepare-the-27-source-files).
4. Create the isolated Neon Free PostgreSQL 18 project in Singapore.
5. Create `estatevista_app` and make it the owner of `estatevista_showcase`.
6. Copy the direct endpoint and construct the [verified TLS URL](#2-create-the-isolated-neon-database).
7. Reserve and save a unique Cloudinary media ID and confirm the prefix is empty.
8. Build and hash the JAR locally from the confirmed checkout using the commands in step 1 below.
9. Apply Flyway V1–V28 via [loopback initialization](#4-initialize-the-empty-schema-with-public-traffic-excluded).
10. Stop that JVM and verify the database identity, schema and empty user and listing tables.
11. Run the [Full preview](#safe-full-100-property-initialization) from Windows. Review the proposed accounts, listings and asset inventory.
12. Apply the Full dataset only after checking the repeated preview and typing the exact destination confirmation.
13. Reconcile 100 properties (65 residential, 35 commercial, 90 published, 10 drafts), interactions and 270 Cloudinary IDs.
14. Create the [Render Free Docker Web Service](#6-create-the-render-service-manually) manually in Singapore.
15. Copy the assigned HTTPS origin exactly.
16. Configure Google’s callback and Brevo sender, delivery and contact settings.
17. Set the [Render variables](#environment-variable-reference) including the matching media prefix and exact origins.
18. Deploy the verified main SHA with auto-deploy off and check the active commit.
19. Complete the [hosted checklist](#8-hosted-acceptance-checklist), including the single-serving-JVM gate and recovery rehearsal.
20. Report sanitized results, exceptions and SHA to the owner for final approval. Keep Stage 10 and V3 open and leave tagging and publication for separate authorization.

## 1. Check the budget and the exact release revision

Official documentation reviewed **20 December 2026**. This is feasible for an intermittent personal demonstration with downtime. Free capacity and reliable delivery are conditional. Check each account’s plan, existing usage, payment method and next reset before starting. Use only Free/Hobby resources. Decline trials, paid recovery, add-ons and automatic top-ups. If an existing workspace can bill overages without a hard stop, use a separate eligible free workspace without a payment method or pause. Do not assume a billing alert caps spending.

| Provider | Allowance, restrictions and action |
|---|---|
| [Render Free](https://render.com/docs/free) · [compute](https://render.com/docs/compute-plans) · [bandwidth](https://render.com/docs/outbound-bandwidth) · [builds](https://render.com/docs/build-pipeline) | 512 MB, 0.1 CPU, 750 running hours per workspace/month. Current Hobby includes 5 GB outbound and 500 pipeline minutes monthly. Check Billing for legacy differences. Overage can bill automatically ($0.15/GB, $5 per 1,000 build minutes). Without payment, expect suspension or blocked builds. Excess external traffic can also trigger suspension. No persistent disk, shell or one-off jobs. SMTP ports are restricted. [Docker](https://render.com/docs/docker) and [WebSockets](https://render.com/docs/websocket) are supported. After 15 minutes without inbound HTTP or socket messages, expect sleep and roughly a minute to wake, possibly longer. Redeploys, sleep and restarts discard files. |
| [Neon plans](https://neon.com/docs/introduction/plans) · [idle policy](https://neon.com/docs/introduction/scale-to-zero) · [connections](https://neon.com/docs/connect/connection-pooling) | 1 GB Postgres/project, 20 GB across projects, 100 CU-hours and 5 GB public transfer/project/month, up to 2 CU. Fixed five-minute idle suspension. At 0.25 CU, 112 connections including reserved slots (about 105 usable). Even minimum compute continuously active for 30 days would consume 180 CU-hours. Probes and cleanup polling can prevent sleep. Exhaustion can suspend compute or block storage growth until reset, cleanup or upgrade. Six-hour restore window subject to 1 GB of changes. Keep independent backups. |
| [Cloudinary billing](https://cloudinary.com/documentation/billing_and_plans) | 25 shared credits. Add storage GB, image delivery GB and transformations divided by 1,000. Count derivatives and backups where applicable. Bandwidth and transformations use a rolling 30 days. Warnings can lead to disablement. Avoid paid PAYG. See step 3 for sizing. |
| [Brevo Free](https://help.brevo.com/hc/en-us/articles/208580669-FAQs-What-are-the-limits-of-the-Free-plan) | 300 sends/day shared with other mail, no rollover. Confirm transactional access, sender verification, quota and plan status. Wait for reset instead of purchasing credits. |
| [Google OAuth](https://support.google.com/cloud/answer/15549945?hl=en) | Only basic identity scopes. No paid Google APIs or map keys needed. Domain verification or publishing restrictions can prevent public sign-in. Do not purchase a domain to bypass a requirement. |
| [OpenFreeMap](https://openfreemap.org/) | Public service without keys, stated request cap or SLA. Preserve visible attribution including OpenFreeMap, OpenMapTiles and OpenStreetMap contributors. No paid tile fallback. |
| [Vercel Hobby](https://vercel.com/docs/plans/hobby) · [terms](https://vercel.com/legal/terms) | Unnecessary. Personal/non-commercial use only, 100 GB fast transfer and 1 million edge requests, restrictions on exhaustion. An optional existing portfolio can link to the Render URL or redirect its own landing route there. Keep all login, API and socket traffic on Render. A split site would change relative URLs, SameSite and browser cookie behavior, credentialed CORS, CSRF, CSP, OAuth and WSS. A rewrite alone does not establish those guarantees. |

Open [GitHub main](https://github.com/OmkarAKadam/estatevista/tree/main). Compare the latest full commit SHA with the Batch C handoff. From a **new** checkout directory in Windows PowerShell 5.1+ with Git, JDK 21 (or compatible newer JDK), Maven 3.9.x and PostgreSQL 18 client tools, run

~~~powershell
git clone --branch main --single-branch https://github.com/OmkarAKadam/estatevista.git EstateVista-release
if ($LASTEXITCODE) { throw 'Clone failed' }
Set-Location .\EstateVista-release
git remote get-url origin
git rev-parse HEAD
git ls-remote origin refs/heads/main
git status --short
git ls-files .dockerignore render.yaml backend/Dockerfile backend/pom.xml backend/scripts/provision-showcase.ps1 backend/src/main/resources/application-prod.yml frontend/index.html
~~~

Stop if the local and remote SHAs differ from the handoff, files are missing or the checkout is dirty. Return here at quick-start step 8 to build in the same clean checkout.

~~~powershell
java -version
mvn -version
mvn -B -f backend/pom.xml clean package -DskipTests
if ($LASTEXITCODE) { throw 'Build failed' }
$jar = (Get-Item .\backend\target\estatevista-backend-0.1.0-SNAPSHOT.jar).FullName
Get-FileHash -Algorithm SHA256 $jar
~~~

Save the local package hash privately. Rebuild timestamps can change the hash. Keep the same checkout and PowerShell window through Full provisioning. Use `Set-Location` to return to the checkout root if you change directories. The build skips tests because Batch C verified the release candidate.

## 2. Create the isolated Neon database

1. Sign in at [Neon Console](https://console.neon.tech/). Click **New Project** on **Free**, name `estatevista-showcase`. Expand **Services → Postgres database** and choose **18**. Leave unrelated services off and click **Create project** after selecting the region. Select AWS Singapore (`aws-ap-southeast-1`) and Render Singapore. Frankfurt or Oregon are paired alternatives if available on both accounts. See [project creation](https://neon.com/docs/manage/projects), [version availability](https://neon.com/docs/compute/functions/durable-streams), [Neon regions](https://neon.com/docs/introduction/regions) and [Render regions](https://render.com/docs/regions).
2. In the sidebar project/branch selector choose the primary branch. Record its name and endpoint. Under **Postgres database → [Roles](https://neon.com/docs/manage/roles) → Add role**, enter `estatevista_app`, click **Create**, save the generated password in a password manager. Console roles can have elevated Neon membership. Dedicate the project to this demo. Do not reuse a personal database or paste passwords into SQL history.
3. Under **Postgres database → [Databases](https://neon.com/docs/manage/databases) → Add database**, enter `estatevista_showcase`, owner `estatevista_app`, **Create**. Use **Connect** on the chosen branch, select that database and role, switch **Connection pooling off**. Copy just the hostname between `@` and the port or slash. Check it against the intended project, branch and region. If lost, reset the role password in Roles and update all consumers.
4. Construct `DB_URL` exactly as shown, replacing only HOST. Keep credentials separate from the JDBC URL and do not append parameters. The provisioning guard compares the complete JDBC URL.

~~~text
jdbc:postgresql://HOST:5432/estatevista_showcase?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory&connectTimeout=10
~~~

The [Java driver](https://jdbc.postgresql.org/documentation/ssl/) checks trust and hostname. [Neon terminates TLS at its proxy](https://neon.com/docs/connect/connect-securely), so database-side SSL views cannot prove client TLS. Keep the direct hostname for Flyway, advisory locks, operator commands and Hikari. A `-pooler` endpoint multiplexes transactions through PgBouncer (up to 10,000 clients, fewer active transactions) and is refused here. Five runtime connections suffice for this deployment. Direct connect timeout is 10 s, Hikari acquisition 30 s, validation 5 s, minimum idle zero, keepalive disabled. Step 4 confirms JDBC connectivity.

### Will the database sleep?

Plan for Neon to stay awake while the application is running. The enabled image cleanup worker queries the deletion outbox every five seconds even when there is nothing to delete. Notification and rate-limit retention run hourly after an hour. Database-backed readiness and overall health probes can also query PostgreSQL. Liveness alone is a ping. Zero minimum idle connections and disabled Hikari keepalive allow idle connections to drain but do not stop SQL activity.

[Neon Free](https://neon.com/docs/introduction/plans) includes 100 CU-hours per project per month. At 0.25 CU this allows at most 400 active hours, about 13 hours 20 minutes a day over 30 days. Continuous minimum usage would require 180 CU-hours. Higher load, other computes and wake periods consume the allowance sooner. Exhaustion can also block backups until reset. [Render sleep](https://render.com/docs/free) after 15 minutes without inbound traffic can stop polling, after which [Neon's five-minute idle period](https://neon.com/docs/introduction/scale-to-zero) can elapse. Open clients, socket messages, monitoring and other database users can change that timing.

Check actual activity in Neon Monitoring and Usage before and after closing all clients. Budget backup time early. Use intermittent demo windows, avoid external keep-awake checks and stop public demos near exhaustion. Retain all cleanup, retention and security controls. Free operation is conditional on measured usage.

## 3. Reserve media and prepare the 27 source files

At [Cloudinary Console](https://console.cloudinary.com/) choose the product environment. In **Settings → [API Keys](https://cloudinary.com/documentation/developer_onboarding_faq_find_credentials)** record Cloud name, API key and API secret privately. Use the same environment in the script and Render. Check Dashboard usage and Settings → Billing. Generate the media ID **once** and save its value with the environment name and Neon branch.

~~~powershell
$mediaId = [guid]::NewGuid().ToString('N')
$folder = "estatevista/showcase-$mediaId"
$folder
~~~

Search the Media Library by **public ID prefix** and verify this prefix is empty. Folder display alone is insufficient. Keep evidence of the empty prefix and run time. Use only fictional or properly licensed images permitted for public web delivery and reuse. Keep license records separately. Avoid identifiable people, contact details, addresses and location metadata.

~~~text
D:\EstateVistaLicensedImages\
    Apartment\           01.jpg  02.jpg  03.jpg
    Villa\               01.jpg  02.jpg  03.jpg
    Independent House\   01.jpg  02.jpg  03.jpg
    Penthouse\           01.jpg  02.jpg  03.jpg
    Office Space\        01.jpg  02.jpg  03.jpg
    Retail Shop\         01.jpg  02.jpg  03.jpg
    Showroom\            01.jpg  02.jpg  03.jpg
    Warehouse\           01.jpg  02.jpg  03.jpg
    Commercial Plot\     01.jpg  02.jpg  03.jpg
~~~

Each indented line represents a directory with exactly three regular files. Names are examples. Extensions jpg, jpeg, png and webp are accepted case-insensitively. File contents must match. Prefer landscape 1200 × 800, 200–500 KB each. Minimum 200 pixels per dimension. Maximum 5 MiB input and sanitized output, 6,000 pixels per dimension and 40 million pixels. Keep files unchanged. The writer sorts filenames and rotates each subtype’s three images across its published listings. Each gets distinct public IDs. 90 × 3 = 270 uploads, none for 10 drafts. At 200–500 KB **after** processing allow 54–135 MB stored and roughly that much per full uncached traversal. At 5 MiB each the upper bound is 1,350 MiB before derivatives. A single generated variant per image would add about 0.27 transformation credits at standard rates. Check actual bytes and usage before inviting visitors.

## 4. Initialize the empty schema with public traffic excluded

**Do this before creating Render.** [Render documents Suspend and Resume](https://render.com/changelog/suspend-and-resume-services-in-bulk-from-the-render-dashboard) in the service list, but the Free documentation does not expressly guarantee those controls. [Maintenance mode is paid](https://render.com/docs/maintenance-mode). This sequence removes that dependency. If a service already targets this database, select its checkbox → Suspend, wait for stopped status, verify no application connections in Neon and no active deployment. Do not rely on idle sleep for seeding. If you cannot isolate the database, use a new dedicated project and untouched database for initial setup. Never reseed a live service.

In a clean trusted shell without conflicting Spring, Java or datasource overrides, use the release JAR from step 1. Stop on any discrepancy. Disable transcripts and terminal sharing. In Neon **SQL Editor** select the intended branch, `estatevista_showcase` and `estatevista_app`. Check the result before starting Java.

~~~sql
select current_database(), current_user, current_setting('server_version'),
       (select count(*) from information_schema.tables where table_schema='public') as existing_tables;
~~~

Expect the selected database and role, version 18.x and an empty public schema on first use. Copy the **direct** hostname again and confirm the selection. The following temporary process binds only to the workstation, using Flyway from the production JAR. It does not need provider credentials beyond the database password.

~~~powershell
$neonHost = Read-Host 'Direct hostname from the dedicated Neon branch'
if ($neonHost -cnotmatch '^ep-[a-z0-9-]+(\.[a-z0-9-]+)+\.neon\.tech$' -or $neonHost -match '-pooler\.') { throw 'Check direct host' }
$jdbc = "jdbc:postgresql://$($neonHost):5432/estatevista_showcase?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory&connectTimeout=10"
if ((Read-Host "Confirm $neonHost by typing the hostname again") -cne $neonHost) { throw 'Wrong endpoint' }
$env:DB_URL = $jdbc
$env:DB_USERNAME = 'estatevista_app'
$env:DB_PASSWORD = [Net.NetworkCredential]::new('',(Read-Host 'Neon role password' -AsSecureString)).Password
try {
    java -jar $jar --spring.config.location=classpath:/ --spring.profiles.active=prod --server.address=127.0.0.1 --server.port=18080 --app.cors.allowed-origins=https://localhost --app.websocket.allowed-origins=https://localhost --app.email.enabled=false --app.auth.google.enabled=false --app.storage.cloudinary.enabled=false --app.image-cleanup.enabled=false --app.notification-retention.enabled=false --app.rate-limit.retention.enabled=false
} finally {
    Remove-Item Env:DB_PASSWORD,Env:DB_USERNAME,Env:DB_URL -ErrorAction SilentlyContinue
}
~~~

Wait for Flyway through v28, Hibernate validation and the application started message. From a second terminal run `curl.exe -fsS http://127.0.0.1:18080/actuator/health/readiness` and expect UP. Stop Java with Ctrl+C. Confirm `Get-NetTCPConnection -LocalPort 18080 -State Listen -ErrorAction SilentlyContinue` returns nothing. Do not leave the local JVM running. If startup fails see step 9. Verify in the Neon editor before moving on.

~~~sql
select current_database(), current_user,
       (select count(*) from flyway_schema_history where success and version is not null) as applied,
       (select max(version::integer) from flyway_schema_history where success) as latest,
       (select count(*) from users) as users, (select count(*) from properties) as properties;
~~~

## 5. Provision the Full dataset from Windows

### Safe Full 100-property initialization

1. In a password manager generate and save **three different random passwords**
   of 32 printable ASCII characters without spaces. Use the entries for
   `seed.admin@estatevista.local`, `seed.agent@estatevista.local` and
   `seed.buyer@estatevista.local` respectively. The new administrator receives
   PLATFORM_OWNER in the same transaction. Keep that password private. Do not
   separately bootstrap another owner. Seed mailboxes are fictional and cannot
   receive recovery mail. Keep the trusted owner recovery procedure available.
2. Reserve the same Cloudinary product environment and media ID for Render. Verify
   the new public ID prefix is empty before first use. Run from repository root.
   Replace the cloud name placeholder. Reuse the hostname and media ID from above.

~~~powershell
$target = @{
    NeonHost = $neonHost
    CloudName = '<cloud-name>'
    MediaId = $mediaId
    ImageRoot = 'D:\EstateVistaLicensedImages'
}
.\backend\scripts\provision-showcase.ps1 @target
~~~

If Windows blocks unsigned local scripts, inspect the verified script first and use `Set-ExecutionPolicy -Scope Process -ExecutionPolicy RemoteSigned` only where permitted by workstation policy. Do not override organization policy.

The script prompts privately for database and Cloudinary credentials. The
non-web `showcase` process uses a read-only connection for preview, validates
Flyway checksums and checks the connected role, URL, catalogue and input
counts. It writes the planned public IDs under
`%LOCALAPPDATA%\EstateVista\showcase\<cloud>-<media-id>.txt`. Expect DRY RUN,
100 projected properties, 90 published, 10 draft and zero uploads. Preview
does not test provider credentials or decode every file. Stop on a blocker.
Check for three projected accounts and the interaction totals below. On retry, projected interactions can still show targets. Check actual inserts in APPLIED. After checking the destination, run in the same PowerShell window.

~~~powershell
.\backend\scripts\provision-showcase.ps1 @target -Apply
~~~

This repeats preview. Compare the displayed host against the intended project
and branch independently, then enter the exact phrase `APPLY <direct-host>/estatevista_showcase <cloud-name>/estatevista/showcase-<media-id>` with the displayed values, then the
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
select (select count(*) from users where account_status='ACTIVE') as active_users,
       (select count(*) from owner_authorizations where revoked_at is null) as owners,
       (select count(*) from property_visits) as visits,
       (select count(*) from property_reports) as reports;
select storage_public_id from property_images order by storage_public_id;
~~~

Expect 65 residential and 35 commercial, 90 published and 10 draft,
270/270/90 for media and 20/15/8/80/30 for interactions. Also expect three active accounts, one owner grant, four visits and four reports. Compare the exported
ID set to the saved manifest and Cloudinary. Proceed to Render only after reconciliation. Preserve the inventory privately.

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

## 6. Create the Render service manually

Use [Render Dashboard](https://dashboard.render.com/) → **New → Web Service → Git Provider → GitHub**. Authorize the Render GitHub App for only the intended repository, then **Connect**. Use this manual method once. The [Blueprint](../render.yaml) is a reference. Creating a Blueprint as well would start a second service.

| Dashboard field | Value |
|---|---|
| Repository / branch | `OmkarAKadam/estatevista` / `main`, verify step 1 SHA again |
| Name / region | `estatevista-showcase` or available variant / same city as Neon |
| Language or runtime | Docker, [Java 21 multi-stage Dockerfile](../backend/Dockerfile) |
| Root Directory | Leave empty |
| Advanced → Dockerfile Path / Docker Build Context Directory | `backend/Dockerfile` / `.` (repository root includes frontend) |
| Docker Command, pre-deploy, build and start overrides | Leave empty. The image builds with Maven from backend/pom.xml and runs as UID/GID 10001. No disk. |
| Instance / replicas | Free, one |
| Advanced → Health Check Path | `/actuator/health/readiness` |
| Auto-Deploy | Off. Recheck under Settings → Build & Deploy. |
| Shutdown | The Blueprint asks for 120 s. Manual creation uses Render's default 30 s unless changed via API. Record the actual setting. No Blueprint-only settings are automatically applied. |

**Get the exact hostname before serving traffic.** Render begins a build when you click **Deploy Web Service**. If the final URL is not displayed yet, leave the required database and origin settings absent on purpose for that first creation. The unconfigured revision cannot become healthy. Cancel the initial build from Deploys if still pending. Copy the service URL from the [service page](https://render.com/docs/your-first-deploy), for example `https://estatevista-showcase-xxxx.onrender.com`. Call this value **ORIGIN** below. Use the actual HTTPS scheme and hostname, with no path, port, query or trailing slash. Finish step 7 before starting the configured deploy. Keep secrets out of Git, build arguments, Docker commands, browser configuration and logs.

## 7. Configure integrations and start the application

### V3 Stage 3.1 Google configuration

1. At [Google Cloud Console](https://console.cloud.google.com/auth/overview) use a separate project for hosted use. **Google Auth Platform → Branding / Get started**. Enter the app name, monitored support and developer contacts. In **Audience**, choose External for public Google accounts. In **Data Access**, keep only `openid email profile`.
2. Start with Testing and add owner-controlled testers under **Audience → Test users**. Google normally limits Testing to 100 listed accounts and seven-day grants. [The basic sign-in exception](https://support.google.com/cloud/answer/15549945?hl=en) removes the list and seven-day requirements for these identity scopes. Testing status alone cannot restrict app access. Workspace policies can still block users.
3. **Clients → Create client → Web application → Authorized redirect URIs → Add URI**. Enter `https://NAME.onrender.com/login/oauth2/code/google` with the assigned host. Save the client ID and secret. No JavaScript origin is needed for this server callback. Put ORIGIN in `GOOGLE_PUBLIC_BASE_URL`. A local client can separately register `http://localhost:8080/login/oauth2/code/google`.
4. Before public launch, review **Audience → Publish app**, brand disclosure, support, privacy policy, authorized domains and [Google production requirements](https://developers.google.com/identity/protocols/oauth2/production-readiness/policy-compliance). Use only domains you can verify. Do not claim the parent onrender.com domain. If Google requires unavailable ownership or verification, keep the integration disabled and record the hosted gate. Additional sensitive scopes can require verification. Publishing does not grant verification.

### V3 Stage 3.2 Transactional email

1. [Brevo](https://app.brevo.com/) → **Settings → Senders, Domains, IPs → Senders**. [Add sender](https://help.brevo.com/hc/en-us/articles/208836149-Create-a-new-sender-From-name-and-From-email) with a mailbox you control. Complete the six-digit email verification if requested. Authenticate a domain you control if required. Verify transactional sending is enabled before turning on Brevo.
2. **Settings → SMTP & API → API Keys & MCP → [Generate API key](https://help.brevo.com/hc/en-us/articles/209467485-Create-and-manage-your-API-keys)**. Store privately. Use the HTTP API key. Put ORIGIN in `EMAIL_PUBLIC_BASE_URL` and a monitored private inbox in `CONTACT_RECIPIENT_EMAIL`. Public submissions cannot choose the recipient.
3. [Templates](../backend/src/main/java/com/estatevista/email/EmailTemplates.java) append `/activate.html?action=buyer` for activation, `?action=invite` on that page for agent/admin invitations (both 72 h), and `?action=recovery` for password recovery or Google buyer password establishment (30 min). The one-time code is separate from the link. Confirm the host, delivery event and inbox. HTTP 201 alone means provider acceptance. Check Transactional → Logs, spam and suppression before resend. A timeout, restart or full queue may leave a pending account. Use explicit resend, invitation reissue or a fresh recovery request once resolved.

### Environment variable reference

Open **Environment → Add Environment Variable**. Use values without surrounding quotes. **R** means Render, **P** means set by the Windows provisioner for its child process, **L** means local only. A dash means no usable default. R settings are entered individually unless platform or image supplied. Required integrations must be enabled for full acceptance. Credentials come from the provider steps above.

| Variable | Where and requirement | Value, purpose and source | Secret | Default |
|---|---|---|---|---|
| `SPRING_PROFILES_ACTIVE` | R required, P automatic | R `prod`, P `showcase`, local template `dev` | no | Docker prod |
| `PORT` | R platform | Render assigned listener, e.g. 10000 | no | container 8080 |
| `SERVER_PORT` | L optional | local Spring port, omit on Render | no | 8080 |
| `JAVA_OPTS` | R image | retain JVM options from Dockerfile | no | `-XX:MaxRAMPercentage=40.0 -XX:+ExitOnOutOfMemoryError -Dserver.shutdown=graceful` |
| `DB_URL` | R required, P automatic | step 2 JDBC string for the selected direct endpoint | private host | prod — |
| `DB_USERNAME` | R required, P automatic | Neon role `estatevista_app` | private | prod — |
| `DB_PASSWORD` | R required, P prompt | generated Neon role password | yes | — |
| `DB_POOL_SIZE` | R optional, P automatic | maximum JDBC connections, keep `5` | no | prod 5, P 3, shared 10 |
| `APP_CORS_ALLOWED_ORIGINS` | R required | ORIGIN, exact credentialed API origin | no | prod — |
| `APP_WEBSOCKET_ALLOWED_ORIGINS` | R required | same HTTPS ORIGIN for /ws handshake | no | prod — |
| `SESSION_COOKIE_SECURE` | R profile | keep `true` for HTTPS | no | prod fixed true, local false |
| `FORWARD_HEADERS_STRATEGY` | R profile | keep `native` behind Render | no | prod fixed native, local none |
| `CLOUDINARY_ENABLED` | R required, P automatic | `true` for signed media operations | no | shared false, Blueprint/P true |
| `CLOUDINARY_CLOUD_NAME` | R required, P argument | step 3 product environment name | no | — |
| `CLOUDINARY_API_KEY` | R required, P prompt | API Keys identifier | protect | — |
| `CLOUDINARY_API_SECRET` | R required, P prompt | matching signing secret | yes | — |
| `CLOUDINARY_FOLDER` | R required, P automatic | exact step 3 prefix `estatevista/showcase-<media-id>` | no | shared estatevista/properties, unsuitable here |
| `CLOUDINARY_TIMEOUT_SECONDS` | R optional | upload/delete timeout, 1–60 | no | 10 |
| `GOOGLE_AUTH_ENABLED` | R optional | `true` after client setup | no | false |
| `GOOGLE_CLIENT_ID` | R if enabled | Web client `<id>.apps.googleusercontent.com` | no | — |
| `GOOGLE_CLIENT_SECRET` | R if enabled | matching Web client secret | yes | — |
| `GOOGLE_PUBLIC_BASE_URL` | R set explicitly | ORIGIN for Google redirects | no | blank, validated origin fallback |
| `BREVO_ENABLED` | R optional | `true` after sender approval | no | false |
| `BREVO_API_KEY` | R if enabled | transactional key from Brevo | yes | — |
| `BREVO_SENDER_NAME` | R if enabled | verified sender display name | no | EstateVista |
| `BREVO_SENDER_EMAIL` | R if enabled | verified `sender@example.org` | private | — |
| `CONTACT_RECIPIENT_EMAIL` | R if enabled | fixed `inbox@example.org` | private | — |
| `EMAIL_PUBLIC_BASE_URL` | R set explicitly | ORIGIN for all email actions | no | http://localhost:8080, replace |

### Temporary variables outside Render

| Variable | Source, example and use | Secret | Requirement and default |
|---|---|---|---|
| `SPRING_CONFIG_LOCATION` | P packaged settings `classpath:/` | no | script fixed |
| `SHOWCASE_HOST` | P `NeonHost`, direct endpoint | private | required, no default |
| `SHOWCASE_CONFIRM_HOST` | P confirmed host | private | apply only, absent in preview |
| `SHOWCASE_MANIFEST` | P path in step 5 | private | derived from cloud name and media ID |
| `SEED_IMAGE_DIR` | P `ImageRoot`, step 3 directory | local | required, no default |
| `SEED_ADMIN_PASSWORD`, `SEED_AGENT_PASSWORD`, `SEED_BUYER_PASSWORD` | P masked prompts for respective role, 24–64 non-space printable ASCII | yes | required on apply, no default |
| `TEST_DB_URL` | L disposable test JDBC URL | private | tests only, jdbc:postgresql://localhost:5432/estatevista_test |
| `TEST_DB_USERNAME` | L test role | private | tests only, estatevista |
| `TEST_DB_PASSWORD` | L disposable password | yes | tests only, blank for local trust |

The script inherits only Windows `SystemRoot`, `TEMP`, `TMP`, `USERPROFILE`, `APPDATA`, `LOCALAPPDATA` and `PATH` for system files, temporary storage, the user profile, manifest root and executable lookup. Leave the OS values intact. These are local machine paths, not credential fields. Optional application tuning appears in the appendix.

### Launch

Before saving, verify that both origins and both public base URLs equal the copied service URL. The packaged frontend needs no `window.ESTATEVISTA_CONFIG` injection. With `apiBaseUrl` omitted or blank, hosted HTTPS pages use their own origin and port for `/api/v1` and connect over WSS to `/ws`. Local pages on `localhost` or `127.0.0.1` retain the page hostname and use HTTP and WS on port 8080. Do not add a Vercel URL, wildcard or split frontend configuration.

Use **Save only** to stage settings together, then **Manual Deploy → Deploy a specific commit** and select the verified main SHA. If saving already started the correct build, follow that one. Watch **Deploys** for the commit, Maven build, frontend copy, package and runtime transition. Check **Logs** for prod, Flyway validation, Tomcat on the assigned port and application startup. Require Live and HTTP 200 readiness. Record SHA, origin and time privately. Confirm Auto-Deploy remains Off. If using an already configured suspended service with unchanged revision, select **Resume** from the same service list, then recheck SHA, settings and readiness. Do not run the seeder at container startup.

## 8. Hosted acceptance checklist

All items are pending owner execution. Record date, SHA, pass/fail, duration and sanitized evidence privately. Use only fictional data, accounts you control, licensed images and separate browser profiles. Complete step 5 counts **before** adding records. In PowerShell replace NAME with the assigned subdomain.

~~~powershell
$site = 'https://NAME.onrender.com'
curl.exe -sS -o NUL -w "%{http_code} %{redirect_url}" ($site.Replace('https:', 'http:') + '/')
foreach ($path in '/actuator/health','/actuator/health/readiness','/actuator/health/liveness','/api/v1/health') {
    curl.exe -fsS -w " %{http_code}" "$site$path"
}
foreach ($path in '/api/v1/dashboard/admin','/api/v1/auth/me','/actuator/env','/actuator/metrics') {
    curl.exe -sS -o NUL -w "%{http_code}" "$site$path"
}
curl.exe -sS -o NUL -w "%{http_code}" -X POST -H "Origin: $site" "$site/api/v1/auth/logout"
~~~

- [ ] HTTP redirects to HTTPS. Validate certificate in the browser. Retry once after a cold start. Health returns 200 with UP for each Actuator check and no component data. Anonymous dashboard and current-user requests return 401, private Actuator paths are inaccessible and tokenless logout returns 403. Investigate redirects to login HTML or public data on protected APIs.
- [ ] Reload the homepage with the browser cache disabled. In DevTools → Network confirm property requests reach `/api/v1/properties` on the same HTTPS origin and return JSON. Health checks alone cannot verify frontend routing. If a configuration error appears before a request, check the deployed SHA and the served `/assets/js/core/config.js` revision.
- [ ] Check Render Logs for V28 validation. Confirm step 5 SQL counts. Visit `/`, `/index.html`, `/properties.html` and `/property-details.html?id=<published-UUID>` via a listing card. Check gallery, related properties, filters, sorting, search, clearing filters, published-only pagination and draft invisibility. Open `/missing-demo-page.html` for branded HTTP 404.
- [ ] On catalogue and detail maps, verify HTTPS Liberty style, tiles, glyphs and sprites from `https://tiles.openfreemap.org`, visible attribution and same-origin worker. Grant then deny location, verify manual search remains usable. Block the tile host temporarily in DevTools, reload, verify non-map content and undo blocking.
- [ ] In separate private profiles open `/login.html`. Use the three saved accounts from step 5. Check `/dashboard/admin/index.html` and owner-only controls without granting new privileges, `/dashboard/agent/index.html` and `/dashboard/buyer/index.html`. Verify a buyer gets 403 at `/api/v1/dashboard/admin`. The HTML shell alone proves no authorization.
- [ ] At `/register.html` use a new controlled mailbox. Complete buyer activation with the separate code, sign in, then use `/account-email.html` for recovery. Verify the new password works and the old session loses access. Use a separate eligible Google identity to sign in from login. Check return to the correct origin, buyer identity and logout. In `/dashboard/profile.html` verify explicit Google linking with current password for an eligible unlinked buyer and matching Google email. Confirm role and account identity remain correct.
- [ ] At `/dashboard/admin/users.html` invite a test agent at an owner mailbox. Confirm delivery and activation. From `/dashboard/admin/property-create.html` create a clearly labeled temporary draft with complete details. Use `/dashboard/admin/property-assignments.html` to assign the test agent. Check visibility in `/dashboard/agent/properties.html` and permitted edits. From the image manager upload a small licensed WebP and JPEG, mark one primary, verify HTTPS Cloudinary delivery and the correct prefix. Publish through authorized controls, verify public details and that an unrelated agent cannot edit it.
- [ ] As buyer save the temporary listing, reload `/favorites.html`, submit an inquiry and request a visit. Verify buyer and agent inboxes and visit pages under `/dashboard/buyer/` and `/dashboard/agent/` (`inquiries.html` and `visits.html`). Respond as agent and verify the buyer sees the transition.
- [ ] In both `conversations.html` workspaces exchange messages. Verify `wss://NAME.onrender.com/ws` upgrades with 101, authenticated STOMP CONNECT with session CSRF, live updates, unread counts, `/dashboard/notifications.html` and persistent history. Toggle offline then online. Confirm recovery, no duplicated message and no protected updates after logout. Avoid capturing frames containing credentials.
- [ ] Send one fictional message at `/contact.html`. Check the POST to `/api/v1/contact` and receipt at the fixed Brevo recipient. Verify the sender and reply address handling privately.
- [ ] In browser DevTools → Application/Storage → Cookies check host-only EV_SESSION, path /, Secure, HttpOnly and SameSite=Lax. Verify session rotation on login. Network should show CSRF bootstrap at `/api/v1/auth/csrf` and `X-CSRF-TOKEN` on protected mutations. Do not copy the values. Confirm CSP, HSTS on HTTPS, nosniff, frame denial, no-referrer, geolocation self and private no-store responses. Complete the security gates below.
- [ ] Check navigation, dialogs, forms and images at desktop and 390 px mobile widths, keyboard and an available phone. Run Chrome Lighthouse in a clean profile on warm public home, catalogue and detail pages on mobile and desktop. Record medians of three runs, LCP, CLS, TBT and scores separately from first wake. Carry forward F9.3-06 and F9.3-07. Stage 9’s 41-route evidence remains the local baseline.
- [ ] Inspect Render **Metrics → Memory/CPU** at startup, after search, chat and a WebP upload. Check for OOM/restart events. Close clients and probes, wait for confirmed Render sleep and Neon idle suspension. Time the next page, readiness, database-backed query and WSS reconnect. Check Neon monitoring for wake. If polling prevented sleep, record that outcome. Use the controlled restart in step 9, then verify listings, images, accounts, favorites and messages survive.
- [ ] Remove the test favorite, cancel the visit where supported, remove only test uploads via the app, check cleanup and archive the test listing. Disable test accounts where supported. Keep audit records and history. Never bulk-delete by prefix, clear shared data or share raw logs, HAR files, codes or cookies.

## 9. Operations and recovery

### Maintenance, updates and rollback

1. For first deployment use steps 1–8. For a change, record the live SHA, settings, timestamps and migration version. Verify the proposed SHA in GitHub main, review migrations, take a backup and confirm restore before changing state. Keep automatic deployments off.
2. **Single serving JVM is a release gate.** [Render’s deploy sequence](https://render.com/docs/deploys) starts a replacement while the previous process runs and can wait 60 seconds after routing changes before SIGTERM. Sockets and jobs can continue. One replica alone cannot prove isolation. Schedule downtime, stop submissions, close sockets and verify old-process shutdown and no app sessions using Logs, Deploys and the SQL below. For this controlled demonstration let the old service spin down with clients closed, check shutdown evidence and keep ingress quiet through the switch. If an old process can still serve protected requests or wakes mid-change, block protected use and withhold promotion until an effective traffic gate and non-overlap have been demonstrated. Do not infer this from idle time alone. A suspended service may need Resume before actions become available. Resume can start the old code, so check again.
3. **Deploys → Manual Deploy → Deploy a specific commit** from main. Match full SHA. A restart reuses the deployed environment. Redeploy to pick up pending settings. For a same-code restart use **Manual Deploy → Restart service** under the same controls. Follow Deploys for build and service Logs for shutdown, Flyway, readiness, startup and socket closure times. A failed deploy may leave the old revision live. Recheck the active SHA and run step 8 probes, authentication, catalogue, media, messages and persistence before reopening use.
4. For a compatible rollback, **Deploys → prior successful deploy → Rollback → Rollback to this deploy**. [Free retains the two most recent previous deploys](https://render.com/docs/free). Review [rollback behavior](https://render.com/docs/rollbacks), environment groups and credentials before confirming. For an older or unavailable artifact use **Manual Deploy → Deploy a specific commit** with the known-good main SHA and rebuild. These actions do not revert Git, database migrations or media changes. If the old JAR cannot validate the newer Flyway history or safely read newer data, keep traffic closed and use an approved forward correction or separately restored compatible environment. Never edit released migrations, delete history, run clean or force repair.

~~~sql
select application_name, state, count(*) from pg_stat_activity
where datname=current_database() and usename='estatevista_app' and pid<>pg_backend_pid()
group by application_name,state;
~~~

### Backup and restore rehearsal

Use [PostgreSQL 18 pg_dump](https://www.postgresql.org/docs/18/app-pgdump.html) and [pg_restore](https://www.postgresql.org/docs/18/app-pgrestore.html) on the trusted Windows machine. Keep dumps encrypted on owner-only storage outside Git. They contain hashes, sessions and private data. In a new PowerShell session replace the backup directory with a protected existing directory. Use the direct endpoint from step 2. Prompt for passwords, never include them in a URL. Allow for Neon transfer usage.

~~~powershell
$bin = 'C:\Program Files\PostgreSQL\18\bin'
$backupDir = 'D:\EstateVistaPrivateBackups'
if (!(Test-Path -LiteralPath $backupDir -PathType Container)) { throw 'Choose a private existing folder' }
$direct = Read-Host 'Verified direct Neon hostname'
if ($direct -cnotmatch '^ep-[a-z0-9-]+(\.[a-z0-9-]+)+\.neon\.tech$' -or $direct -match '-pooler\.') { throw 'Check endpoint' }
$dump = Join-Path $backupDir ("estatevista-{0}.dump" -f (Get-Date -Format yyyyMMdd-HHmmss))
$env:PGSSLMODE = 'verify-full'
$env:PGSSLROOTCERT = 'system'
$sourceArgs = @('-h',$direct,'-p','5432','-U','estatevista_app','-W','-d','estatevista_showcase')
& "$bin\psql.exe" @sourceArgs -X -c '\conninfo'
if ($LASTEXITCODE) { throw 'Check source TLS and role' }
if ((Read-Host 'Repeat verified hostname to back up') -cne $direct) { throw 'Mismatch' }
& "$bin\pg_dump.exe" @sourceArgs --format=custom --no-owner --no-acl --file=$dump
if ($LASTEXITCODE) { throw 'Incomplete backup' }
& "$bin\pg_restore.exe" --list $dump | Measure-Object
if ($LASTEXITCODE) { throw 'Invalid archive' }
Get-FileHash -Algorithm SHA256 $dump
~~~

Check the reported host, role, database and TLS before confirming. Verify the saved hash with `Get-FileHash -Algorithm SHA256 $dump` again before restore. If [system trust](https://www.postgresql.org/docs/18/libpq-connect.html) is unavailable on this client, use a trusted current CA bundle file as PGSSLROOTCERT. Keep verify-full. Save digest, time, revision, schema, private media inventory and row counts. The dump holds references only. Retain authorized media separately.

For a rehearsal continue in the same window as a normal Windows user on an isolated workstation. Use a fresh SCRAM-protected cluster in the private backup directory. Choose a unique local password at initdb and use it for the local prompts only. Never start the web application or cleanup jobs against recovered data with live credentials.

~~~powershell
$run = [guid]::NewGuid().ToString('N').Substring(0,12)
$restore = "estatevista_test_restore_$run"
$cluster = Join-Path $backupDir "restore-$run"
if (Test-Path -LiteralPath $cluster) { throw 'Target exists' }
if (Get-NetTCPConnection -LocalPort 55439 -State Listen -ErrorAction SilentlyContinue) { throw 'Port in use' }
Remove-Item Env:PGSSLROOTCERT,Env:PGSSLMODE -ErrorAction SilentlyContinue
& "$bin\initdb.exe" -D $cluster -U postgres -W --auth=scram-sha-256 -E UTF8 --no-locale
if ($LASTEXITCODE) { throw 'Cluster initialization failed' }
& "$bin\pg_ctl.exe" -D $cluster -l "$cluster\restore.log" -o '-h 127.0.0.1 -p 55439' -w start
if ($LASTEXITCODE) { throw 'Local server failed to start' }
try {
    $localArgs = @('-h','127.0.0.1','-p','55439','-U','postgres','-W')
    $identity = & "$bin\psql.exe" @localArgs -d postgres -XAt -c 'show data_directory'
    if ($LASTEXITCODE -or ($identity -replace '\\','/') -ne ($cluster -replace '\\','/')) { throw 'Wrong local cluster' }
    & "$bin\createdb.exe" @localArgs --template=template0 $restore
    if ($LASTEXITCODE) { throw 'Create failed' }
    & "$bin\pg_restore.exe" @localArgs -d $restore --no-owner --no-acl --exit-on-error --single-transaction $dump
    if ($LASTEXITCODE) { throw 'Restore failed' }
    & "$bin\psql.exe" @localArgs -d $restore -X -v ON_ERROR_STOP=1 -c 'select version,checksum,success from flyway_schema_history order by installed_rank' -c 'select (select count(*) from users),(select count(*) from properties),(select count(*) from property_images)'
    if ($LASTEXITCODE) { throw 'Inspection failed' }
} finally {
    & "$bin\pg_ctl.exe" -D $cluster -m fast -w stop
    if ($LASTEXITCODE) { throw 'Confirm shutdown of this restore cluster' }
}
~~~

Compare versions, checksums and counts with the source at backup time and verify representative relationships. A stopped cluster retains data. Securely retire only the verified unique restore directory under the owner’s retention rules. Never adopt another cluster. For a real incident preserve the failed target, restore separately, reconcile newer writes and Cloudinary references, invalidate restored sessions/tokens through approved controls and require explicit recovery approval before switching endpoints.

### Failure and rotation runbook

| Symptom | Owner action and expected recovery |
|---|---|
| Build failed or empty pages | Inspect the first error in Deploys. Confirm branch and SHA, repository root, Docker context, backend POM, Java 21 and frontend copy. The [image](../backend/Dockerfile) runs Maven with `-f backend/pom.xml -Dmaven.test.skip=true package`. Check static assets under BOOT-INF/classes/static. Do not add a second frontend. |
| Cold start, 502 or readiness down | Wait for wake and review Render Logs. Verify `0.0.0.0` and platform PORT. Compare liveness (ping) with readiness (DB). Check Neon Monitoring for suspend, exhausted CU or transfer, endpoints, exact direct host, role password and current CA trust. Restore connectivity and verify readiness. Never downgrade TLS. |
| Flyway or Hibernate startup error | Halt promotion, compare schema version and checksums with the matching Git revision and backup. Check database owner and public schema privileges. For a partial migration preserve evidence, use an approved forward migration or restore into isolation. Never edit a released migration. |
| Memory spike, exit 137 or WebP failure | Check Metrics and restart logs against deploy/upload time. The JVM heap target of 40% leaves other memory for native codecs, metadata, JIT and threads. Batch A measured 455.5 MiB peak on Windows with a JVM sizing hint. Linux memory remains open. Retry with one small owned WebP, inspect upload response, stored URL and rendered image. Check Linux native loading errors and writable ephemeral /tmp. Pause affected uploads if reproducible. Do not raise the heap blindly. |
| Google `redirect_uri_mismatch` | Compare [exact callback](https://developers.google.com/identity/protocols/oauth2/web-server) including scheme, hostname, suffix and absence of trailing slash against the selected Web client and public base. Check enabled flag, consent status and account policy. A disabled provider prevents Google-only login. |
| Brevo failure | Verify transactional approval, HTTP key, sender, recipient, URL, account quota and delivery events. Do not log codes or automatically retry ambiguous sends. |
| Cloudinary failure | Check product environment, matched key pair, case-sensitive folder, usage, size and format. A collision with an existing public ID must stop the run. Reconcile per step 5. Check deletion outbox retries for ordinary app removals. |
| Socket or map failure | Confirm HTTPS origin, WSS /ws, cookie, CONNECT CSRF, CSP and heartbeat in browser tools. Renew expired sessions and reconnect after wake. Check map requests against `https://tiles.openfreemap.org/styles/liberty`. Keep fallback list access, attribution and location permission controls. Do not loosen origin or CSP rules. |
| Traffic or cost spike | Check Render Billing and Metrics, Neon Usage, Cloudinary Dashboard and Brevo credits before demos and after imports. Review daily during active use. Stop sharing, close tabs and suspend activity near limits. Do not run keep-alive bots. Preserve 429 Retry-After cooldowns, including the client’s 60-second fallback. |

**Rotate credentials** during a controlled outage. Inventory consumers and take a backup. Generate a replacement in the respective provider console. If supported, keep the old key only until the replacement passes a test. For a Neon password reset expect immediate disconnection on reconnect. Update Render Environment and the password manager, redeploy under the maintenance controls, recheck affected functions, revoke the old key, check logs and delete stale copies. Keep the same Cloudinary environment and folder. Rotating a database password does not rotate application accounts. Never use a seed retry to reset accounts. Rehearse [owner access recovery](SECURITY_ARCHITECTURE.md#stage-84-privileged-account-controls) only in an isolated trusted terminal. `owner-operator bootstrap` creates a pending initial owner, `reissue` replaces a pending token and `recover` grants an existing eligible active administrator a new owner capability under the documented conditions. Keep one-time output private.

## Production security review

**Local evidence.** Batch A verified production configuration loading, V1–V28, restricted probe responses, cookie attributes and isolated provisioning. Stage 9 remains the local route and role baseline. No hosted proxy, auth, TLS or media result is implied.

**Reviewed configuration.** [Production](../backend/src/main/resources/application-prod.yml) forces native forwarding and secure cookies. Render terminates TLS. The operator must enforce HTTPS in every public origin because the generic allowlist also supports local HTTP. Do not expose a second direct listener or trust arbitrary forwarding headers. [Shared configuration](../backend/src/main/resources/application.yml) uses HttpOnly, Lax, root path, 30-minute sessions, health-only exposure and suppressed stack, message and binding details. [SecurityConfig](../backend/src/main/java/com/estatevista/config/SecurityConfig.java) uses exact credentialed CORS, API origin checks, session CSRF with a registration-only exemption, role gates and service authorization. Static dashboard HTML contains no authorization decision. Scripts, styles and workers stay local. Cloudinary is an image source, and only the explicit map provider extends remote map connections. WSS and login require browser verification. SQL/bind logging is suppressed and message/exception redactors reduce leakage. Provider logs and console output still require restricted access. Do not export requests, signed URLs, credentials or personal data.

**Provisioning boundary.** The [launcher](../backend/scripts/provision-showcase.ps1) uses a separate child environment, with secret values transiently available in process memory. The [guard](../backend/src/main/java/com/estatevista/seeding/ShowcaseProvisioning.java) reserves this catalogue and checks the fixed plan, target, provider flags, inventory and initial or retry state. No public endpoint invokes the seeder. The script mandates preview. The JAR cannot prove a prior preview if invoked independently. Use only the script. The endpoint and database role identify the selected destination. The operator must independently verify ownership of the Neon project and Cloudinary account. The [seed service](../backend/src/main/java/com/estatevista/seeding/DataSeedService.java) uses a transaction, advisory write lock, stable IDs and ownership checks. These do not exclude unrelated application writers or certify every unrelated table. An independently confirmed fresh database and exclusive access are required. The [media adapter](../backend/src/main/java/com/estatevista/property/image/CloudinaryImageStorage.java) disables overwrite and rejects reported collisions. A local manifest lists planned IDs only.

**Dependency review, 20 December 2026.** Batch C matched the final JAR's 115 Maven libraries and three vendored npm packages to the Batch B inventory and verified identical dependency bytes. The fresh [OSV batch query](https://google.github.io/osv.dev/post-v1-querybatch/) returned zero exact-version matches across 118 components. This check cannot rule out undisclosed vulnerabilities or fully assess embedded native code. Recheck the release artifact and scan the actual Linux image before release.

### Hosted production security acceptance

P-12 remains open. Run these checks on isolated hosted staging after owner authorization. Record the hostname, proxy configuration, responsible operators and residual decisions privately. Public promotion requires separate authorization. Exercise allowed-origin CORS header exposure in a separately configured browser test when the split development origin is in use. Leave hosted origins restricted to the single assigned origin.

| Gate | Hosted verification and release evidence |
|---|---|
| Hostnames and TLS | Record the shared HTTPS site and API origin and the direct `wss://<api-host>/ws` endpoint. Verify browser trust, hostname, chain, expiry, redirect and renewal behavior. Rehearse reverting invalid proxy or certificate configuration. |
| Runtime frontend | Verify the deployed modules resolve the shared HTTPS origin and `/api/v1` without a runtime override. Check the authenticated WSS upgrade on the same host at `/ws`. Exercise credentialed requests on all protected pages. |
| Session and CSRF | Verify the API sets a host-only, Secure, HttpOnly cookie with approved SameSite and path attributes. Check credentialed same-origin requests, session-bound CSRF exchange and rotation, exact Origin/Referer validation, rejection of stale credentials and logout expiration matching issuance. The same-name cookie on other scopes and unrelated sessions must survive logout. |
| CORS response headers | From the application origin, verify JavaScript can read `X-CSRF-TOKEN` and the live limiter's `Retry-After`. Verify the recovery window and a subsequent successful call. Verify the unapproved origin does not receive credentialed access. |
| Trusted proxy and rate limits | Define the authorized proxy hops and prevent direct bypass of their forwarding policy. Verify effective remote address, scheme and address isolation from approved ingress. Confirm rate buckets and `Retry-After` behind the actual proxy without exposing forwarded headers or security credentials in evidence. |
| WebSocket | Verify direct WSS upgrade, exact origin and session-bound CSRF on CONNECT, denied role/origin cases, reconnect and idle timeouts with the deployed proxy. Verify final dispatch, logout/expiry/revocation closure and preservation of unrelated connections. |
| Single serving JVM | Disable scaling and automatic promotion. Prove the old JVM has stopped serving and releasing protected socket traffic before its replacement accepts requests, during deploy, maintenance and rollback. Record timestamps/process evidence and plan a maintenance window. Never infer non-overlap from replica count alone. |
| Health and metrics | Use authorized probes. Verify minimal public health responses, no public operational details or metrics and restricted diagnostic access. Check service health, database use, timeouts and abnormal revocation/denial rates after release or rollback. |
| Audit and recovery | Record credential-safe evidence for successful login, role and owner changes, expiry, rate limits, and rollback. Protect historic lifecycle revision events. Confirm the selected restore procedure and production owner rehearsal under the separately approved runbooks. |

## Stage 5.1 and historical coordinate upgrades

For environments still below V25, run the historical property-coordinate query documented in [Database Design](DATABASE_DESIGN.md#v3-stage-41-property-coordinates). It must return zero rows. Use a verified source and owner-authorized data correction for any incompatible row. Separately run normal Flyway validation to verify applied migration history and checksums. V26 through V28 add visits, reports and professional profile settings. Stage 5.1 uses the existing single-origin configuration.

## Appendix • Optional runtime tuning

Every entry below is an optional, non-secret Render environment variable. The example is the default from [application.yml](../backend/src/main/resources/application.yml). Leave omitted for this deployment. Rate-limit attempts pair with their named window in seconds. Retention batch sizes count rows. WebSocket timers use milliseconds. Poll intervals can affect Neon idle time. Keep security and cleanup enabled.

| Exact variable | Purpose | Default / example |
|---|---|---|
| `APP_NOTIFICATION_RETENTION_ENABLED` | notification retention enabled | `true` |
| `APP_NOTIFICATION_RETENTION_DAYS` | notification retention days | `365` |
| `APP_NOTIFICATION_RETENTION_BATCH_SIZE` | notification retention batch size | `500` |
| `APP_NOTIFICATION_RETENTION_MAX_BATCHES_PER_RUN` | notification retention max batches per run | `10` |
| `APP_NOTIFICATION_RETENTION_POLL_MS` | notification retention poll (ms) | `3600000` |
| `APP_NOTIFICATION_RETENTION_INITIAL_DELAY_MS` | notification retention initial delay (ms) | `3600000` |
| `APP_WS_MAX_SOCKETS_PER_USER` | WebSocket max sockets per user | `5` |
| `APP_WS_MAX_SUBSCRIPTIONS` | WebSocket max subscriptions | `3` |
| `APP_WS_MAX_FRAME_BYTES` | WebSocket max frame bytes | `32768` |
| `APP_WS_REVALIDATION_INTERVAL_MS` | WebSocket revalidation interval (ms) | `10000` |
| `APP_WS_PENDING_TIMEOUT_MS` | WebSocket pending timeout (ms) | `30000` |
| `APP_WS_STALE_TIMEOUT_MS` | WebSocket stale timeout (ms) | `30000` |
| `APP_WS_VALIDATION_CACHE_TTL_MS` | WebSocket validation cache TTL (ms) | `1000` |
| `APP_WS_VALIDATION_CACHE_MAX` | WebSocket validation cache max | `1024` |
| `APP_WS_SERVER_HEARTBEAT_MS` | WebSocket server heartbeat (ms) | `10000` |
| `APP_WS_CLIENT_HEARTBEAT_MS` | WebSocket client heartbeat (ms) | `10000` |
| `APP_RATE_LIMIT_ENABLED` | rate limit enabled | `true` |
| `APP_RATE_LIMIT_RETENTION_ENABLED` | rate limit retention enabled | `true` |
| `APP_RATE_LIMIT_RETENTION_SECONDS` | rate limit retention seconds | `86400` |
| `APP_RATE_LIMIT_RETENTION_BATCH_SIZE` | rate limit retention batch size | `1000` |
| `APP_RATE_LIMIT_RETENTION_MAX_BATCHES_PER_RUN` | rate limit retention max batches per run | `10` |
| `APP_RATE_LIMIT_RETENTION_POLL_MS` | rate limit retention poll (ms) | `3600000` |
| `APP_RATE_LIMIT_RETENTION_INITIAL_DELAY_MS` | rate limit retention initial delay (ms) | `3600000` |
| `APP_RATE_LIMIT_LOGIN_MAX_ATTEMPTS` | rate limit login max attempts | `10` |
| `APP_RATE_LIMIT_LOGIN_WINDOW_SECONDS` | rate limit login window seconds | `900` |
| `APP_RATE_LIMIT_REGISTRATION_MAX_ATTEMPTS` | rate limit registration max attempts | `5` |
| `APP_RATE_LIMIT_REGISTRATION_WINDOW_SECONDS` | rate limit registration window seconds | `60` |
| `APP_RATE_LIMIT_IMAGE_UPLOAD_MAX_ATTEMPTS` | rate limit image upload max attempts | `20` |
| `APP_RATE_LIMIT_IMAGE_UPLOAD_WINDOW_SECONDS` | rate limit image upload window seconds | `3600` |
| `APP_RATE_LIMIT_PUBLIC_SEARCH_MAX_ATTEMPTS` | rate limit public search max attempts | `120` |
| `APP_RATE_LIMIT_PUBLIC_SEARCH_WINDOW_SECONDS` | rate limit public search window seconds | `60` |
| `APP_RATE_LIMIT_PROPERTY_DETAIL_MAX_ATTEMPTS` | rate limit property detail max attempts | `300` |
| `APP_RATE_LIMIT_PROPERTY_DETAIL_WINDOW_SECONDS` | rate limit property detail window seconds | `60` |
| `APP_RATE_LIMIT_AUTHENTICATED_API_MAX_ATTEMPTS` | rate limit authenticated api max attempts | `300` |
| `APP_RATE_LIMIT_AUTHENTICATED_API_WINDOW_SECONDS` | rate limit authenticated api window seconds | `60` |
| `APP_RATE_LIMIT_ADMIN_MUTATION_MAX_ATTEMPTS` | rate limit admin mutation max attempts | `60` |
| `APP_RATE_LIMIT_ADMIN_MUTATION_WINDOW_SECONDS` | rate limit admin mutation window seconds | `60` |
| `APP_RATE_LIMIT_ACCOUNT_ACTIVATION_MAX_ATTEMPTS` | rate limit account activation max attempts | `10` |
| `APP_RATE_LIMIT_ACCOUNT_ACTIVATION_WINDOW_SECONDS` | rate limit account activation window seconds | `900` |
| `APP_RATE_LIMIT_FAVORITE_MUTATION_MAX_ATTEMPTS` | rate limit favorite mutation max attempts | `60` |
| `APP_RATE_LIMIT_FAVORITE_MUTATION_WINDOW_SECONDS` | rate limit favorite mutation window seconds | `60` |
| `APP_RATE_LIMIT_INQUIRY_SUBMISSION_BURST_MAX_ATTEMPTS` | rate limit inquiry submission burst max attempts | `5` |
| `APP_RATE_LIMIT_INQUIRY_SUBMISSION_BURST_WINDOW_SECONDS` | rate limit inquiry submission burst window seconds | `60` |
| `APP_RATE_LIMIT_INQUIRY_SUBMISSION_SUSTAINED_MAX_ATTEMPTS` | rate limit inquiry submission sustained max attempts | `30` |
| `APP_RATE_LIMIT_INQUIRY_SUBMISSION_SUSTAINED_WINDOW_SECONDS` | rate limit inquiry submission sustained window seconds | `3600` |
| `APP_RATE_LIMIT_WS_CONNECTION_ATTEMPT_MAX_ATTEMPTS` | rate limit WebSocket connection attempt max attempts | `20` |
| `APP_RATE_LIMIT_WS_CONNECTION_ATTEMPT_WINDOW_SECONDS` | rate limit WebSocket connection attempt window seconds | `60` |
| `APP_RATE_LIMIT_WS_MESSAGE_USER_MAX_ATTEMPTS` | rate limit WebSocket message user max attempts | `30` |
| `APP_RATE_LIMIT_WS_MESSAGE_USER_WINDOW_SECONDS` | rate limit WebSocket message user window seconds | `60` |
| `APP_RATE_LIMIT_WS_MESSAGE_CONVERSATION_MAX_ATTEMPTS` | rate limit WebSocket message conversation max attempts | `10` |
| `APP_RATE_LIMIT_WS_MESSAGE_CONVERSATION_WINDOW_SECONDS` | rate limit WebSocket message conversation window seconds | `60` |
| `APP_IMAGE_CLEANUP_ENABLED` | image cleanup enabled | `true` |
| `APP_IMAGE_CLEANUP_POLL_MS` | image cleanup poll (ms) | `5000` |
| `APP_IMAGE_CLEANUP_BATCH_SIZE` | image cleanup batch size | `20` |
| `APP_IMAGE_CLEANUP_MAX_ATTEMPTS` | image cleanup max attempts | `5` |
| `APP_IMAGE_CLEANUP_BACKOFF_MS` | image cleanup backoff (ms) | `1000` |
| `APP_IMAGE_CLEANUP_MAX_BACKOFF_MS` | image cleanup max backoff (ms) | `60000` |
| `APP_IMAGE_CLEANUP_LEASE_SECONDS` | image cleanup lease seconds | `60` |
