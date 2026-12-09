# EstateVista V3 Roadmap and Scope

| Field | Value |
|---|---|
| Document | V3 Roadmap and Scope |
| Status | **Approved and closed for planning** (Stage 1 executed; awaiting owner review) |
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
- Stage 1 is executed and awaiting owner review; Stage 2+ are **not started**.
- Findings may be recorded for later stages, but fixes belong to the stage where they are approved.

## 6. V3 definition of done (release-level)
- Approved scope implemented or explicitly deferred with owner approval.
- Verified backend validation across API/service/DB layers for in-scope endpoints.
- No critical/high unresolved defects without owner-accepted risk.
- Existing V2 core flows preserved and regression-tested.
- Documentation, runbook, and evidence complete.
- Single-origin deployment verified with zero-recurring-cost constraints confirmed or documented.

## 7. Progress (merged from former V3_PROGRESS_TRACKER.md)

| Stage | Status | Notes |
|---:|---|---|
| 1. Project initialization and backend audit | **Executed — remediation/verification run; awaiting owner review** | Baseline verified, consolidated V3 docs/audits produced; only a test-environment correction permitted by Stage 1 remediation; no app behavior changes |
| 2. Backend validation and quality improvements | Not started | Blocked on owner review/approval of Stage 1; proposed scope in [V3_FINDINGS_AND_STAGE2_SCOPE.md](V3_FINDINGS_AND_STAGE2_SCOPE.md) |
| 3. Authentication and email integration | Not started |  |
| 4. Map and location infrastructure | Not started |  |
| 5. New feature development | Not started |  |
| 6. Frontend design foundation | Not started |  |
| 7. Public website redesign | Not started |  |
| 8. Authenticated interface redesign | Not started |  |
| 9. Consolidated testing and optimization | Not started |  |
| 10. Production deployment and closure | Not started |  |

### Stage 1 checklist
- [x] Verified V2 baseline tag/commit/branch state
- [x] Created/reused safe V3 Stage 1 branch
- [x] Ran existing frontend regression suite
- [x] Ran existing backend regression suite (PostgreSQL-backed); baseline failure recorded; re-verification after remediation
- [x] Reviewed backend architecture/code quality
- [x] Reviewed DB schema/migrations/entities
- [x] Inventoried APIs and validation gaps
- [x] Reviewed security architecture
- [x] Reviewed frontend structure/maintainability
- [x] Produced findings register and Stage 2 corrective scope
- [x] Recorded limitations and evidence
- [x] Stage 1 documentation consolidated; execution-report policy recorded; findings classification corrected (F-01)

### Stage 1 disposition
- **Executed, awaiting owner review.** Formal approval/closure is owner action.
- Stage 1 remediation + verification results are recorded in the consolidated final completion report for owner review (delivered as a local execution report under `docs/validation/`, not committed); authoritative facts are reflected in tracked docs.
