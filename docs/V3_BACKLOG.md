# EstateVista V3 — Preliminary Backlog

**Status:** preliminary backlog for planning only. This is **not** an approved
V3 implementation roadmap and does not authorise work, dependencies or
deployment changes.

**Source:** the 9 December 2026 V2 pre-closure audit, the V2.2 remediation
cycle, the Stage 9 handoff and the Stage 9 production security checklist.
Items deferred from V2 are preserved here rather than silently dropped.

**Entry criteria:** the V2 release tag exists, the working tree is clean, the
FA-001–FA-004 dispositions are recorded in the V2.2 completion report, and the
curated evidence bundle is preserved.

---

## V2.3 closure note (9 December 2026)

EstateVista V2 has been released as the Semester 7 local academic deliverable.
This backlog remains preliminary planning input for V3; **the priority ordering
below is not an approved V3 roadmap** and authorises no implementation.

**Mandatory faculty-requested inputs for V3 planning:**

- **Google Sign-In** (see V3-08).
- **Comprehensive server-side input validation**, including rejection of
  alphabetic characters in mobile/phone number fields submitted through direct
  API requests and Postman (see V3-09).

**Approved design foundation:** the Verdant Atelier direction and the
owner-created design assets are preserved outside the V2 release at
`D:\Main\Main Projects\Internship Work\7th SEM\EstateVista_V3_Preservation\design-assets\`.
They are inputs to V3-11 (frontend redesign completion), are not part of the V2
release, and were not modified. Per-file hashes are recorded in that location and
summarised in `ESTATEVISTA_V2_FINAL_RELEASE_REPORT.md`.

**Outstanding V3 obligations:** all hosted, production and operational items
(V3-01 through V3-07), plus the quality and verification items V3-10 through
V3-15, remain open. V2 made no production-readiness claim.

---

## Priority 0 — Release and hosted readiness

### V3-01 — Hosted deployment and production verification
Provision and verify Render (single-origin Spring Boot container), Neon
PostgreSQL and Cloudinary; exercise TLS/WSS, secure session cookies, forwarded
headers, health checks, restart/rollback and a hosted smoke run. Includes Docker
runtime build/start on Linux and WebP behaviour.
**Source:** Stage 9.3 report §13; Stage 9 production security checklist P-12,
F-6, F-7, F-8; audit C1. **Exit:** a recorded hosted deployment with
production-profile configuration and successful smoke evidence.

### V3-02 — Multi-instance and rolling-update coordination
Decide and implement either a single-instance deployment contract or distributed
coordination for session revocation, CSRF locking, WebSocket state and scheduled
work. F-7 currently accepts one serving JVM only.
**Source:** Stage 9.2 report; Stage 9 handoff; audit C9. **Exit:** documented
topology decision plus a verified rolling-update or explicit single-instance
constraint.

### V3-03 — Email and activation-token delivery
Select an email provider and wire account activation, password reset and
operator-token delivery. The approved V2 fallback is an operator channel.
**Source:** Stage 9 handoff; audit C7. **Exit:** provider decision, secret
management, delivery tests and failure handling.

### V3-04 — Offline/provider-independent image storage
Add a storage adapter that does not depend on Cloudinary availability, or an
approved local/object-storage fallback with safe URL serving under the CSP.
**Source:** Stage 9.3 report; audit C8. **Exit:** adapter selection, migration
plan and end-to-end upload/read/delete tests.

### V3-05 — Notification deduplication and retention decisions
Resolve S8-D08 (durable deduplication) and S8-D09 (retention/pruning).
**Source:** Stage 8 decision register; audit C6. **Exit:** owner-approved
decisions, schema/index changes, scheduled job and tests.

### V3-06 — Audit-history functionality and retention
Implement the deferred standalone, paginated, read-only `GET /admin/audit-logs`
view and decide audit retention/telemetry policy. Preserve append-only
semantics, redaction and admin-only access.
**Source:** FR-AUDIT-004; API_SPECIFICATION §15; audit FA-004/C12. **Exit:**
endpoint, UI page, pagination/filter contract, retention decision and security
tests.

### V3-07 — Operator and secret-management rehearsal
Rehearse `owner-operator`, activation-token issuance, credential rotation and
secret injection in the hosted environment.
**Source:** Stage 9.1 ledger; Stage 9 handoff. **Exit:** recorded operator
runbook and rehearsal evidence.

---

## Priority 1 — Product, quality and validation

### V3-08 — Google Sign-In
Add Google identity federation with account linking, role/status checks, session
creation and revocation that match the existing security model.
**Source:** V3 requirement; audit C2. **Exit:** approved provider configuration,
security review and end-to-end tests.

### V3-09 — Comprehensive server-side validation
Complete validation coverage, including rejecting alphabetic characters in
mobile/phone fields via direct API calls, normalisation, consistent field-level
errors and negative tests. Current admin phone fields use only `@Size(max=20)`.
**Source:** audit C3; FR-VAL-001. **Exit:** validation matrix, DTO/entity rules
and direct-API negative tests.

### V3-10 — Backend architecture, quality and optimization review
Review module boundaries, duplication, transaction boundaries, query efficiency,
N+1 risks, caching, logging and dependency hygiene. Address findings with
measurements rather than speculative rewrites.
**Source:** audit C5. **Exit:** written review, prioritized actions and
before/after measurements.

### V3-11 — Verdant Atelier frontend redesign completion
Complete the approved redesigned experience across remaining public and
workspace surfaces, preserving accessibility, CSP compatibility and the existing
API contracts.
**Source:** Stage 9.1 ledger UX row; audit C4. **Exit:** design sign-off,
responsive/browser verification and regression suite.

### V3-12 — Cross-browser, device and assistive-technology verification
Verify Firefox, WebKit/Safari, physical mobile devices, keyboard-only use,
screen readers and reduced-motion behaviour. Record genuine BFCache restoration
on an eligible browser or keep the limitation documented.
**Source:** audit C10; Stage 9.1 ledger BFCache row; audit B9. **Exit:**
browser/device matrix with pass/fail evidence and remediation.

### V3-13 — Performance and load testing
Establish response-time, throughput and concurrency baselines for discovery,
inquiry, chat and dashboard paths; test realistic catalogue sizes and realtime
fan-out.
**Source:** final audit performance observations; audit C10. **Exit:** repeatable
load scripts, thresholds and recorded results.

### V3-14 — WebSocket idle-policy review
Decide whether STOMP traffic renews session idle time or only persisted user
sends do; implement and test the chosen policy.
**Source:** Stage 9 handoff; audit C11. **Exit:** owner-approved policy and
transport tests.

### V3-15 — Production observability and retention
Define structured logging fields, log retention, metric/health alerting and
audit telemetry retention. SD-44 remains a policy decision.
**Source:** Stage 9.1 report; audit C12. **Exit:** approved policy and
configuration.

---

## Priority 2 — Conditional and housekeeping

### V3-16 — Contact-form backend (conditional)
V2 intentionally keeps the Contact form local-only; property inquiry is the
persisted contact path. Add a backend only if product scope changes.
**Source:** audit D5. **Exit:** approved requirement and abuse/rate-limit design.

### V3-17 — Adopt or retire unreferenced brand assets
Evaluate the untracked `logo.png`, `logo.svg`, `estatevista-favicon.*` and
`frontend/assets/Reference Pages/` inputs. They are preserved outside the V2
release and are not referenced by the application.
**Source:** audit D1/D2. **Exit:** design decision, optimisation and deliberate
adoption or archival.

### V3-18 — Merge/tag hygiene and historical-branch cleanup
After V2 closure, keep `main` fast-forwarded and tagged, and remove merged local
stage branches if they no longer carry value.
**Source:** audit D3. **Exit:** clean branch list and retained release tag.

### V3-19 — Historical documentation refresh
Reconcile remaining stage-era documents that intentionally preserve historical
counts and topology references. Historical completion reports must retain their
original numbers; only forward-looking indexes should be updated.
**Source:** audit B6/B7; V2.2 remediation. **Exit:** consistent current-status
index with historical reports unchanged.

---

## Not in the V3 backlog

The following are explicitly out of scope unless a new owner decision changes
the product direction:

- Reintroducing React or another frontend framework.
- Replacing PostgreSQL, Flyway, Spring Security or the modular-monolith style.
- Public registration of privileged roles.
- Administrator access to private conversation content.
- Physical deletion of retained business history.
