# EstateVista V2 final application audit

## Executive verdict — REMEDIATION REQUIRED

The core local workflows passed with synthetic same-origin photos. The packaged content policy blocked provider-hosted photograph URLs in both property discovery and the detail gallery. Chromium substituted placeholders, which is a demonstration blocker when using the application's standard provider-backed listings. An unknown public page returned HTTP 401, the documented administrator audit history returned HTTP 404, and the Contact confirmation included misleading wording. The audit confirmed one P1, two P2 and one P3 finding. [Defect register](FINAL_DEFECT_REGISTER.md)

The local fixture run established that the property, inquiry, messaging, notification and account workflows operate together. The evidence for that run does not establish live Cloudinary upload, deletion or deployed runtime behavior.

## Scope, baseline and environment

| Item | Verified environment |
| --- | --- |
| Branch and commit | `stage-9-testing-deployment`, `671cc09` |
| Runtime and tools | Windows 11 x64, Java 23.0.2, Maven 3.9.14, PostgreSQL 18.3, Node.js 24.13.0, Spring Boot 4.1.2 |
| Browser and widths | Chromium 156.0.8078.4, Playwright, 360, 390, 768, 1024, 1440 and 1920 CSS px |
| Isolation | Packaged server bound to loopback. Separate disposable regression and live PostgreSQL databases. Synthetic browser accounts and fixture listings. Provider storage disabled. |
| Source integrity | 135 tracked frontend build inputs matched the running JAR before testing. Source files, Git index and branch head were preserved. |

The audit used implemented behavior and checked it against the [PRD](../../PRD.md), [FRD](../../FRD.md), [architecture](../../SYSTEM_ARCHITECTURE.md), [testing strategy](../../TESTING_STRATEGY.md), [Stage 4](../../STAGE_4_DECISION_REGISTER.md), [Stage 6](../../STAGE_6_DECISION_REGISTER.md), [Stage 7](../../STAGE_7_DECISION_REGISTER.md) and [Stage 8](../../STAGE_8_DECISION_REGISTER.md) decisions, [Stage 9 handoff](../../STAGE_9_HANDOFF.md) and [Stage 9.3 completion](../STAGE_9_3_COMPLETION_REPORT.md). The previous [workspace](../../ESTATEVISTA_AUTHENTICATED_REDESIGN.md), [inquiry](../../ESTATEVISTA_INQUIRY_NAVIGATION_CORRECTIONS.md) and [UI refinement](../../ESTATEVISTA_UI_UX_REFINEMENT.md) reports were baseline context. Their test counts are historical.

## Automated and live results

The backend passed 718 of 718 tests in a single fresh Maven run with zero failures, errors or skips. Fresh-only JaCoCo reported 87.34% line coverage and 69.06% branch coverage. The frontend passed 79 of 79 tests. The distinct audit scenario ledger records 37 passed, four failed, two blocked, two out of scope and two unexecuted checks. Syntax passed for 66 JavaScript files. Static validation checked 31 packaged HTML pages and 503 local asset, fragment or navigation references with zero unresolved references. Chromium parsed all 14 first-party stylesheets. [Test execution ledger](FINAL_TEST_EXECUTION_LEDGER.md)

| Workflow | Result and limits |
| --- | --- |
| A — Property lifecycle | Admin creation, role restriction, reassignment, assigned edit, image metadata, publish guard, publication, browser discovery, unpublish and republish passed. An unsupported file returned 415. A valid upload reached the disabled-provider 503 boundary. A same-origin image seeded in the disposable database allowed the publication path to be exercised. |
| B — Buyer inquiry | Submission returned 201, another active submission returned 409, the agent moved the inquiry to In progress, and the buyer saw the new status. The existing browser acceptance also verified agent initiation and buyer reply. |
| C — Real-time communication | The buyer began a separate conversation. Both messages arrived and persisted after reload, and administrator transcript access was denied. |
| D — Notifications | The correct buyer had a message notification. Cross-recipient mutation was denied. Mark-one and bulk read succeeded and the count reached zero. |
| E — Account lifecycle | Owner provisioned and activated an eligible account. Token reuse returned 400 and sign-in succeeded after activation. Profile readback, two simultaneous sessions, suspension, owner capability grant and revocation passed. |
| F — Session and authorization | Logout invalidated its own REST session. Logout, a forced expiry of one disposable session lease and agent deactivation each closed a connected WebSocket. Subsequent protected REST returned 401. |

The public and signed-in browser acceptance runs both passed. The signed-in run covered direct loads, refresh, back/forward, role navigation, the delayed session layout, delayed inquiry module initialization, fixture property editing, dialog behavior and recovery after an injected inquiry endpoint error. The public run covered listing search, filters, sorting controls, server-side pagination, image selection, focus, reduced motion and the mobile menu. Follow-up runs checked local contact validation, actual browser registration, coarse-pointer interaction and the confirmed failure scenarios. [Public browser log](evidence/public-browser.txt) · [Workspace browser log](evidence/workspace-browser.txt) · [Retests](evidence/live-retests.txt)

## Security, persistence and runtime

Live checks confirmed reject paths for guest access, agent access to administrator APIs, missing-CSRF state changes, unapproved CORS origin, cross-recipient notification updates and administrator access to a private transcript. Local cookies were HttpOnly with SameSite=Lax. The private administrator dashboard returned `Cache-Control: no-store`. The eleventh failed sign-in for an isolated identity returned HTTP 429 with `Retry-After`. Activation was one-use, owner privilege was separate from the administrator role, and session termination was enforced on REST and connected WebSockets. [Independent contract checks](evidence/contract-cases.txt)

The live database had 20 successful Flyway migrations and 17 foreign keys in the sampled core tables. The audit found zero duplicate favorites, active inquiry pairs, buyer/property conversations or primary images for the same property. Account lifecycle audit rows existed, and a sampled key-name check found zero rows with the exact sensitive key names queried. After restarting the packaged app against the same disposable database, the published listing returned HTTP 200 and the two verified messages remained persisted. A separate orderly local shutdown completed with the broker and connection pool stopping. [Restart evidence](evidence/restart-result.json) · [Database integrity evidence](evidence/database-integrity.txt) · [Session results](evidence/session-and-admin-cases.json)

## Responsive and usability assessment

Chromium covered nine public/authentication pages and 26 signed-in role/page combinations at all six requested widths. The suites found no document-level horizontal overflow in the tested fixtures. Separate checks exercised the primary menu, modal dismissal, restoration of keyboard focus, gallery controls and coarse-pointer interactions. The mobile Studio photograph rendered after decoding. The [frontend refinement register](FRONTEND_REFINEMENT_REGISTER.md) classifies each of the 31 deployed pages and limits recommendations to affected states.

## Local performance observations

| Measurement | Sample | Result |
| --- | --- | --- |
| Packaged startup | Two Spring Boot startup markers | 24.596 s initial, 49.563 s on the observed restart |
| Listing HTTP | Five warm sequential reads through response body | Median 45 ms, range 37–70 ms |
| Search HTTP | Five warm sequential reads through response body | Median 46 ms, range 39–114 ms |
| Buyer profile HTTP | Five warm sequential reads through response body | Median 23 ms, range 23–26 ms |
| Local WebP HTTP | Five warm sequential reads through response body | Median 14 ms, range 14–17 ms |
| Browser navigation | One recorded DOM navigation | DOM content loaded 428 ms, load 431 ms |
| Sign-in to dashboard render | One run for each of buyer, agent and admin | 1,979–2,083 ms |
| Agent reply to buyer render | One active two-context delivery | 736 ms |

These are loopback measurements on a small fixture catalogue with background regression activity. Browser conditions, network, storage, real catalogue size and concurrent use differ in production. The workspace acceptance also asserted exactly one initial `/auth/me` request on the tested role-to-home transitions. [Raw performance observations](evidence/local-performance.json)

## Prioritized remediation

1. **Phase A — High-priority correction.** Align the packaged content policy with the approved media delivery topology. Rerun a thumbnail and gallery test using the approved source, plus a control asserting that unapproved image origins remain blocked.
2. **Phase B — Remaining functional corrections.** Restore branded 404 handling for unknown public document routes with separate API and WebSocket denial tests. Confirm whether the documented dedicated audit history is a demonstration acceptance requirement. Reconcile the specification with the approved scope before deciding whether to expose a read-only endpoint.
3. **Phase C — Selective frontend refinement.** Correct the Contact confirmation copy and inspect the affected state at 390 and 1440 px. Keep the existing layouts for pages rated acceptable.
4. **Phase D — Consolidated verification.** Recheck the affected routes, repeat the A–F workflows with approved media, rerun the backend and frontend suites, and collect final demonstration screenshots. Add other engine, device or accessibility checks when those environments are available.

## Evidence and final scope

See the [execution ledger](FINAL_TEST_EXECUTION_LEDGER.md), [defect register](FINAL_DEFECT_REGISTER.md), [frontend register](FRONTEND_REFINEMENT_REGISTER.md), [academic evidence](ACADEMIC_TESTING_EVIDENCE.md) and [evidence index](evidence/README.md). Provider operations, hosted deployment, production TLS/WSS, Firefox, WebKit, physical devices and assistive technology were not verified. The pre-existing authenticated redesign document edit and reference/brand originals were preserved. The audit deliverables live under the repository's existing ignored `docs/validation/` tree, so their absence from ordinary `git status` is expected.
