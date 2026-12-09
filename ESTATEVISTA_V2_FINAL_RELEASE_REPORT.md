# EstateVista V2 — Final Release Report

| Field | Value |
|---|---|
| Release designation | **EstateVista V2 — Semester 7 Local Academic Release** |
| Release tag | `v2.0.0-s7` (annotated, created at the release documentation commit) |
| Branch released | `stage-9-testing-deployment` → fast-forwarded to `main` |
| Verified implementation commit | `3d5463ccd909d0c99830d273125c2dec3d3a298e` |
| Subsequent documentation-only commits | `e2df81d` (V2.2 completion report) and the final release-documentation commit created immediately before tagging |
| Release date | 9 December 2026 |
| Hosted production readiness | **Not claimed; open for V3** |

---

## 1. Release integrity

- The working branch was `stage-9-testing-deployment`, initially at `e2df81d`,
  one documentation-only commit after the verified implementation SHA.
- The only changes after `3d5463c` were `docs/V2_2_COMPLETION_REPORT.md` (new) and
  `docs/evidence/EVIDENCE_MANIFEST.md` (wording). No application code, tests,
  configuration, migrations or dependencies changed, so the 733-test regression
  was not repeated.
- All V2.2 remediation commits are present and reachable:
  `3d5f1cf`, `0b11215`, `30e8eec`, `cd07fe9`, `f3f9a29`, `56a810c`, `3d5463c`.
- FA-001–FA-004 retain their approved dispositions (§3).
- The root `README.md`, backend `README.md`, demo runbook, curated evidence and V3
  backlog are tracked in the release.
- The public-document classifier (`PublicRequestPaths`) is GET-only,
  document-shaped (no extension or `.html`), and excludes `/api`, `/actuator`,
  `/ws` and `/error`; the CSP permits exactly `img-src 'self'
  https://res.cloudinary.com`. No obvious boundary regression was found.
- `git diff --check` and the secret scan were clean; only documented placeholders
  and non-secret JavaScript assignments matched.
- The curated evidence archive was re-hashed and matches its recorded value:
  87,498 bytes, SHA-256
  `C6BD3CBEE7F2433E042382D321ADF5FBF6C0D6ACD6168BCFB2019B72A4CC99F7`.

---

## 2. Final feature and stage summary

V2 consolidates Stages 1–9 into one single-origin local demonstration:

- Session-based authentication with CSRF and exact Origin validation, role-based
  access control for buyer, agent and administrator, account activation/reset
  tokens, rate limiting and audit writes.
- Public property discovery, detail pages, favorites, inquiry lifecycle and
  agent/admin property management with image handling.
- Real-time buyer/agent conversation messaging over STOMP/WebSocket with
  authorization, revocation and bounded connection policy.
- In-app notifications, buyer/agent/admin dashboards and admin inquiry/user
  views.
- Packaged frontend served by Spring Boot alongside REST and WebSocket on one
  origin; Flyway V1–V20 schema; repeatable demo/full seeders.
- Security hardening, regression suites, CI for backend and frontend, demo
  runbook and preserved evidence.

The approved topology is a single serving instance. Multi-instance coordination
is not part of V2.

---

## 3. Final-audit dispositions

| ID | Final disposition |
|---|---|
| FA-001 | **Fixed.** CSP includes `img-src 'self' https://res.cloudinary.com`; exact host only, no wildcard or unrelated relaxation. Covered by `SecurityFilterChainTest`. |
| FA-002 | **Fixed.** Unknown public document GETs render the packaged branded `404.html` with HTTP 404. `/api/**`, `/actuator/**`, `/ws`, `/error`, static assets and non-GET requests keep deny-by-default/JSON contracts. Covered by unit and real-server tests. |
| FA-003 | **Fixed.** Contact copy states the form is local-only and delivers nothing; About describes the Spring Boot backend. No Contact backend was added. |
| FA-004 | **Reconciled and deferred.** The historical `GET /admin/audit-logs` requirement remains documented and is deferred to V3; no endpoint was implemented. |

---

## 4. Final regression evidence

| Check | Result |
|---|---|
| Backend suite (disposable PostgreSQL 18.3, `mvn -B clean verify`) | **733 / 733 passed**, 0 failures, 0 errors, 0 skipped |
| Frontend suite (`node --test tests/*.test.mjs`) | **80 / 80 passed**, 0 failures |
| JaCoCo line coverage | **87.59%** (7,999 / 9,132) |
| JaCoCo branch coverage | **69.42%** (2,760 / 3,976) |
| Flyway | **V1–V20** applied and validated on clean disposable catalogs; Hibernate `validate` |
| Seeder | `seed-demo` dry run projected 40 properties/3 accounts; real run created them; rerun was idempotent; `seed-full` reached 100 properties. Draft-only without licensed images, as documented. |
| Packaged single-origin smoke | Health 200; home 200; unknown document branded 404; unknown API 401 JSON; Actuator/WS denied; missing asset JSON 404; non-GET document 403; CSP header correct |
| Role smoke | Buyer/agent/admin own dashboards 200 and cross-role dashboards 403; logout invalidates the session; anonymous dashboards 401; login without CSRF 403 |
| Browser check | Headless Chrome confirmed the branded 404, corrected Contact copy and About backend description |

The verified implementation tree is `3d5463c`. The final release
documentation commit adds only this report and closure notes; it does not alter
the verified artifact.

---

## 5. Local deployment and demo reproducibility

`docs/DEMO_RUNBOOK.md` is the clean-machine procedure: prerequisites, disposable
PostgreSQL setup, explicit environment configuration without secrets, Flyway
startup, backend/frontend development startup, packaged single-origin startup,
`seed-demo`/`seed-full`, Cloudinary configuration and limitations, demo accounts
and post-start verification.

The presentation database, its credentials and Cloudinary media references were
not modified, reset or destroyed. Destructive and seeder testing used disposable
catalogs on an isolated PostgreSQL cluster.

---

## 6. Evidence and asset preservation

### 6.1 Evidence

- Ignored validation evidence remains in place at `docs/validation/`
  (about 1,011 files, ~157 MB, Git-ignored).
- Curated, tracked evidence is in `docs/evidence/` (manifest, index and 14
  preserved reports).
- The local convenience archive remains at
  `docs/validation/V2_2_CURATED_EVIDENCE.zip`, 87,498 bytes, SHA-256
  `C6BD3CBEE7F2433E042382D321ADF5FBF6C0D6ACD6168BCFB2019B72A4CC99F7`.
- Academic report source files are preserved in `docs/evidence/reports/`
  (`ESTATEVISTA_REPORT_SOURCEBOOK.md`, `ACADEMIC_EVIDENCE_INDEX.md`,
  `DIAGRAM_SOURCEBOOK.md` and related references) and in the ignored validation
  workspace.

### 6.2 Owner design assets (outside the V2 working tree)

Preserved unchanged at
`D:\Main\Main Projects\Internship Work\7th SEM\EstateVista_V3_Preservation\design-assets\`.
A `MOVED_FILES_SHA256.txt` manifest records every file's size and hash in that
location. Hashes were verified before and after the move.

| Asset | Bytes | SHA-256 |
|---|---|---|
| `brand-final/estatevista-favicon.ico` | 8,728 | `E02A32F630EB010D73FAF38BF336F7F7723859EC4F0E418B386558EE877CF1E7` |
| `brand-final/estatevista-favicon.png` | 19,730 | `392F8AB8142CB65CDDF7624C705C1C8D26CEA03A8679F97906B7951360C9DC70` |
| `brand-final/estatevista-favicon.svg` | 1,884 | `7FDCEA94D64F02E5CC35D0BFB1558748CA5D710BB7C2ACA89432B19341937737` |
| `brand-final/logo.png` | 36,609 | `FB8254FF44547D689112ABB8A01ED92A82D17591E18DD1B52566469BF5DF1DF0` |
| `brand-final/logo.svg` | 15,178 | `3738088084BCCEF8E849BAA70BE67D42494307B809D887F85D4D523767801E3A` |
| `reference-pages/faqs.jpeg` | 80,025 | `6284E89528F905930607766A7FE14856B570B5A92BAF00BEFE3A7837F96AF290` |
| `reference-pages/home_hero.jpeg` | 282,890 | `6EE8CD8B877D301EB26B1D4109102226A6EB947F9E8104C13B6AD6D0C8F71168` |
| `reference-pages/home_hero2.jpeg` | 267,358 | `F05F119C1FF8FC7CA0AE60062E0035E0549837D4FD905E584CA84E03F2B836BF` |
| `reference-pages/home_hero3.png` | 1,887,264 | `796FA60FE76E82693F67EF04A22DD03A446F100031B2918012F1D85D1693DEE0` |
| `reference-pages/latest_properties.jpeg` | 64,267 | `F5A3899EAE5EFC8A7CB39265C99CF28ED755A6A61EF26C63FF4EEB8C8784B153` |
| `reference-pages/nos in hero.jpeg` | 267,110 | `87A3A32C9D2A47EB8C08517E197CD051E339205117F2983FDC60A0B9C6651C93` |
| `reference-pages/Screenshot 2026-12-04 164233.png` | 38,025 | `231C9AE1E69A077E2266C8B5AC7FC0F6D1CD1E812006F277794A7DEA5135ADE4` |

These assets are not referenced by, and are not part of, the V2 release. The
tracked release assets (`estatevista-wordmark.svg`, `favicon.svg`,
`property-placeholder.svg`, `select-chevron.svg`) are unchanged.

---

## 7. Accepted limitations

1. No hosted Render/Neon/Cloudinary deployment or TLS/WSS verification.
2. Docker/Linux runtime not built or exercised in this cycle.
3. Real Cloudinary upload, transformation, CDN rendering and deletion not
   exercised (no credentials/licensed images); CSP and adapter tests only.
4. Seeded properties remain `DRAFT` without image seeding, so interaction data
   is skipped by design.
5. Firefox, WebKit/Safari, physical devices, screen readers and reduced-motion
   matrices are unverified.
6. A genuinely persisted BFCache restoration was not confirmed; private-response
   cache controls are in place.
7. The standalone paginated audit-history endpoint/UI is deferred to V3.
8. Single serving instance only; multi-instance session/CSRF/WebSocket
   coordination is unsupported.
9. Stage 9 hosted deployment and production security obligations remain open.

---

## 8. Outstanding Stage 9 obligations

Hosted provisioning and deployment, production-profile configuration, TLS/WSS
and secure cookies behind the proxy, provider-hosted Cloudinary rendering,
Docker/Linux runtime, restart/rollback, hosted health verification, operator and
secret rehearsal, and the production observability/retention decisions are **not
complete**. They are carried into V3 and are not claimed by this release.

---

## 9. Deferred V3 requirements

`docs/V3_BACKLOG.md` is preserved as preliminary planning input; its priority
ordering is **not** an approved V3 roadmap. It retains:

- The two faculty-requested requirements: **Google Sign-In** and **comprehensive
  server-side validation**, including rejecting alphabetic characters in mobile
  number fields submitted through direct API calls and Postman.
- The approved **Verdant Atelier** design foundation and associated preserved
  assets.
- All hosted/deployment, multi-instance, email, image-storage, notification,
  audit-history, operator, architecture, browser-matrix, performance, WebSocket
  and observability obligations.

No V3 branch was created and no V3 functionality was implemented.

---

## 10. Final verdict

**EstateVista V2 — Semester 7 Local Academic Release: APPROVED, RELEASED AND
CLOSED.**

The release is a verified local academic deliverable. Hosted production
readiness remains explicitly open for V3.
