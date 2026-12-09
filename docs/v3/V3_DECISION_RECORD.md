# EstateVista V3 Architecture and Technology Decisions

| Field | Value |
|---|---|
| Document | V3 Architecture/Technology Decision Record |
| Status | **Approved (owner decisions)** |
| Date | 2026-12-09 |

## 1. Retained foundations (approved)
| Area | Decision | Rationale |
|---|---|---|
| Backend | Keep Spring Boot modular monolith | Preserves working V2 behavior and test investment; avoids rewrite risk |
| Database | Keep PostgreSQL | Existing schema/Flyway/JPA/test infrastructure are stable |
| Migrations | Keep Flyway; never edit released migrations | Preserves schema history and deployed compatibility |
| Frontend | Keep HTML/CSS/vanilla JS | Owner-approved; avoids framework migration risk |
| Media | Keep Cloudinary integration | Existing upload/delete/outbox flow already implemented |
| Deployment shape | Single-origin Spring Boot deployment | Matches current packaging and simplifies CORS/session handling |

## 2. Approved V3 technology choices
| Capability | Decision | Notes |
|---|---|---|
| Google sign-in | Spring Security OAuth2/OIDC | Must preserve existing role/status/session/CSRF model |
| Transactional email | Brevo HTTP API | Used for activation/recovery/approved email workflows; secrets via env |
| Maps | MapLibre + OpenFreeMap | Zero-recurring-cost target; coordinates/model changes deferred to Stage 4 |
| Cost | Zero recurring infrastructure cost target | Subject to verified feasibility; no paid service without approval |

## 3. Explicit non-decisions / exclusions
- No frontend framework migration.
- No PostGIS, no microservices, no unnecessary infrastructure.
- No provider-independent image storage.
- No multi-instance architecture.
- No WebSocket idle-policy modification.
- No AI-powered recommendations.

## 4. Security/quality constraints
- Backend remains authoritative for validation, authorization, and business rules.
- Every endpoint change must be covered by request/service/DB validation as appropriate.
- No secrets in repo/docs/logs; env vars only.
- Existing tests must not be weakened to pass.

## 5. Stage 6 deferral
- Detailed frontend styling system/components/imagery/borders/shadows/animation decisions are deferred to Stage 6.
- Preserve Verdant Atelier identity: Deep Forest `#1E3A2E`, Alabaster Linen `#FAF8F5`, Muted Bronze `#6D5C39`; typography Cormorant Garamond, Crimson Pro, Manrope; finalized wordmark/favicon assets.

## 6. Decision control
- Approved decisions may be reconsidered only with evidence of a material technical conflict, documented impact, and owner approval.
