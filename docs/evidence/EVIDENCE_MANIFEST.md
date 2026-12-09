# EstateVista V2 — Curated Evidence Manifest

**Prepared:** 9 December 2026 (V2.2 remediation cycle)
**Repository baseline at preparation:** `stage-9-testing-deployment` @ `a4dc76b`
**Purpose:** identify the closure evidence worth preserving in Git without
committing the full ~150 MB historical validation workspace.

---

## 1. Preserved in Git (`docs/evidence/reports/`)

These files were copied verbatim from `docs/validation/`. Historical completion
reports retain their original test counts and dates.

| Preserved file | Original source | Bytes | SHA-256 |
|---|---|---:|---|
| `FINAL_APPLICATION_AUDIT_REPORT.md` | `docs/validation/final-audit/FINAL_APPLICATION_AUDIT_REPORT.md` | 10,420 | `4C375F5139DDE87EF28AA713026CA82EABA67BE25A7925AD1DF4805A076F4C2F` |
| `FINAL_DEFECT_REGISTER.md` | `docs/validation/final-audit/FINAL_DEFECT_REGISTER.md` | 7,884 | `86F18909DB37C3511577B29651E95540784D675CF2A42D35FFCC6889509CD719` |
| `STAGE_9_1_COMPLETION_REPORT.md` | `docs/validation/STAGE_9_1_COMPLETION_REPORT.md` | 23,456 | `9F4BEC4ABBFCEFB8BE0D334FC0BECA2C37292C0AF9AD906C9685A23CE0046F11` |
| `STAGE_9_1_ACCEPTANCE_LEDGER.md` | `docs/validation/STAGE_9_1_ACCEPTANCE_LEDGER.md` | 5,984 | `BABC333FD040C42547AA5709BCAF487BFBDFA940770324961C3304215AE610CC` |
| `STAGE_9_2_COMPLETION_REPORT.md` | `docs/validation/STAGE_9_2_COMPLETION_REPORT.md` | 7,596 | `ED05D44604195145142F4B17C97C5E9AC84B7C4AB990D93FEC58AD6D4FDB6ABB` |
| `STAGE_9_3_COMPLETION_REPORT.md` | `docs/validation/STAGE_9_3_COMPLETION_REPORT.md` | 14,186 | `D69918B31C604A58A39EC185291A0A57E161C025576478992676FA22A4589EDA` |
| `STAGE_8_FINAL_COMPLETION_REPORT.md` | `docs/validation/STAGE_8_FINAL_COMPLETION_REPORT.md` | 19,123 | `4DF1DB3478FB89414C4B812595CF4F84842141796116866FC45A89215B90098B` |
| `ESTATEVISTA_REPORT_SOURCEBOOK.md` | `docs/validation/academic-report/ESTATEVISTA_REPORT_SOURCEBOOK.md` | 39,898 | `A802A8B70A13BCE01BA5EB7339A1F6B71C82EB51306CFBCEFC45C9795143ADE3` |
| `ACADEMIC_EVIDENCE_INDEX.md` | `docs/validation/academic-report/EVIDENCE_INDEX.md` | 4,686 | `A49F4F66ADE39AAD5BD3A440C3414A820165F0887E72751FF5EAAF0D89510C4B` |
| `TESTING_EVIDENCE_REFERENCE.md` | `docs/validation/academic-report/TESTING_EVIDENCE_REFERENCE.md` | 13,234 | `82B14D68D9AD27D25490EECBF61CE1D3F773E0662FEBA7E95D833EFB939B77FE` |
| `API_REFERENCE.md` | `docs/validation/academic-report/API_REFERENCE.md` | 85,353 | `4348E7BF4092A9780E929812E2B9E746B8FE8376A0A6DC74333072B02F2961B3` |
| `DATABASE_SCHEMA_REFERENCE.md` | `docs/validation/academic-report/DATABASE_SCHEMA_REFERENCE.md` | 35,997 | `D8E9FD06BCBB941E974DFC9F9B3ED965F01685193276918D47BB08BB53BCF860` |
| `DIAGRAM_SOURCEBOOK.md` | `docs/validation/academic-report/DIAGRAM_SOURCEBOOK.md` | 18,179 | `839FC4DC0B575BD7E899BFEE257DD81C93EE5DA09DBA12CBC111731543DDC7DE` |
| `SCREENSHOT_CHECKLIST.md` | `docs/validation/academic-report/SCREENSHOT_CHECKLIST.md` | 15,925 | `2B046FD1D29AFA41F64345ED9FC02751EFE6BE586A7F8D146D5D232A5BCA36EE` |

**Preserved total:** 14 files, 300,921 bytes.

Decision registers are already tracked in `docs/` and need no copy:
`STAGE_4_DECISION_REGISTER.md`, `STAGE_6_DECISION_REGISTER.md`,
`STAGE_7_DECISION_REGISTER.md`, `STAGE_8_DECISION_REGISTER.md`.

---

## 2. Deliberately not committed

The complete ignored workspace is `docs/validation/`:

| Area | Files | Bytes (approx.) | Reason not committed |
|---|---:|---:|---|
| Top-level stage reports, logs and sourcebooks | 721 | 135.4 MB | Mostly generated logs and duplicated drafts; curated reports are copied instead |
| `final-audit/` | 119 | 9.9 MB | Includes raw browser and JSON evidence; the two final documents are copied |
| `inquiry-tables/` | 9 | 0.9 MB | Generated table evidence, reproducible from tests |
| `screenshots/` | 28 | 8.4 MB | Binary review captures; contain no unique textual closure facts |
| `stage-4-final-surefire-reports/` | 42 | 1.9 MB | Historical generated test output |
| `academic-report/` | 7 | 0.2 MB | Only the selected source documents are copied |
| `stompjs-7.5.0-extract/` | 85 | 0.5 MB | Third-party dependency extract |
| **Total** | **1,011** | **~157.2 MB** | Full historical workspace remains local |

Also excluded: `backend/target/` build output, Surefire XML (78 reports at the
last local run), JaCoCo HTML/CSV, `.test-postgres/`, `node_modules/` and local
`.env` files.

---

## 3. Sensitivity review

- All 14 preserved Markdown files were scanned for `password=`, `api_secret=`,
  bearer tokens, AWS access keys, GitHub/OpenAI-style keys and private-key
  headers. No credential values were found. The only password-pattern matches
  were JavaScript assignments in `API_REFERENCE.md` (for example
  `this.password = password`).
- No non-local email addresses were found in the preserved files. Demo accounts
  use the reserved `@estatevista.local` domain.
- Screenshots, browser traces and logs were not committed. They remain in the
  local validation workspace and were not exhaustively machine-scanned as
  binaries; they must be reviewed before any external attachment.
- `.env`, `backend/.env` and real provider credentials are Git-ignored and were
  not copied.

---

## 4. Separate archive

A curated archive is produced from `docs/evidence/` after the V2.2 report is
written:

- Path: `docs/validation/V2_2_CURATED_EVIDENCE.zip` (Git-ignored, local)
- Contents: this manifest, `docs/evidence/README.md` and the 14 preserved
  reports.
- Produced size: 87,466 bytes; SHA-256
  `DBB896EBFA9318C0660C7C6889953F3A971CBE78BD30CDF8313EBA8193E0C7FF`.
- The archive is a convenience bundle for submission or review. The tracked
  copies in `docs/evidence/reports/` are the Git-preserved record.

Regenerate it with:

```powershell
Compress-Archive -Path docs\evidence\* -DestinationPath docs\validation\V2_2_CURATED_EVIDENCE.zip -Force
```

---

## 5. Verification status

- Hashes above were computed from the copied files with SHA-256.
- The repository's `docs/validation/` remains untouched.
- The untracked brand and design-reference assets in `frontend/assets/` were not
  deleted, moved or committed. They are intentionally preserved for a V3 design
  decision.
