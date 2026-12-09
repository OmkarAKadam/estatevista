# EstateVista — Repository Agent Instructions

Practical guidance for AI/OpenCode/Claude/Codex agents and collaborators
working in this repository. Authoritative product/design documents live under
[`docs/`](docs/); current V3 programme docs are under
[`docs/v3/`](docs/v3/).

## Project layout

- `backend/` — Spring Boot (Java 21+; tested on JDK 23) modular monolith,
  PostgreSQL + Flyway (migrations V1+, never edit a released migration),
  session auth, CSRF, authorization, Cloudinary (optional); Maven.
- `frontend/` — static HTML/CSS/vanilla-JS ES modules; no build step; Node
  test runner (`tests/*.test.mjs`).
- `docs/` — authoritative documentation (requirements, architecture, security,
  API, database, runbooks, decision registers, release records, evidence).
- `docs/validation/` — **local-only execution reports + temporary verification
  artifacts**; **git-ignored; never committed** (see policy below).
- `render.yaml`, `docs/DEPLOYMENT_GUIDE.md`, `docs/DEVELOPMENT_SETUP.md`,
  `docs/DATA_SEEDING_GUIDE.md` — deployment/operations entry points.

## Build, test, verification

```powershell
# Backend — full PostgreSQL-backed regression on a disposable cluster
cd backend
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\postgres-test-cluster.ps1 -Action verify

# Frontend regression
cd ..\frontend
node --test tests/*.test.mjs
```

Other useful checks: `git check-ignore -v docs/validation`,
`git ls-files docs/validation`, `git status --short`, `git diff`, `git tag`,
`git log`. Do not run `git push`, `git merge`, `git reset --hard`, history
rewrites, or create release tags unless the owner explicitly requests it.
No secrets in repo, docs, logs or commits; secrets come from environment
variables only. `backend/.env`, `docs/validation/`, logs and test clusters are
local-only.

## Stage discipline

- V3 programme: see [`docs/v3/V3_ROADMAP_AND_SCOPE.md`](docs/v3/V3_ROADMAP_AND_SCOPE.md)
  (approved scope, ten-stage roadmap, sequencing rules, progress) and
  [`docs/v3/V3_FINDINGS_AND_STAGE2_SCOPE.md`](docs/v3/V3_FINDINGS_AND_STAGE2_SCOPE.md)
  (findings register + proposed Stage 2 scope).
- Work only on what the current assignment explicitly authorizes. **Do not
  begin or implement a later stage**, new V3 functionality, or any change
  marked "owner approval required" without owner instruction. A suggestion is
  not an approval. Findings are recorded; fixes belong to the stage where they
  are approved. Stage 1 findings classification corrections and documentation
  consolidation are permitted only per instruction.
- If a requirement conflicts with documented constraints or cannot be met
  without an unsafe/out-of-scope change, say so and stop rather than bending
  rules. Do not mark a stage formally approved on the owner's behalf.
- No app functionality changes unless the assignment explicitly authorizes a
  minimal evidence-supported correction; never weaken/disable tests or
  rewrite checks to force a pass; fix tests openly when a test itself is
  wrong; document material rule/architecture changes for owner approval.
- Flyway history is append-only; historical verification evidence and release
  records are preserved; no history rewriting.

## Execution-report policy (docs/validation/)

- Store all agent execution reports, handoffs, temporary execution plans, raw logs, screenshots, diagnostics, patch dumps and verification artifacts under `docs/validation/`. Keep that directory Git-ignored and never commit or force-add its contents.
- At stage close, do proportionate housekeeping. Verify replacement evidence before removing superseded temporary outputs. Keep the latest relevant reports and required supporting evidence, unresolved findings, reusable fixtures and owner materials. Preserve essential release evidence and historical results accurately.
- Use `git check-ignore -v docs/validation/`, `git ls-files docs/validation`, `git diff --cached` and `git status --short` before committing. If validation content was staged or tracked, unstage or untrack it without deleting the local copy. Preserve any unique authoritative facts in tracked documentation first.
- Link reports by their local paths. Keep credentials, tokens, sensitive URLs, personal information and sensitive diagnostics out of commits and shared reports.

## Documentation hygiene

- Update the existing authoritative architecture, security, API, database, operations, requirements and roadmap documents first. Preserve essential decisions and corrective obligations with their owning document.
- Record milestone status in the existing programme roadmap and findings register. Keep stage and substage execution reports in `docs/validation/`. Avoid duplicate plans, trackers and completion reports.
- During stage close, check links, update README indexes and consolidate or remove superseded documentation. Historical claims remain traceable in Git. Record corrections transparently in the current authority.
- Keep documentation commits scoped. Review the complete diff and preserve owner work.
