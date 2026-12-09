# EstateVista V3 Consolidated Findings Register and Stage 2 Corrective Scope

| Field | Value |
|---|---|
| Document | V3 Consolidated Findings Register and Stage 2 Corrective Scope |
| Status | **Audit output (Stage 1)** — findings are proposals pending owner review; no corrective work executed |
| Date | 2026-12-09 |
| Baseline | `v2.0.0-s7` (`0b0a914540974f60ccbbc9b9608794768af1b515`) |

## 1. Purpose

This consolidated register converts verified, probable and unverified audit
observations from Stage 1 into actionable findings with stable identifiers, then
derives a prioritized Stage 2 corrective scope.

## 2. Findings summary

### 2.1 Severity and verification-status counts

| Severity | Count | Status notes |
|---|---:|---|
| Critical | 0 | None confirmed |
| High | 2 (1 product-blocking readiness: Google identity schema) + 1 validation gap (phone format) | See individual findings |
| Medium | 5 | DB pair constraint, conversation status DB enforcement, retention, validation gaps, oversized class |
| Low | 5 | Deprecated API, DI pattern, error handling nuance, performance notes, dependency drift |
| Informational | 4 | Architectural observations/deferred items |

### 2.2 All actionable findings (Stage 1 register)

| ID | Category | Title | Severity | Verification | Status |
|---|---|---|---:|---|---|
| F-01 | Security | Google Sign-In identity-link storage missing in baseline | High (future readiness) | Confirmed (source-level) | Open → Stage 3 |
| F-02 | Validation | Phone-number format validation missing at DTO layer | High | Confirmed (source-level) | Open → Stage 2 |
| F-03 | Database | Property latitude/longitude pair constraint absent | Medium | Confirmed (source-level) | Open → Stage 4 |
| F-04 | Database | Conversation status/participant enforcement application-only | Medium | Confirmed (source-level) | Open → Stage 2/5 |
| F-05 | Data/ops | Retention policy missing for notifications/messages/audit/outbox | Medium | Confirmed (source-level) | Open → Stage 9/3 |
| F-06 | Architecture | `PropertyService` oversized class | Medium | Confirmed (source-level) | Open → Stage 2 |
| F-07 | Security/quality | Spring Security permissions policy deprecation warning | Low | Confirmed (build-level) | Open → Stage 9/2 |
| F-08 | Quality | Mixed constructor/no-arg DI pattern in exception handler | Low | Confirmed (source-level) | Optional → Stage 2 |
| F-09 | Performance | Notification read path double entity read | Low | Confirmed (source-level) | Open → Stage 2/9 |
| F-10 | Requirements | Standalone admin audit-log endpoint deferred (V2.2 disposition retained) | Informational | Confirmed | Open → V3-06 |

### 2.3 Severity classification key

- Critical: severe security compromise, data loss, or fundamental failure — **none confirmed**.
- High: significant security/integrity/reliability/core-function defect — phone format gap (direct-API correctness) and V3 identity-readiness gap.
- Medium: meaningful functional/maintainability/performance problem — DB pair constraint, conversation status enforcement, retention, oversized service.
- Low: limited-impact defect or worthwhile improvement — deprecation, DI pattern, double read.
- Informational: observation/architectural consideration — audit endpoint deferral, design-stage items.

### 2.4 Verification-status vocabulary used

Confirmed; Probable but not fully verified; Unverified; Future enhancement. Speculative concerns were not represented as confirmed defects.

## 3. Stage 2 corrective scope proposal

### 3.1 Priority order (recommended)

1. **VAL remediation and direct-API negative validation matrix** (F-02, VAL-*).
2. **Property lifecycle/service cohesion refactor** preparatory for comparison/recently-viewed/visits (F-06, F-04).
3. **Database invariant hardening where justified** (F-03, F-04) — only with confirmed defects and owner-approved migration strategy; Stage 1 made no schema changes.
4. **Notification read-path query cleanup** (F-09) and retention groundwork (F-05) only after Stage 5 feature scope approval.
5. **Security deprecation remediation** (F-07) and hygiene (F-08) within backend quality stage.

### 3.2 Mandatory vs optional

- Mandatory for Stage 2 entry (faculty validation requirement): complete backend validation coverage (DTO → service → DB) and direct-API negative tests for in-scope endpoints.
- Optional: refactoring and performance cleanups.

### 3.3 Explicitly deferred

- Google Sign-In implementation (Stage 3).
- Email delivery (Stage 3).
- Map/location work (Stage 4).
- New features (Stage 5).
- Frontend redesign (Stages 6–8).
- Production deployment (Stage 10).

## 4. Acceptance criteria sketch for Stage 2

- Invalid phone formats rejected with 400 at DTO layer and service layer.
- Direct-API negative tests cover required/null/blank/enum/range/date/format cases.
- Conversation invariants have persistence-level or service-level guarantees sufficient for V3 features.
- No regression in existing suites after corrective changes.

---

*Consolidated Stage 1 completion report: [V3_STAGE1_COMPLETION_REPORT.md](V3_STAGE1_COMPLETION_REPORT.md).*
