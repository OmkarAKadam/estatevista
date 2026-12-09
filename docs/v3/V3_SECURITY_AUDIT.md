# EstateVista V3 Security Architecture Audit

| Field | Value |
|---|---|
| Document | V3 Security Architecture Audit |
| Status | **Audit output (Stage 1)** — findings are proposals pending owner review |
| Date | 2026-12-09 |
| Baseline | `v2.0.0-s7` (`0b0a914540974f60ccbbc9b9608794768af1b515`) |

## 1. Scope and method

Reviewed Spring Security configuration, session/CSRF/CORS policy, password
handling, authorization services, WebSocket security, file upload/media handling,
rate limiting, and error exposure. Reviewed against OWASP security principles as
a review framework; no formal certification or compliance claim is made.

## 2. Verified security posture (baseline)

- Deny-by-default filter chain with explicit allowlists.
- Session-based authentication with Spring Session JDBC (30m timeout), secure
  cookie settings, CSRF token repository/rotation, Origin/Referer validation.
- Exact-origin CORS for credentialed API use; no wildcard origins.
- BCrypt (cost 12) with delegating encoder; context-word and breached-password
  policy.
- Role-based gates for buyer/agent/admin; participant-only chat authorization;
  admin-only privileged routes.
- Rate limiting backed by PostgreSQL with advisory locks and SHA-256 key digests.
- CSP with exact Cloudinary image host; HSTS, frame deny, referrer policy,
  permissions policy; no-stack-trace error responses.
- File upload limits (5MB file / 6MB request), Cloudinary opt-in adapter.

## 3. Security findings

| ID | Title | Severity | Status |
|---|---|---|---|
| SEC-01 | Spring Security `permissionsPolicy` API deprecation at baseline | Low | Confirmed |
| SEC-02 | Future Google Sign-In must preserve session/CSRF/role semantics | High (future readiness) | Confirmed design requirement |
| SEC-03 | Email-recovery flows (activation/reset) token security design present; delivery mechanism Stage 3 | Medium (future readiness) | Confirmed design requirement |
| SEC-04 | Error and diagnostic exposure audit (SD-44) partially design-scoped | Low | Probable but not fully verified |

## 4. Risk classification

No critical or high severity *defect* was confirmed in the authenticated,
authorization, or media paths during Stage 1 source review. Risks to the product
are recorded as future-stage requirements (Google identity, email delivery,
retention, observability) with severity assigned accordingly.

## 5. Conclusion of security audit

The baseline security architecture is substantially hardened and suitable as
the foundation for V3 approved features. Stage 1 did not implement new security
functionality.

---

*See [V3_FINDINGS_AND_STAGE2_SCOPE.md](V3_FINDINGS_AND_STAGE2_SCOPE.md).*
