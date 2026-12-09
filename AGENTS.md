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
- `render.yaml`, `frontend/DEPLOYMENT.md`, `docs/DEVELOPMENT_SETUP.md`,
  `docs/DEMO_RUNBOOK.md` — deployment/operations entry points.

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

**All Codex / OpenCode execution reports produced for owner or ChatGPT review
must be placed under `docs/validation/`.** This covers, without limitation:

- stage execution reports;
- consolidated completion reports;
- remediation reports;
- testing / verification reports;
- temporary audit evidence;
- diagnostic outputs;
- agent handoff reports;
- raw baseline verification evidence;
- temporary execution plans used during a run.

Rules:

1. **Write every execution report, verification record, diagnostic output,
   patch dump, log extract, screenshot batch, or agent handoff document under
   `docs/validation/`.** Do not place execution reports in `docs/`, `docs/v3/`,
   `docs/evidence/`, repo root, `backend/`, `frontend/`, `.github/`, or temp
   directories outside `docs/validation/`, except where an outer instruction
   explicitly designates another authoritative location; the outer instruction
   wins. When in doubt, put it in `docs/validation/`.
2. **Never commit execution reports or temporary validation artifacts.**
   `docs/validation/` is listed in root `.gitignore` (`/docs/validation/`).
   Verify coverage with `git check-ignore -v docs/validation` (or
   `git check-ignore -v docs/validation/<file>`); verify nothing tracked with
   `git ls-files docs/validation`; verify working tree with `git status
   --short`. Only `docs/validation/` *content* is ignored; a tracked path
   must not exist there. Never `git add -f` a validation artifact. Never
   create an execution report outside `docs/validation/` and then commit it.
3. **If any validation artifact is ever tracked, safely untrack it**
   (`git rm --cached <path>` / `git restore --staged <path>` + rely on
   `.gitignore`) **without deleting the local copy** (`git rm` without
   `--cached`, `Remove-Item`, or `del` on an ignored file is *not* required;
   don't delete a local copy just to satisfy untracking). Do not rewrite git
   history. If the artifact contains unique historical evidence that should
   remain in a *committed* repository, first preserve the important
   authoritative information in tracked docs (or a tracked evidence bundle
   under `docs/evidence/`) in a separate commit, then untrack.
4. **Final response handoff:** point the owner to reports by their actual
   local file path under `docs/validation/`; also return key findings inline.
   Do not paste secrets, credentials, tokens, private URLs, raw sensitive
   diagnostic output, or PII into tracked docs, commits, or chat; scrub
   before recording. Sensitive diagnostic output stays local in
   `docs/validation/` and is never committed or shared.
5. **Cleanup:** periodically remove obsolete/duplicate/superseded reports
   under `docs/validation/`; preserve unique diagnostics, unresolved findings,
   essential release verification evidence, and reusable fixtures/resources/
   utilities (fixtures are not execution reports); keep retained artifacts
   organized; record what was removed/retained. Local deletion of
   git-ignored temp artifacts is safe; don't delete unrelated owner files.
6. **Doc authority:** authoritative project knowledge (setup, architecture,
   security, API, DB/migrations, runbooks, historical decisions, release
   records, essential verification evidence, approved requirements/roadmap,
   actionable findings) lives in tracked docs under `docs/`, `docs/evidence/`
   or `docs/v3/`; stage dispositions and checklists reference the
   consolidated findings, not scattered temp reports. Historical completion
   reports are retained, not rewritten; corrections are recorded in the
   corrected authoritative doc or a clearly marked correction note, not by
   silently editing claimed history. Owner review happens on validation
   reports delivered under `docs/validation/`, which are then discarded or
   retained locally, not merged into tracked docs unless authoritative
   content must be preserved (then add it to the proper tracked doc first).
7. **Tracked vs local:** `git check-ignore`, `git status`, and `git ls-files`
   are the source of truth for what Git tracks; `.gitignore` alone doesn't
   untrack a file already added. Verify no accidentally staged execution
   reports (`git diff --cached`, `git status`) before committing; verify no
   secrets or sensitive diagnostic output in commits (`git diff`, scan).

## Documentation hygiene

- Prefer consolidation over duplication; merge stale duplicates; don't delete
  unique information; keep retained references valid; repo-relative links in
  moved docs must be fixed; update READMEs (root, backend, frontend) when
  stale or contradictory.
- Commit authoritative doc changes in separate logical commits from code
  corrections where appropriate; keep changes reviewable; don't commit
  unrelated work; report what was removed/consolidated/retained.
