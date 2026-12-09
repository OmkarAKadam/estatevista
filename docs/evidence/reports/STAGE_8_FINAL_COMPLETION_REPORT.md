# EstateVista V2 — Stage 8 final completion report

**Date** 3 December 2026  
**Branch** `stage-8-dashboards-notifications`  
**Verdict** Stage 8 passed exact-snapshot regression and live acceptance within the approved scope. Formal closure is recommended, with defined deployment and browser verification follow-ups in Stage 9.

## Delivery and decisions

| Stage | Delivery and verification basis |
|---|---|
| 8.1 | Approved architecture and scope in the decision register. |
| 8.2 | Read-only buyer, agent and administrator dashboards with fixed role-scoped DTOs and bounded activity. The consolidated review corrected initialized-but-unread conversation totals. |
| 8.3 | Recipient-scoped notification REST, idempotent read updates, transactional message notification and post-commit WebSocket hints. Admins use REST polling. |
| 8.4 | Database-backed owner capability, bounded administrator/agent management, current-password confirmation, activation and a one-shot operator entry point. Lifecycle changes preserve historical relationships and invalidate affected authority transactionally. |
| 8.5 | Vanilla dashboard, notification, profile, owner and activation pages with role-specific navigation. |
| 8.6 | JDBC-authoritative idle and absolute limits, five authenticated sessions with oldest eviction, transport revalidation and private browser-state cleanup. |
| 8.7 | Consolidated source, evidence and PostgreSQL review, independent security passes, bounded corrections and a Stage 9 handoff. |

The register remains the architecture authority. S8-D01, D02, D03 and D04 govern dashboard APIs, DTOs, query-only aggregation and ownership. S8-D05, D06 and D07 govern notification REST, publication and minimal payloads. S8-D10, D11 and D12 govern the owner capability, historical lifecycle and privileged scope. D13 governs the session policy, D14 login timestamps and D15 the vanilla frontend. D16 governs owner persistence, D17 the operator flow, D18 activation and D19 lifecycle matrices and current-password checks. S8-D08 and S8-D09 remain pending owner decisions, excluded from implementation. Exact message retry uses the approved chat idempotency boundary. Notification read operations preserve the first timestamp without requiring general deduplication or pruning.

## Functions and acceptance

| Ledger | Controls and evidence | Disposition |
|---|---|---|
| A01 | Exact-role dashboard APIs, active account admission, principal-scoped aggregates, historical conversation and inquiry assignment, current property assignment, zero defaults, bounded recent activity and a 90-day window. Existing PostgreSQL tests assert snapshots, deterministic ordering, statement counts and denial. Missing read-state rows retain the approved zero default. Initialized rows with a null position count incoming visible messages. | Verified in real PostgreSQL dashboard integration and live role UI |
| A02 | Notification pagination, read/unread filters, timestamp preservation, idempotency and recipient isolation. A real HTTP test confirmed that dashboard and unread-count consume one bucket, that saturation produces 429 with Retry-After and no-store, and that the same session recovers. The dedicated test instance used three requests in four seconds. | Vetted via direct HTTP and service/REST integration |
| A03 | Notification transaction and post-commit publication, real WebSocket routing, recipient exclusion and final dispatch. Individual hints are checked against the persisted recipient at the channel and transport boundaries. Created hints also verify the resource ID. Bulk hints are server-derived and generic. Browser re-delivery of captured, genuine hint bodies uses the production frontend listener. This controlled input confirms coalesced reconciliation and stable read state separately from server-generated transport. | Verified in real WebSocket tests and separately in controlled frontend delivery |
| A04 | Architecture and migration review found no general notification deduplication, pruning, deletion or added triggers. | Excluded by owner decision |
| A05 | Owner control has three roles and an authoritative ADMIN capability. Current-password confirmation applies to each mutation. Buyer management and admin private chat remain denied. PostgreSQL lifecycle evidence covers guards, historical state, auditing, scoped SQL and concurrent transition behavior. | Verified in PostgreSQL suite and live HTTP concurrency |
| A06 | The actual packaged launcher recovered an existing ACTIVE ADMIN in a terminal after explicit authorization. It exited zero in non-web mode with one owner grant and one operator audit and issued no activation token. Redirected packaged bootstrap was refused. Concurrent bootstrap, repeated-bootstrap denial and pending-owner token rotation passed through the real PostgreSQL operator services. The recorded terminal was used for token-free recovery, so successful token-bearing packaged bootstrap/reissue is verified at the service boundary. | Verified per available safe terminal and PostgreSQL coverage |
| A07 | Activation uses 256-bit randomness, SHA-256 digest storage, a 72-hour validity window, single-use locked redemption, password policy and transactional credential initialization. Activation requires a fresh login. The live UI checks covering one-time display, safe delivery and cleanup used generated disposable values and retained only assertions. | Verified through activation API and actual Chromium forms |
| A08 | Buyer/agent idle 30 minutes, administrator and owner idle 15 minutes. Absolute 12 hours, five authenticated sessions and stable oldest-first eviction. Tests cover migration/legacy timestamps, CSRF and fixation, passive activity, unrelated sessions and login rollback. Restart evidence preserves the authentication lifetime. | Verified in durable session/lifecycle suite and live restart/rollback checks |
| A09 | Successful-login timestamps, immutable lifecycle revision audit records and audit correlation; evictions and session mutations roll back with their audit writes. Console redaction exercised on the exact snapshot. | Verified in PostgreSQL and live transactional fixtures |
| A10 | Chromium loaded live role dashboards, notification history, profile, owner directory and activation on the application. The responsive harness applies the ten approved widths. Keyboard verification includes modal focus, restored trigger focus and mobile Escape navigation. | Verified in Chromium and durable frontend tests within the stated scope |
| A11 | Stage 6 favorites, inquiries, property and authentication regression; Stage 7 conversation identity, original agent, participant checks, monotonic read state, admin restrictions and protected chat persistence. Live viewport test verifies an offscreen frame does not advance chat read state. Notification and chat read states remain separate. | Verified in targeted suites, live viewport and PostgreSQL historical lifecycle cases |
| A12 | V1–V19 compare to Stage 7 and V20 to Stage 8.4. Fresh Flyway migration and Hibernate validation use PostgreSQL. The migration upgrade fixture retains an existing administrator without granting ownership. | Verified by byte comparison, clean migrations and existing V19 upgrade fixture |
| A13 | The six actual back navigations recovered safe state after logout, idle cutoff, absolute cutoff, account switching, eviction and owner capability loss. Chrome 158.0.8127.89 reported `MainResourceHasCacheControlNoStore`, `JsNetworkRequestReceivedCacheControlNoStoreResource` and `BrowsingInstanceNotSwapped`. No persisted `pageshow` was observed. Firefox, Safari, assistive technology and comprehensive accessibility are Stage 9 follow-ups. | Ordinary history verified. Genuine BFCache carried to Stage 9 under §18 |
| A14 | Final source hashes, tool exit codes and logs are checked against the exact snapshot. Integrated and targeted repeats are reported individually. | Verified against the canonical snapshot and retained evidence |

### Sessions and the chat-only activity decision

Spring Session JDBC remains authoritative. HTTP and WebSocket boundaries enforce the logical cutoff before physical removal. The default socket revalidation interval is 10 seconds and the permitted configured ceiling is 60 seconds, before scheduler and sweep time. Physical cleanup is capped at 500 rows per tick. The approved policy still treats all STOMP events as passive. A chat-only session can expire while a user is messaging. The owner can consider making a first successful persisted user-initiated send qualify for idle renewal. Use the existing server-bound JDBC session and update its still-valid lease in the same transaction as persistence. Keep retries, heartbeats, read-state acknowledgments and incoming frames passive. Preserve the absolute cutoff and existing lock order. A change would benefit chat-heavy users and increase the eligible actions that sustain idle sessions. This review records the decision for later consideration.

### Browser security

The live browser suite exercises protected dashboards, property management, favorites, inquiries, chat, notifications, profile, owner pages and dialogs. Expiry, eviction, explicit logout, owner capability removal, deactivation and delayed successful responses clear or suppress private state. Durable coverage distinguishes a stale 401 from a current session loss and resource 403. The hidden-page visibility check lasted 48 seconds, covering the 45-second notification polling interval. The clipboard test captures a synthetic value in process memory. Sampled text and focus contrast ranged from 6.11:1 to 15.38:1. This is scoped Chromium, keyboard and contrast coverage.

## Separate security review

Two independent read-only reviewers inspected the Stage 8 source. A separate post-remediation review rechecked the changed paths.

| Finding | Severity | Root cause, correction and verification |
|---|---|---|
| Property assignment raced agent eligibility and role transition | Medium | Assignment validated a user without holding the lifecycle row lock. Creation and reassignment now lock the selected agent. Reassignment, inquiry and conversation creation take the property lock before the ordered user locks. Property edit, status, reassignment and archive acquire the property row before changing state. PostgreSQL race evidence checks that an ADMIN cannot retain a new agent assignment. |
| Dashboard unread totals omitted initialized-but-unread conversations | Medium | The unread query required an existing read position. It now differentiates a missing state row from an initialized state with no position. Both roles' existing integration tests assert both cases. |
| Transport did not independently validate item recipient and timestamp scalar | Medium defense in depth | Server-originated event routing was trusted after shape/session checks. The new final verification checks recipient/item ownership and the created item resource, plus exact event keys and scalar timestamps. Real sockets verify that a correctly shaped item for another recipient is dropped. Revocation fixtures use persisted, otherwise admissible hints. |
| Oversized notification offset returned a generic server error | Low | The adapter supports at most a signed integer offset. The service rejects larger offsets as bad input. The existing HTTP validation test covers the boundary. |
| Lifecycle callback could close a freshly established socket | Low | After-commit socket closure was selected by account. It now targets the session IDs actually removed in the lifecycle transaction. Subsequent authentication can establish fresh transport. |
| Suspected stale self-profile update overwrites lifecycle columns | Review rejected | The entity already uses Hibernate dynamic updates. The independent reviewer retracted the initial finding after rechecking the code. |

## Security finding register

The Stage 6 decision register defines F-1 as exact Origin/Referer validation, F-2 as login CSRF regeneration, F-4 as generic denial and no-store, F-6 as configurable logout cookie handling, F-7 as concurrent CSRF bootstrap/token-version protections and F-8 as audits, rates and proactive revocation. Stage 7 defines F-3 as authoritative transport invalidation. F-5 covers idle/absolute/cap enforcement.

| Finding | Final disposition |
|---|---|
| F-1, F-2, F-4 | Inherited controls verified in the integrated regression. |
| F-3 | Existing single-instance WebSocket invalidation verified. |
| F-5 | Approved single-instance role-specific idle, absolute and cap policies verified. |
| F-6 | Stage 9. |
| F-7 | Existing single-instance scope. Multi-instance extension remains Stage 9. |
| F-8 | Applicable audit, timestamps, rate limiting and proactive revocation verified through the inherited and final suites. |
| P-12 | Exact production origins, cookie and WSS topology are Stage 9 prerequisites. |

## Inventory, evidence and database

| Snapshot | Backend | Durable frontend |
|---|---:|---:|
| Stage 7 | 648 | 68 |
| Stage 8.2 | 660 | 68 |
| Stage 8.3 | 680 | 68 |
| Stage 8.4 | 683 | 68 |
| Stage 8.5 | 683 | 74 |
| Stage 8.6 | 687 | 76 |
| Stage 8.7 | 687 | 76 |

Git confirms three Stage 8.4 test declarations and four Stage 8.6 declarations were added with no declarations removed in those intervals. The Stage 8.4 suites pack V19 upgrades, actual lifecycle/transport and historical behavior into existing large tests. Stage 8.6 introduced role/activity, absolute/legacy, idle socket and concurrent login cases. Its REST fixtures changed from synthetic principals to persisted JDBC sessions while maintaining prior assertions. Stage 8.7 adds assertions to existing tests for unread state, notification offset and persisted recipient boundaries.

Stage 8.6 sanitized `STAGE_8_6_BACKEND_INITIAL.log` and `STAGE_8_6_BACKEND_VERIFIED.log` in place. The scrubber removed one and two raw transport UUID fields, preserving events and the results. No original backup was created by the scrubber. Stage 8.6 separately verified that the corrected console appender already redacted the diagnostic. Stage 8.7 runs the full suite with that appender in the snapshot. Final scope and credential scans cover the retained Stage 8.7 logs. The live fixtures generated secrets in memory.

| Canonical run | Command and evidence | Result |
|---|---|---|
| Full PostgreSQL | Maven offline verify from the canonical source snapshot, with real PostgreSQL and the test profile. `STAGE_8_7_BACKEND_CANONICAL.log` and exit file. | Exit 0. 687 passed, zero failures, errors or skips |
| Targeted PostgreSQL | Dashboard, notification, migration, property assignment, inquiry concurrency, chat, sessions and final WebSocket authorization. `STAGE_8_7_TARGETED_CLOSURE.log`. The existing eligibility race observer was rerun in `STAGE_8_7_BACKEND_LOCK_RETEST.log`. | 106 passed in the targeted run and two passed in the lock-observer rerun. Zero failed or skipped |
| Frontend | `node --test frontend/tests/*.test.mjs`; `STAGE_8_7_FRONTEND_FINAL.log`. | 76 passed, zero failed or skipped |
| Live HTTP rate | Dedicated service and `node docs/validation/stage87-rate.mjs`; `STAGE_8_7_RATE_CLOSURE.log`. | 429 and stable session recovery verified |
| Live application and browser | `STAGE_8_7_BROWSER_FINAL.log`, `STAGE_8_7_VIEWPORT_FINAL.log`, `STAGE_8_7_UI_CLOSURE.log`, `STAGE_8_7_HISTORY_FINAL.log` and `STAGE_8_7_HIDDEN_FINAL.log`. | 16 lifecycle scenarios and expanded responsive, keyboard, controlled notification event, hidden polling and actual navigation coverage |
| Live concurrency and restart | `STAGE_8_7_INTEGRATED_RACES.log`, `STAGE_8_7_CAP_CLOSURE.log` and `STAGE_8_7_RESTART_FINAL.log`. | Property and account races, rollback, fresh CSRF/session replacement and original clocks after restart |
| Scheduled cleanup | `STAGE_8_7_CLEANUP.log`. | 501 expired JDBC fixtures drained over two ticks, with the first sweep limited to 500 rows |
| Package and scope | `STAGE_8_7_OPERATOR_PACKAGE.log`, `STAGE_8_7_OPERATOR_CONSOLE.log`, `STAGE_8_7_STRUCTURE.log`, `STAGE_8_7_CONTRAST.log`, `STAGE_8_7_SCOPE.log`. | Packaged real-terminal recovery, redirected refusal, 22 JS syntax, eight HTML and two CSS structure checks and five contrast samples |

Earlier backend runs were superseded during remediation. One existing lock-observer test timed out because its PostgreSQL activity filter recognized `FOR UPDATE` only. The updated observer accepts the provider's equivalent `FOR NO KEY UPDATE` row lock and still requires a real observed wait, a committed eligibility change and failure of the original operation. The two targeted assertions passed. Initial browser runs failed while the disposable debugger port was unavailable. An older browser harness also assumed a same-page expiry response. The corrected harness asserts that private data are gone on either sign-in navigation or the existing in-page guard. The retry uses the same frontend and closure main source. Test totals exclude duplicate executions.

The backend command was run from the repository root with `mvn -o -B "-Dmaven.repo.local=$PWD/backend/target/stage84-m2" -f backend/target/stage87-canonical/pom.xml verify`. The targeted runs used the same offline cache with `test` and the recorded `-Dtest` selectors. Browser and live Node drivers and their individual exit files are retained under `docs/validation`. The final live snapshot used the same main Java and resource bytes as the canonical full run. The only difference between those build directories is the corrected test lock observer.

V20 introduces `owner_authorizations` and `account_action_tokens`. Existing V1–V20 migration files remain unchanged. All six reference images and five brand assets remain byte-for-byte intact and outside the Git index.

## Stage 9 handoff and Git

The [Stage 9 handoff](../STAGE_9_HANDOFF.md) separates production prerequisites, quality verification and owner decisions. Stage 9 implementation is outside this closure. Production, merge and remote synchronization require subsequent authorization.

- Stage 7 and both main references baseline `a8ab0af29713447210740878d082bb785e5de371`.
- Stage 8.7 starting HEAD `649424df88b772b3cdd2bcddf4e5260eacdaf8bf`.
- Stage 8.7 fixes `ec165210dbf39f43b0dda06a698afa75823e71f0` and closure documentation `23a34e706ce0361409f54fe18258c59ac2e73cf0`.
- Final HEAD `23a34e706ce0361409f54fe18258c59ac2e73cf0`. Fourteen Stage 8 commits, a clean tracked tree and index, and 11 preserved untracked design resources. Validation evidence remains ignored.
- The full commit history and source inventory are in `STAGE_8_7_COMMIT_FINAL.txt` and `STAGE_8_7_SOURCE_INVENTORY.txt`. Both main references retain the Stage 7 baseline.

Recommend formal closure of the approved Stage 8 scope. The feature branch is ready for owner review before separate merge or remote synchronization authorization. The [Stage 9 handoff](../STAGE_9_HANDOFF.md) governs outstanding production prerequisites and quality checks.
