# EstateVista V3 Baseline Integrity and Regression Verification Record

| Field | Value |
|---|---|
| Record | V3 Stage 1 baseline verification |
| Date | 2026-12-09 |
| Repository | EstateVista |
| Original branch/HEAD | `main` / `0b0a914540974f60ccbbc9b9608794768af1b515` |
| Verified baseline tag | `v2.0.0-s7` (annotated tag object `55f12ff83edb63ac30efa4da44280858503b75da`, dereferenced commit `0b0a914540974f60ccbbc9b9608794768af1b515`) |
| Stage 1 branch | `v3-stage-1-initialization-audit` created from the verified baseline |
| Baseline working tree | Clean at branch creation; no owner changes overwritten |

## 1. Repository and tag verification
- `git cat-file -t v2.0.0-s7` -> `tag`.
- The tag dereferences to the current release HEAD: `0b0a914540974f60ccbbc9b9608794768af1b515`.
- Local branches preserved: `main`, historical stage branches and fix branches. Remote refs accessible locally: `origin/main`, `origin/HEAD`, `origin/stage-6-documentation-deployment`.
- No history rewrite, reset, force push, branch deletion, tag movement or remote push was performed.
- A transient worktree discrepancy on the tracked root release report was restored from the verified baseline before any Stage 1 deliverables were added; no content was edited.

## 2. Project baseline structure and tooling
- Root: `backend/`, `frontend/`, `docs/`, `.github/workflows/`, `render.yaml`, root README and pinned V2 release report.
- Backend: Maven/Spring Boot 4.1.2, Java 21 target (executed on Java 23.0.2), modular starters (webmvc, security, data-jpa, validation, websocket, actuator, session-jdbc, flyway), PostgreSQL driver, Cloudinary HTTP5 2.6.0, WebP ImageIO 0.11.0, JaCoCo 0.8.13.
- Frontend: static HTML/CSS/vanilla JS ES modules; no package.json/build step; Node test runner used for `tests/*.test.mjs`.
- Test cluster helper: `backend/scripts/postgres-test-cluster.ps1`, disposable PostgreSQL 18 on `localhost:55433` with `estatevista_test`; no installed service modification.
- Runtime/config: `application.yml`, `application-dev.yml`, `application-test.yml`, `application-prod.yml`; Flyway V1-V20, Hibernate `ddl-auto: validate`, session timeout 30m, JDBC sessions, exact-origin CORS/WebSocket allowlists, CSRF, rate limits, Cloudinary opt-in.
- Secrets: no usable DB password defaults; env-driven secrets; `backend/.env` exists locally and is Git-ignored and was not committed.

## 3. Established verification procedures
Backend:
```powershell
cd backend
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\postgres-test-cluster.ps1 -Action verify
```
Frontend:
```powershell
cd frontend
node --test tests/*.test.mjs
```

## 4. Verification results

Results are recorded separately from historical claims; the authoritative evidence is the log captured during this Stage 1 run.

| Suite | Command | Discovered/executed | Passed | Failed | Errors | Skipped | Blocked |
|---|---|---:|---:|---:|---:|---:|---:|
| Frontend | `node --test tests/*.test.mjs` (Node 24.13.0) | 80 | 80 | 0 | 0 | 0 | 0 |
| Backend | Disposable PostgreSQL + `mvn -B clean verify` | 733 tests (79 classes) | 732 | 1 | 0 | 0 | 0 |

### 4.1 Backend result (final value from completed run)

Execution environment: Java 23.0.2, Maven 3.9.14, Spring Boot 4.1.2.

- Flyway validated and applied through V20 during backend test contexts.
- Completed run result: **Tests run: 733, Failures: 1, Errors: 0, Skipped: 0 — BUILD FAILURE** (Maven exit code 1).
- Failing test: `com.estatevista.seeding.DataSeederIntegrationTest`
  - `imageEnabledRunPublishesAndSeedsInteractionsIdempotently`
  - `org.opentest4j.AssertionFailedError: expected: 0L but was: 4L` at source line 241.
- Run duration: 21 min 50 s; finished 2026-12-09 at 13:07:11 IST.
- All other executed suites reported 0 failures/errors/skipped.
- Build emitted deprecation warnings (Spring Security `permissionsPolicy`, Mockito self-attach, ByteBuddy/JDK agent) but compilation completed.

### 4.2 Database/migration verification

- Disposable cluster Flyway state: up to date at V20; Hibernate `validate` passed
  during backend runs.

## 5. Historical baseline comparison
- Historical V2 final reports record **733 backend tests** and **80 frontend tests**.
- Repo README files still state **721 backend tests** and **80 frontend tests**; this is stale but historical context is preserved.
- The frontend suite discovered exactly **80** tests in this run, matching the historical count.
- The backend suite on the verified baseline executed **733 tests** with **1 failure**; the historical 733 figure is therefore consistent with execution count, while pass/fail disposition changed for the recorded failing seeder test in this run. No tests were modified to obtain a passing baseline.
