# EstateVista V2.2 — Consolidated Remediation Completion Report

| Field | Value |
|---|---|
| Report date | 9 December 2026 |
| Branch | `stage-9-testing-deployment` |
| Baseline commit | `a4dc76b` |
| Verified implementation commit | `3d5463c` (see §3 for the final report-only commit) |
| Deliverable | V2 local demonstration release candidate (Semester 7) |
| Scope | FA-001–FA-004, approved minor improvements, demo reproducibility, evidence preservation, final verification, V3 backlog |
| Hosted deployment | **Not performed; not claimed** |

---

## 1. Executive verdict

The four findings from the accepted pre-closure audit are remediated and covered by
regression tests. The backend and frontend suites pass locally, the schema migrates
cleanly on a disposable PostgreSQL 18 cluster, the packaged single-origin artifact
serves the frontend and REST API, and the previous weak/deny-by-default security
posture is preserved apart from the two narrowly scoped fixes.

**V2.2 result: ready as the local Semester 7 demonstration deliverable, subject to
the limitations in §8.** It is not a production-readiness claim. Public hosting,
Docker/Linux runtime, TLS/WSS, provider-hosted Cloudinary rendering and the
cross-browser/device/assistive-technology matrix remain V3 obligations, and Stage 9
production duties are not marked complete.

**V2.3 readiness: READY.** No V2.3 or V3 implementation was started, and none is
required before V2 release tagging/merge decisions, which were explicitly out of
this cycle's authority.

---

## 2. Final-audit dispositions

| ID | Severity | Prior state | V2.2 disposition | Evidence |
|---|---|---|---|---|
| FA-001 | P1 | CSP `default-src 'self'` blocked approved Cloudinary property images | **Fixed.** `img-src 'self' https://res.cloudinary.com` added to the policy. Exactly one HTTPS host; no wildcard, no `http:`, no unrelated directive relaxed. | `SecurityConfig`, `SecurityFilterChainTest.contentSecurityPolicyAllowsOnlyTheApprovedCloudinaryImageHost` |
| FA-002 | P2 | Unknown public document routes returned the JSON `401`/`404` envelope instead of the branded page | **Fixed.** A GET-only public-document classifier permits unknown HTML routes to reach MVC, which renders the packaged `404.html` with HTTP `404`. `/api/**`, `/actuator/**`, `/ws`, `/error`, static assets and all non-GET requests keep their deny-by-default contracts and JSON envelope. | `PublicRequestPaths`, `BrandedNotFoundPage`, `GlobalExceptionHandler`, `ApiErrorController`, 4 unit + 5 real-server tests |
| FA-003 | P3 | Contact/About copy claimed the application had no backend | **Fixed.** Contact copy now states the form is local-only and explains the real inquiry path; About describes the Spring Boot backend; stale management comment corrected. No Contact backend was added. | `frontend/contact.html`, `contact.js`, `about.html`, `management-shell.js` |
| FA-004 | P2 | API spec and FRD documented a non-existent `GET /admin/audit-logs` endpoint | **Reconciled and deferred.** The historical row/requirement is retained and explicitly marked deferred to V3; no endpoint was implemented. Audit writes and the admin `recentActivity` summary remain the V2 capability. | `API_SPECIFICATION.md`, `FRD.md`, `SECURITY_ARCHITECTURE.md`, `UI_UX_SPECIFICATION.md`, `V3_BACKLOG.md` |

No other final-audit finding was re-opened by these changes.

---

## 3. Commits

| Commit | Purpose |
|---|---|
| `3d5f1cf` | Link the inquiry-navigation corrections from the redesign record (pending valid tracked change) |
| `0b11215` | FA-001 CSP + FA-002 branded public 404, shared path classifier, regression tests |
| `30e8eec` | FA-003 Contact/About copy and stale comments |
| `cd07fe9` | FA-004 audit-history reconciliation and single-origin topology docs |
| `f3f9a29` | Remove usable DB password defaults; add frontend CI workflow |
| `56a810c` | Demo runbook, V3 backlog, curated evidence manifest and reports |
| `3d5463c` | Root and backend READMEs, redesign CSP note, evidence archive hash |

The verified implementation commit is **`3d5463ccd909d0c99830d273125c2dec3d3a298e`**.
This report is committed in a final documentation-only commit; that commit changes no
application code, tests, configuration or migrations, so the verified SHA is the
correct implementation reference.

Nothing was merged, pushed or tagged. `main` remains untouched. The only untracked
working-tree items are the preserved owner assets (`frontend/assets/images/brand/*`
and `frontend/assets/Reference Pages/`), which were deliberately not committed.

---

## 4. Completed minor improvements

- `backend/README.md` rewritten from the stale Stage 2.8 shell document to the current
  single-origin, V1–V20, explicit-environment reality.
- New root `README.md` as the project entry point.
- Architecture documents reconciled with the approved single-origin topology (packaged
  frontend, REST and WebSocket on Render; Neon PostgreSQL; Cloudinary media). Vercel
  wording in forward-looking sections is marked historical.
- Frontend Node regression suite added to CI (`frontend-verify.yml`), alongside the
  existing backend workflow.
- `DB_PASSWORD` and `TEST_DB_PASSWORD` no longer fall back to the committed usable value
  `kai_vista`. Explicit environment values are required; the disposable trust-auth test
  cluster still works.
- Stale internal comments corrected in `EstateVistaApplication` and the management shell.
- Stage-era setup/testing records keep their historical counts and now carry a
  current-status note instead of being silently rewritten.
- The persisted BFCache limitation is documented in the runbook, backend README and V3
  backlog rather than being claimed as verified.

---

## 5. Verification results

All results below were produced from the verified implementation commit on the local
Windows machine. Hosted/external verification was not performed.

| Check | Command / method | Result |
|---|---|---|
| Backend build and full suite | `postgres-test-cluster.ps1 -Action verify` (disposable PostgreSQL 18.3 on `localhost:55433`, `mvn -B clean verify`) | **733 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS** (15:16 min) |
| Backend coverage | JaCoCo report from the same run | **87.59% line (7,999/9,132) / 69.42% branch (2,760/3,976)** |
| Frontend suite | `node --test tests/*.test.mjs` (Node 24.13.0) | **80 tests, 80 pass, 0 fail, 0 skipped** |
| Migration verification | Flyway during the backend run and packaged startup | V1–V20 applied/validated on clean catalogs (`estatevista_seed_smoke` applied all 20 in 0.508 s); Hibernate `validate` |
| Seeder verification | `seed-demo --dry-run`, real `seed-demo` twice, then `seed-full` on `estatevista_seed_smoke` | Dry run projected 40 properties / 3 accounts; first run created 40 properties + 3 accounts; second run created 0 and reused 40/3 (idempotent); `seed-full` created 60 more, reaching 100 properties. All stayed `DRAFT` because image seeding was disabled, so interactions were skipped as documented. |
| Packaged single-origin smoke | `java -jar target/estatevista-backend-0.1.0-SNAPSHOT.jar` (`dev`, port 18080) against a disposable catalog | `/` 200 HTML; `/api/v1/health` 200 JSON; unknown document 404 branded HTML; unknown API 401 JSON; `/actuator/beans` and `/ws` 401 JSON; missing asset 404 JSON; `POST /index.html` 403 JSON; CSP header contains `img-src 'self' https://res.cloudinary.com` |
| Live browser checks | Headless Chrome against the packaged artifact | Branded 404 rendered (`<title>Page not found — EstateVista</title>`, `<h1>Page not found</h1>`, `Error 404`); Contact page shows the local-only/no-delivery copy; About page names the Spring Boot backend |
| Role smoke (buyer/agent/admin) | Scripted CSRF + session login against the packaged artifact | Buyer/agent/admin each logged in (200, `ACTIVE`), `/me` 200, own dashboard 200, the other two dashboards 403, logout 200, `/me` after logout 401; anonymous dashboards 401; login without CSRF 403 |
| Additional boundary checks | Same packaged artifact | `/actuator/health` 200; `/actuator/env` 401; encoded path-traversal probe 400 |
| Security regression | CSP assertions, document/API/Actuator/WS boundary tests, non-GET denial, CSRF, secret and diff scans | Pass — see §5.1 |
| Git hygiene | `git diff --check`, secret-pattern scan of added lines, untracked-asset review | Clean; only placeholder secrets and owner assets |

The backend suite contains 733 tests, up from the 721 recorded before this cycle;
the increase is the new FA-001 and FA-002 regression coverage, and the historical
reports that recorded 721 (and earlier counts) were deliberately left unchanged.
The frontend suite was re-run on the final working tree and again reported 80/80.

### 5.1 Security regression detail

- CSP allows exactly `https://res.cloudinary.com` for images and still denies
  wildcards, `http:` and unrelated hosts.
- Unknown public document GET → branded HTML `404`.
- Unknown API path → JSON `401`/`404` envelope, never HTML.
- `/actuator/beans`, `/ws` and non-GET document mutants remain denied (`401`/`403`).
- Missing static assets keep the JSON envelope.
- Password defaults removed; production profile still fails closed on missing
  DB/origin configuration.
- No credential values, private keys or tokens were found in added lines or curated
  evidence; only documented placeholders.

---

## 6. Demo reproducibility

[`DEMO_RUNBOOK.md`](DEMO_RUNBOOK.md) is the clean-machine procedure: prerequisites,
disposable database creation, explicit environment configuration without secrets,
Flyway migration, backend/frontend startup, packaged single-origin startup,
`seed-demo`/`seed-full`, Cloudinary configuration and its limitations, demo accounts,
and a post-start verification checklist.

The presentation database was not modified, reset or destroyed. All destructive and
seeder testing used disposable catalogs on the isolated PostgreSQL cluster.

---

## 7. Evidence preservation

- `docs/validation/` (≈1,011 files, ≈150 MB) remains local and Git-ignored; it was not
  bulk-committed.
- [`evidence/EVIDENCE_MANIFEST.md`](evidence/EVIDENCE_MANIFEST.md) inventories the
  ignored workspace and records SHA-256 hashes for the 14 preserved closure reports
  (300,921 bytes).
- [`evidence/reports/`](evidence/reports/) holds the curated final audit, defect
  register, Stage 8/9 closure and acceptance-ledger reports, and the academic report
  source documents. Historical counts inside them are unchanged.
- A local convenience archive exists at
  `docs/validation/V2_2_CURATED_EVIDENCE.zip` (87,498 bytes, SHA-256
  `C6BD3CBEE7F2433E042382D321ADF5FBF6C0D6ACD6168BCFB2019B72A4CC99F7`), rebuilt
  after the manifest's final wording so its contents match the preserved record.
- Preserved Markdown was scanned for credentials, tokens and non-local email
  addresses; screenshots, traces and logs were not committed. The owner's brand and
  reference assets were preserved untouched and left outside the release.

---

## 8. Remaining limitations and blockers

1. **No hosted deployment.** Render, Neon and Cloudinary were not provisioned or
   exercised. TLS/WSS, secure cookies behind the proxy, restart/rollback and hosted
   health checks remain V3.
2. **Docker/Linux runtime unverified.** The Dockerfile and Render Blueprint are
   prepared but were not built or run in this cycle.
3. **Cloudinary provider paths unverified.** No credentials were present, so real
   upload, transformation, CDN rendering and deletion were not exercised. The CSP
   header is verified; a provider-hosted image render is not.
4. **Seeder interaction dataset.** Without licensed images and Cloudinary, seeded
   properties stay `DRAFT` and favorites/inquiries/conversations/notifications are
   skipped. This is an approved seeder limitation, not a defect.
5. **Browser/device coverage.** Firefox, WebKit/Safari, physical devices, screen
   readers, keyboard-only and reduced-motion matrices remain unverified.
6. **BFCache.** A genuinely persisted protected-page restoration was not confirmed on
   the tested Chromium topology; private-response caching controls are in place.
7. **Audit history.** The standalone paginated endpoint/UI is deferred to V3; only
   append-only writes and the bounded dashboard summary exist.
8. **Single instance.** Multi-instance session revocation, CSRF bootstrap and
   WebSocket coordination are not supported.
9. **Stage 9 production duties remain open** and are not marked complete.

---

## 9. Consolidated V3 backlog

[`V3_BACKLOG.md`](V3_BACKLOG.md) records 19 preliminary items with source and exit
criteria, grouped as:

- **P0:** hosted deployment/production verification, multi-instance coordination,
  email/activation delivery, provider-independent image storage, notification
  deduplication/retention, audit-history endpoint, operator/secret rehearsal.
- **P1:** Google Sign-In, comprehensive server-side validation, architecture/quality
  review, redesign completion, cross-browser/device/AT verification, performance/load
  testing, WebSocket idle policy, observability/retention.
- **P2:** conditional Contact backend, brand-asset adoption/retirement, merge/tag
  hygiene, historical-document refresh.

The backlog is planning input only; it is not an approved V3 roadmap.

---

## 10. V2.3 readiness verdict

**READY.** The remediation scope is closed, the regression suite is green, the
disposable-database and packaged smoke paths are reproducible, evidence is preserved,
and the remaining work is explicitly deferred with owners’ decisions outstanding.
V2.2 does not begin V2.3 or V3 implementation.
