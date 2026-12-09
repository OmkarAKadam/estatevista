# EstateVista V2 authenticated workspace redesign

Implemented on `stage-9-testing-deployment` on 4 December 2026.

The [inquiry response and unified navigation follow-up](ESTATEVISTA_INQUIRY_NAVIGATION_CORRECTIONS.md) describes the subsequent owner-approved changes to messaging and navigation.

## Summary

The buyer, agent and administrator workspaces now share a role-aware Verdant Atelier layout. Overview pages show live counts and work queues, management pages prioritize records and forms, and the inquiry dialog exposes the authorized messaging path. The existing HTML, Bootstrap, ES modules, API contracts and session security remain the foundation.

## Audit findings and resolutions

| Finding | Resolution |
| --- | --- |
| Inquiry Oversight could render an empty sidebar on initial load | The inquiry controller had mounted navigation using the page’s declared role before the session resolved. The authentication revision then disposed the shell. The controller now mounts navigation after it verifies an active session with the expected role. |
| Post-login and overview links returned 404 in the Spring single-origin runtime | The static server resolves explicit `index.html` pages beneath nested dashboard directories. Shared links and default sign-in redirects now use those canonical files. |
| Some private pages still used the public navigation and footer | Favorites, buyer inquiries and both participant messaging routes use the same private shell as the role dashboards. |
| Inquiry details gave buyers and agents no obvious way to continue talking | The detail dialog displays the inquiry message, property context, status actions and the eligible conversation action together. |
| Category-specific form controls could show stale options after a quick category change | Pending subtype results are checked against the latest request. Inactive category fields are disabled and validation errors are shown beside their fields. |
| Existing listings with empty optional address fields could not save unrelated edits | The edit forms now use the API’s optional address and area rules. Browser acceptance saved and reverted a description with a blank address line and postal code. |
| Bootstrap and font CDN assets were blocked by the single-origin policy | The authenticated pages use local licensed assets. Select chevrons are local, and upload dimensions can be checked without creating a blob URL. |
| Duplicate session verification could tear down a valid chat on initial navigation | Chromium exposed a race between the shared shell and auth bootstrap. The shell now observes the auth state without starting another session check. |

## Interface changes

- **Shell and design system.** Forest navigation with grouped links, account identity, active states, notification count and logout. The compact topbar exposes profile access. Desktop uses a fixed-width rail and wider content. The mobile panel traps focus, dismisses with Escape and restores focus to the menu trigger. Native dialogs, focus outlines, field errors, text-labelled statuses and reduced motion are supported.
- **Buyer.** Overview shows counts from the role API, recently saved published listings, recent inquiries and activity. Favorites keep sorting, pagination, property details and removals, including private-safe placeholders for unavailable listings. Buyer inquiries combine property previews and conversation actions. Profile groups editable personal information separately from read-only account facts and supports cancel.
- **Agent.** Overview emphasizes assigned listings, inquiries and conversations. Assigned inventory preserves its supported status filter and property actions. Editing separates listing details, price, location, category-specific fields, description and amenities. The image manager retains upload, alt text, primary image, order and removal controls.
- **Administrator.** Overview includes account, property and inquiry totals and status breakdowns. Property and assignment pages retain paginated records, filters and contextual actions. Draft creation uses the same form sections as editing. Owners can select active agents from the existing directory when assigning or creating a property. Other administrators can enter a known agent ID. Existing account provisioning, activation and owner operations remain available through Account Management.
- **Messaging.** Desktop threads have a conversation rail. Mobile presents one pane with a visible return link. Property title, participant role, messages, timestamps and composer remain visible in the thread. Enter sends and Shift + Enter adds a line. The existing STOMP delivery, persistence acknowledgments, retry, recovery and read-state controls remain in use.
- **Notifications.** A unified history view distinguishes unread activity, supports filtering and the existing single and bulk read actions, and links eligible message alerts to participant conversations. Buyer and agent updates use the shared STOMP hub. The administrator indicator continues REST polling.
- **Performance and assets.** Management lists retain server pagination. Property thumbnails remain lazy-loaded where appropriate. The detail dialog enriches only the selected inquiry, and the conversation rail fetches only when useful on desktop. Bootstrap 5.3.3 and the Manrope, Cormorant Garamond and Crimson Pro Latin font files include their upstream licenses under `frontend/vendor`.

## Inquiry and messaging contract

Buyers submit inquiries against a property. The agent queue uses the inquiry’s recorded assignment. Inquiry creation, status updates and messages are separate operations under the existing contracts.

A buyer can open the permanent conversation for their property or use **Message agent** if eligible to start one. The frontend compares the published listing’s current agent with the inquiry’s assignment before offering a new conversation. For an existing thread with a different historical agent, it identifies that difference before opening the thread. Agents open a thread matching their property, buyer and historical assignment. With no matching thread, the page explains that the buyer can start one. Administrators keep inquiry oversight and status controls and receive no chat action.

A future agent-initiated workflow would require an owner decision on the historical assignment policy. The smallest compatible backend addition would start from an authorized inquiry ID, check the recorded buyer and agent and their eligibility, and retain the existing one-thread-per-buyer-and-property invariant. The current notification trigger covers new chat messages.

## Verification

- **Frontend regressions.** 77 tests passed. JavaScript syntax checks and Git whitespace checks passed. HTML checks covered unique IDs, local asset paths, a single sidebar per page, and associations for form and ARIA labels across all 22 private pages.
- **Chromium browser acceptance.** Buyer, agent and owner-authorized administrator signed in through the real login form against an isolated Spring Boot and PostgreSQL instance. All 26 role and page combinations loaded directly and refreshed successfully at 320, 375, 390, 480, 576, 768, 1024, 1280, 1440 and 1920 CSS pixels. The browser test checked document overflow, sidebar state, keyboard dismissal, back and forward navigation, denied role access, property validation, agent reassignment picker, profile cancel and a retry after an injected inquiry request failure.
- **Communication workflows.** The buyer opened the thread from an inquiry, sent a message and retrieved it after refresh. The agent saw the alert, marked it as read, opened the conversation from the inquiry and sent a reply visible to the buyer. A second inquiry demonstrated the agent’s empty-thread guidance. Inquiry Oversight provided no participant chat action.
- **Property scale.** With 103 disposable listings, the administrator list showed records 1–20, advanced to records 21–40, and returned to page one for a keyword match. The same match displayed as a mobile record at 390 px.
- **Visual review.** Temporary 1440 px and 390 px screenshots were inspected across all three roles. The review caught a clipped sidebar during a viewport change, missing dropdown chevrons under CSP, an overflowing narrow conversation row, and redundant connection copy. These were corrected. The public home, listings and a property details route passed a browser smoke check, including the buyer’s messaging action on the property. Legacy public CDN assets still produce browser policy warnings on same-origin pages.
- **Verification boundaries.** The browser run used fixture accounts and local listing images. Physical devices, Firefox, WebKit, assistive technologies, a confirmed persisted BFCache restore and the operator’s demo-account sign-ins were outside the verified browser results.
- **Backend regressions.** Maven `verify` passed all 713 tests with zero failures, errors or skips on disposable PostgreSQL 18.3. An earlier run had 12 JUnit temporary-directory cleanup errors on Windows. Moving Java’s temporary directory under writable `backend/target` resolved them. The V19 migration integration test passed on the isolated cluster.

### Page-by-page matrix

The responsive column covers Chromium viewport checks. Functional checks listed individually are narrower than auditing every possible mutation. Shared pages were exercised as buyer, agent and owner-authorized administrator.

| Page | Role | Redesign | Functional verification | Responsive | Remaining limits |
| --- | --- | --- | --- | --- | --- |
| Overview | Buyer | Live summary, saved previews, activity | Counts, previews, direct load and refresh | 10 widths | Demo dataset pending |
| Saved properties | Buyer | Responsive property grid and visible removal action | Published and unavailable entries, local photos | 10 widths | Cloudinary and removal in live demo pending |
| My inquiries | Buyer | Filterable inbox and detail dialog | Authorized conversation action, send, refresh, failure/retry | 10 widths | Demo dataset pending |
| Conversations | Buyer | Workspace inbox | Authorized conversation links | 10 widths | Contract omits names and message previews |
| Conversation | Buyer | Desktop rail and mobile thread | Composer, send, persistence and history | 10 widths | Demo dataset pending |
| Overview | Agent | Operational counts and shortcuts | Loaded against assigned fixtures | 10 widths | Demo dataset pending |
| Assigned properties | Agent | Compact records and mobile listing cards | Table/list and scoped API response | 10 widths | Last updated absent from list API |
| Edit property | Agent | Grouped form and sticky save area | Saved and reverted a description change | 10 widths | Full replacement covered by backend suite |
| Property images | Agent | Image management grid | Assigned property and local photo | 10 widths | Real upload and storage unverified |
| Inquiry inbox | Agent | Queue and detail dialog | Existing thread link and buyer-start guidance | 10 widths | Agent initiation requires product decision |
| Conversations | Agent | Workspace inbox | Authorized conversation links | 10 widths | Contract omits names and message previews |
| Conversation | Agent | Desktop rail and mobile thread | Opens inquiry-matched thread and sends a reply | 10 widths | Demo dataset pending |
| Overview | Administrator | Inventory, accounts and inquiry breakdowns | Owner access and API-backed metrics | 10 widths | Demo dataset pending |
| Properties | Administrator | Compact operational table and mobile records | Pagination and keyword filtering at 103 records | 10 widths | Agent and updated timestamp absent from list API |
| Assignments | Administrator | Assignment dialog and active-agent picker | Authorized property and owner directory controls | 10 widths | Reassignment against live data unverified |
| Create property | Administrator | Grouped draft form | Native validation, inline feedback, category change | 10 widths | Actual creation and publication covered by backend suite |
| Edit property | Administrator | Property sections, image and lifecycle access | Existing listing form and metadata | 10 widths | No demonstration data mutations |
| Property images | Administrator | Image management grid | Existing image and controls | 10 widths | Real upload and storage unverified |
| Inquiry Oversight | Administrator | Table and inquiry detail dialog | Sidebar, active state, history navigation and no chat link | 10 widths | Demo dataset pending |
| Account Management | Owner-authorized administrator | Shared shell, account directory and details | Owner-scoped landing and directory | 10 widths | Browser provisioning and activation unexecuted |
| Notifications | All three roles | Notification history and read controls | Role access, message alert and single-read action | 10 widths | Bulk action and long-running admin polling covered by automated tests where applicable |
| Profile | All three roles | Editable fields and read-only account panel | Form rendering for each role and buyer cancel | 10 widths | Profile API limits editing to name and phone |

## Safety and deployment limits

The Java backend, migrations, seeders and authorization rules were left intact. All writes in browser and automated regression testing were isolated to disposable PostgreSQL databases. A read-only count in `estatevista_demo` returned 40 properties, 35 published and five drafts, plus 139 image references, eight favorites, six inquiries, three conversations, 25 messages and 21 notifications. The brief listed 15 notifications. One public Cloudinary image returned HTTP 200. Cloudinary assets and the original `estatevista` database were left intact. At the time of this redesign the policy used `default-src 'self'` for images, so same-origin Chromium testing used local property photos. Cloudinary rendering and public CDN compatibility remained deployment checks. *(V2.2 amendment, 9 December 2026: the Content Security Policy now also permits the exact `https://res.cloudinary.com` image host; see `V2_2_COMPLETION_REPORT.md`.)*

The HTML, CSS and JavaScript changes are listed by commit below. Preserved pre-existing untracked logos, favicon variants and reference material stay outside the implementation.

## Local startup

1. Start PostgreSQL. Ask the operator to provide the authorized database and Cloudinary configuration in the current shell. Use only the prepared `estatevista_demo` database for the live demo. The current `backend/.env` points at the original database.
2. From the repository root, run the following in PowerShell with Java 21+ and Maven installed.

```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:SERVER_PORT = '8080'
$env:DB_URL = 'jdbc:postgresql://localhost:5432/estatevista_demo'
$env:APP_CORS_ALLOWED_ORIGINS = 'http://localhost:8080,http://localhost:5500'
$env:APP_WEBSOCKET_ALLOWED_ORIGINS = 'http://localhost:8080,http://localhost:5500'
$env:SESSION_COOKIE_SECURE = 'false'
if (-not $env:DB_USERNAME -or -not $env:DB_PASSWORD) {
    throw 'Load the operator-supplied database credentials in this shell first.'
}
mvn.cmd -f backend/pom.xml -DskipTests package
if ($LASTEXITCODE -ne 0) { throw 'The build failed.' }
java -jar backend/target/estatevista-backend-0.1.0-SNAPSHOT.jar
```

3. Open `http://localhost:8080/login.html` and sign in with the operator-provided demo credentials. Buyer, agent and administrator overview URLs end in `/index.html`. For local demonstrations that require Cloudinary images and the unchanged public site’s CDN assets, open a second PowerShell window, run `node frontend/dev-server.mjs` and visit `http://localhost:5500/login.html`. Keep both origins on the configured exact allowlists.
4. For regression tests, use separate disposable databases. Run `node --test frontend/tests/*.test.mjs` from the root. Run `mvn -B verify` from `backend` with `TEST_DB_URL`, `TEST_DB_USERNAME` and `TEST_DB_PASSWORD` pointing to a disposable test database. On Windows, set the Java temporary directory to a writable directory under `backend/target` if JUnit cannot clean its normal temporary folders.

### Repeat the browser run

Install Playwright outside the production application. Run `node frontend/tests/workspace.browser.mjs` with `EV_QA_ALLOW_WRITES=1` after starting a server on an isolated database. Provide `EV_QA_BUYER_EMAIL` and `EV_QA_BUYER_PASSWORD`, with corresponding `AGENT` and `ADMIN` values, through the environment. The administrator needs owner authorization. Set `EV_QA_PROPERTY` to an assigned published listing with a local image, a saved favorite, and an inquiry from the buyer. A second inquiry for another property must have no conversation. Override `EV_QA_PROPERTY_TITLE` and `EV_QA_OTHER_PROPERTY_TITLE` if the fixture titles differ from the defaults. Optional variables include `EV_QA_URL`, `EV_QA_PLAYWRIGHT`, `EV_QA_CHROMIUM` and `EV_QA_SCREENSHOTS`. The browser run writes private test data and should stay on the isolated application.

## Git and readiness

- **Branch** `stage-9-testing-deployment`
- **Implementation** `d4ea9d9`. The commit includes 55 frontend files. The file-by-file inventory is available with `git show --name-status d4ea9d9`. It covers the 22 authenticated HTML entries, shared CSS and JavaScript, licensed assets and tests.
- **Working tree** The expected untracked entries are the original reference folder and five brand files. The consolidated report is in the following documentation commit.
- **Readiness** Ready for a fixture-backed local demonstration and screenshots. A full demonstration-data sign-in rehearsal and real Cloudinary rendering remain unverified. Stage 9.4 and deployment are outside this work.
