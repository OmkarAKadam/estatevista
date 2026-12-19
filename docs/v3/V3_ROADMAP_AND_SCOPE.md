# EstateVista V3 Roadmap and Scope

| Field | Value |
|---|---|
| Document | V3 Roadmap and Scope |
| Status | **Stages 1-4, 5.0-5.2 and Sections A-H approved and closed by owner; Section I implemented and awaiting final consolidated owner acceptance; Stage 9.1 and Stage 9.2 approved and closed; Stage 9.3 authorized and in progress** |
| Baseline | `v2.0.0-s7` (`0b0a914540974f60ccbbc9b9608794768af1b515`) |
| Target release | `v3.0.0` |
| Stage 1 branch | `v3-stage-1-initialization-audit` |
| Date | 2026-12-09 |

## 1. Product vision

EstateVista V3 transforms the V2 Semester 7 local academic deliverable into a polished, maintainable, secure, and genuinely usable real estate platform. V3 preserves the working V2 product core (property discovery, role-based workflows, inquiries, chat, notifications, dashboards, admin management) while addressing verified backend quality/security/validation gaps, adding owner-approved platform capabilities, and completing a cohesive redesign.

## 2. Approved scope (owner-approved)

### 2.1 Technology and architecture (fixed)
- Retain existing Spring Boot backend, PostgreSQL, Flyway, HTML/CSS/JS frontend, and Cloudinary integration.
- Use Spring Security OAuth2/OIDC for Google Sign-In.
- Use Brevo HTTP API for transactional email.
- Use MapLibre + OpenFreeMap for map functionality.
- Use single-origin Spring Boot deployment.
- Target zero recurring infrastructure cost, subject to verified feasibility.
- Defer detailed frontend styling architecture decisions until Stage 6.

### 2.2 Approved new functionality
- Property comparison.
- Recently viewed properties.
- Simplified property visit scheduling.
- EMI calculator.
- Property sharing.
- Public agent profiles.
- Rule-based property recommendations.
- Basic property reporting and administrative moderation.
- Enhanced image-gallery functionality.

### 2.3 Approved additional development requirements
- Google authentication.
- Email workflows (activation/recovery/transactional as scoped by stages).
- Map integration.

### 2.4 Approved V2 backlog items carried into V3
- Backend architecture and code quality review/remediation.
- Email and activation delivery.
- Notification deduplication.
- Notification retention and pruning.
- Administrator audit history.
- Lightweight observability and retention.
- Functional email-based Contact form (only if approved by stage scope; V2 kept contact local-only).

## 3. Explicitly excluded scope
- React or other frontend-framework migration.
- Nearby amenities and address autocomplete.
- PostGIS.
- Provider-independent image storage.
- Multi-instance architecture.
- WebSocket idle-policy modification.
- AI-powered recommendation systems.
- Microservices.
- Unnecessary infrastructure services.
- Unapproved additional functionality.

No excluded item may be implemented without owner approval and evidence of a material technical conflict.

## 4. Ten-stage roadmap

| Stage | Name | Primary outcome | Exit gate |
|---:|---|---|---|
| 1 | Project initialization and backend audit | Verified baseline, authoritative V3 docs, comprehensive audits, prioritized Stage 2 scope | Owner review of Stage 1 report |
| 2 | Backend validation and quality improvements | Fix verified backend defects; enforce request/service/DB validation; add/adjust tests | Regression + validation evidence |
| 3 | Authentication and email integration | Google OAuth2/OIDC, account linking, email delivery/workflows, safe recovery/activation | Security and workflow tests |
| 4 | Map and location infrastructure | Property coordinates/model support, MapLibre/OpenFreeMap display, location validation | Map UX + API/DB verification |
| 5 | New feature development | Approved features (comparison, recently viewed, visit scheduling, EMI, sharing, public agent profiles, recommendations, reporting/moderation, gallery enhancements) | Feature acceptance + regression |
| 6 | Frontend design foundation | Design tokens/components/layout system for Verdant Atelier; accessibility/responsive rules | Owner-approved design foundation |
| 7 | Public website redesign | Home/listing/detail/about/contact/public agent pages redesigned | Responsive/a11y/functional verification |
| 8 | Authenticated interface redesign | Buyer/agent/admin dashboards and workflows redesigned | Role-flow regression verification |
| 9 | Consolidated testing and optimization | Full regression, security checks, performance sanity, docs reconciliation | Release-candidate evidence |
| 10 | Production deployment and closure | Single-origin deployment, env/secret runbook, smoke verification, v3.0.0 release | Owner acceptance |

## 5. Stage sequencing rules
- Stages execute in order unless the owner approves a documented dependency-driven reorder.
- A stage is only "started" after owner review/approval of the previous stage's completion report (or explicit owner instruction).
- The owner confirmed Stages 1â€“5 are approved and closed when assigning A-IV at the Stage 5 baseline.
- Stages 6-8 form a consolidated frontend redesign initiative preserving their original stage identifiers. Sections A-H development scopes are approved and closed by the owner. Section I final consistency, cleanup, verification and packaging work is implemented and awaits final owner acceptance of the consolidated A-I programme. Stage 9.1 and Stage 9.2 were approved and closed by the owner. Stage 9.3 is authorized and in progress; Stage 10 has not started. No prior Stage 1-8 closure is reopened or altered. About-page visual review remains an owner prerequisite recorded in the earlier decision. Section C, D, final A-I and Stage 9 execution evidence is local under ignored `docs/validation/` paths.
- Findings may be recorded for later stages, but fixes belong to the stage where they are approved.

## 6. V3 definition of done (release-level)
- Approved scope implemented or explicitly deferred with owner approval.
- Verified backend validation across API/service/DB layers for in-scope endpoints.
- No critical/high unresolved defects without owner-accepted risk.
- Existing V2 core flows preserved and regression-tested.
- Documentation, runbook, and evidence complete.
- Single-origin deployment verified with zero-recurring-cost constraints confirmed or documented.

## 7. Progress

| Stage | Status | Notes |
|---:|---|---|
| 1. Project initialization and backend audit | **Approved and closed** | Baseline verified, consolidated V3 docs/audits produced; only a test-environment correction permitted by Stage 1 remediation; no app behavior changes |
| 2. Backend validation and quality improvements | **Approved and closed** | Stage 2.1 and 2.2 scope in [V3_FINDINGS_AND_STAGE2_SCOPE.md](V3_FINDINGS_AND_STAGE2_SCOPE.md). Consolidated evidence is in ignored `docs/validation/v3/stage-2/stage-2.2-report.md`. |
| 3. Authentication and email integration | **Approved and closed** | Optional Google OIDC, explicit buyer linking, Brevo transactional email, buyer activation, invitations, verified buyer password recovery and Contact. The final visual refinement applies Verdant Atelier to all six transactional emails and groups password and Google Sign-In controls inside Profile. Live verification outcomes and limitations are recorded in `docs/validation/v3/stage-3/stage-3-completion-report.md`. |
| 4. Map and location infrastructure | **Approved and closed** at `4e3d2adc94e83782478fb4c61403a34aacfbc5b5` | Backend paired optional coordinates; Flyway V25; geographic viewport + existing filters; deterministic Demo/Full coordinates; pinned same-origin MapLibre 6.21.0; OpenFreeMap Liberty; discovery map + grouped markers; `Search this area`; detail maps; admin/agent location picker; explicit geolocation; minimal CSP/Permissions-Policy; [V3_STAGE4_2_MAP_LOCATION.md](V3_STAGE4_2_MAP_LOCATION.md); evidence `docs/validation/v3/stage-4/`. No Stage 5. |
| 5. New feature development | **Approved and closed** | Stage 5.1 delivered visits, reporting and moderation, public agent profiles, and audit history. Stage 5.2 delivered ranked suggestions, local comparison and recent history, EMI, sharing and gallery controls. Consolidated local verification and the functional handoff are recorded in `docs/validation/stage-5-report.md`. |
| 6. Frontend design foundation | **Sections A and B approved and closed** per the C.1 assignment. | See the [Verdant Atelier decision record](V3_DECISION_RECORD.md#5-verdant-atelier-frontend-foundation). Local A-IV evidence is indexed in `docs/validation/v3-redesign-a-iv-report.md`. The public navigation and compact footers are recorded in `docs/validation/v3-redesign-b-1-report.md`. Remaining shared components are recorded in `docs/validation/v3-redesign-b-2-to-b-5-report.md`. |
| 7. Public website redesign | **Approved and closed by the owner** at `c8dac27c4a97f7bef3785f9f34f1255cd7a75364` on 15 December 2026. | C.1-C.8 and consolidated Section C verification are complete. Final C.8-focused frontend regression passed 142/142; packaging copied 187 frontend resources. Owner C.8 approval and Section C closure are recorded in [the decision record](V3_DECISION_RECORD.md#c8-public-footer-redesign) and [findings register](V3_FINDINGS_AND_STAGE2_SCOPE.md#stages-6-8-section-c-closure-and-section-d-disposition). Historical and final C.8 evidence remains local in ignored `docs/validation/v3-redesign-c-8/` and `docs/validation/v3-c-8-refinement/`. |
| 8. Authenticated interface redesign | Sections D-H approved and closed; consolidated Section I implementation complete and awaiting final owner acceptance of Stages 6-8. | Buyer, Agent and Administrator workspaces retain role-specific APIs and authorization within the approved Verdant Atelier system. Section F closed at `c880bcd3690c79e144b34800758fb7ddb8be26a7`; its property-table refinement is `642c99d`. Section G was approved and closed when H was assigned. Section H was approved and its development scope closed when I was assigned; commits are `a77d148` (implementation) and `fe78445` (documentation). Section I confirms the 41-page inventory, uses fixture-based recovery to complete outstanding H frontend checks, passes the final 169-test frontend suite, and verifies the existing production package. No backend/database/API/security changes or safe cleanup targets were identified. Live integrations, full backend regression, deployment and broad cross-browser/accessibility checks remain Stage 9-10 work. See ignored `docs/validation/v3-stage-6-8-final-report.md`.
| 9. Consolidated testing and optimization | **Stage 9.1 and Stage 9.2 approved and closed; Stage 9.3 authorized and in progress** | Stage 9.1 accepted baseline and limitations remain in `docs/validation/v3-stage-9/stage-9.1-report.md`. The owner approved Stage 9.2 closure after its consolidated execution; its report records 832/832 backend tests, 88.37% line / 70.52% branch coverage, accepted 169/169 frontend baseline, 40/40 Validation matrix cases, integrations and distinct Agent reassignment. Though the initial report did not independently confirm the Buyer replacement-password login and new-Agent management view, the owner subsequently confirmed both through local browser verification; no password was requested or recorded. Confirmed empty property PATCH defect was fixed and specified in `docs/API_SPECIFICATION.md`. Stage 9.3 remains open pending owner review. Chrome/Edge each passed 34 final-package routes and all seven authenticated Buyer routes passed against the exact final JAR. Responsive emulation, 180/180 frontend, accepted unchanged-backend regression 832/832, 88.40% line / 70.54% branch coverage, final package parity and runtime checks passed. The 404 contrast and duplicate map attribution findings were corrected and focused checks pass; sticky navigation is intentional. Comparable final Lighthouse scores were Home 86, Properties 86 and Property Details 63 (a11y 100 on each); LCP and CLS targets pass, while proposed performance score >=90 is missed and detail TBT rose from 294ms to 834ms (open P2 owner disposition). Automated keyboard checks passed; human interactive, screen-reader, device and some browser checks remain open. See `docs/validation/v3-stage-9/stage-9-final-report.md` and ignored `docs/validation/v3-stage-9/stage-9.3/` evidence. No Stage 9.3/9 closure or Stage 10 start is recorded. Detailed local reports: `docs/validation/v3-stage-9/stage-9.1-report.md`, `stage-9.2-report.md`, and `stage-9-final-report.md`. Stage 10 has not started. |
| 10. Production deployment and closure | Not started |  |

### Stage 1 disposition

The owner approved and closed Stage 1 on 9 December 2026. The original PostgreSQL verification completed with 732 passes and one seeder assertion failure. The later clean-cluster verification completed with 733 passes, Flyway V1â€“V20 validated, and Hibernate validation enabled. Frontend verification passed all 80 tests. The final report and raw verification are local under `docs/validation/`. The initial failure remains part of the verification record.

### Stage 9.1 disposition

Stage 9.1 was executed on 18 December 2026 from branch `v3-stage-9-testing-optimization` at baseline `6327ddf26e79bf9bc8ae7d8dd90482716da9b950` for release `v3.0.0`. It used only disposable PostgreSQL databases, the freshly built production JAR, the existing HTTP verifier and Postman collection. No application functionality, tests, migrations or committed documentation behavior were weakened or changed. The owner approved and closed Stage 9.1. The closure addendum records a 118-component exact-version OSV query with no advisory matches and no arbitrary upgrades, production exclusion/secret review with no packaged tests, dev pages, validation artifacts, temporary DB config or credential values, and cleanup of the port-5505 application and port-55433 disposable cluster. No Stage 9.1 database was retained and `estatevista_demo` was untouched. Stage 9.2 continues the remaining collection folders, image-backed Demo/Full publication, real interactions, Full Seeder idempotency and live integrations. Stage 9.2 is authorized and in progress; Stage 9.3 and Stage 10 are not started. This record does not formally close Stage 9.2 or start later stages.

## 8. Deferred V2 items and V3 verification obligations

These backlog IDs preserve V2 carryovers and acceptance obligations. Sections 2â€“5 govern what is approved and when it may begin.

| ID | Disposition and acceptance obligation |
|---|---|
| V3-01 | Stage 10 hosted release. Verify the production profile on Render/Neon/Cloudinary, Linux Docker and WebP, TLS/WSS, secure cookies and forwarded headers, health, restart/rollback, and a hosted smoke run. |
| V3-02 | Multi-instance and rolling-update coordination are excluded. Prove that only one JVM serves protected traffic during deployment, restart and rollback. |
| V3-03 | Stage 3 activation, recovery and transactional delivery via Brevo. Verify secret handling, failure behavior and fallback operator procedures. |
| V3-04 | Provider-independent image storage remains excluded. Verify Cloudinary upload, delivery and deletion on the approved topology. |
| V3-05 | V3 Stage 2.2 implements durable per-recipient notification event deduplication (V21) and conservative bounded read-notification retention (V22 adds ordering index; no schema retention change), plus separate expired rate-limit cleanup. Unread notifications are retained indefinitely; read retention defaults to 365 days after `read_at`. Administrative audit retention remains separate. Verify final consolidated Stage 2 evidence; no owner approval is claimed. |
| V3-06 | Deferred read-only admin audit history, filters, paging, access control, redaction and retention. Preserve append-only audit events. |
| V3-07 | Rehearse owner-operator recovery, token issuance, credential rotation and secret injection for hosted deployment. |
| V3-08 | Faculty requirement. Stage 3 Google sign-in and account linking preserve role, status, session and revocation semantics. |
| V3-09 | Faculty requirement. Stage 2 server-side validation, including direct API rejection of alphabetic phone values and consistent field errors. |
| V3-10 | Stage 2 quality review. Use evidence for module boundaries, transactions, queries, N+1 risks, logging and dependency changes. |
| V3-11 | Stages 6â€“8 Verdant Atelier design foundation and redesign. Verify responsiveness, accessibility, CSP and API compatibility. Preserve the ownerâ€™s external design references until adoption is approved. |
| V3-12 | Stage 9 verify Firefox, WebKit/Safari, physical mobile devices, keyboard use, screen readers, reduced motion and genuine persisted BFCache. Confirm chat private-state cleanup, off-viewport read behavior and historical-agent reactivation where earlier evidence was incomplete. |
| V3-13 | Stage 9 establish and measure discovery, inquiry, chat and dashboard performance under representative catalogue size, concurrency and real-time fan-out. |
| V3-14 | WebSocket idle policy modification remains excluded. STOMP is passive for session idle expiry. |
| V3-15 | Define lightweight observability, log/metric alerts and retention for operational and audit data (SD-44). |
| V3-16 | Contact email is conditional on approved stage scope. V2 keeps the form local-only and property inquiries remain the persisted channel. |
| V3-17 | Review preserved brand and reference assets at design approval. Adopt or retire assets deliberately after assessing their use. |
| V3-18 | Release branch and tag housekeeping requires owner authorization. |
| V3-19 | Maintain authoritative documentation and preserve historical test results as recorded. |

Previously deferred chat items remain subject to separate owner approval: typing indicators, message editing/deletion, attachments, delivery/read receipts, conversation search, conversation status mutation and a new ordering-sequence column. Preserve existing cursor ordering, original-participant authority and message history.
