# Preserved Evidence

This directory contains the curated, non-sensitive closure evidence that travels
with the Git repository. The full historical validation workspace
(`docs/validation/`, 1,011 files, about 150 MB) is intentionally Git-ignored and
remains outside the repository.

## Contents

- [`EVIDENCE_MANIFEST.md`](EVIDENCE_MANIFEST.md) — inventory, provenance and
  SHA-256 hashes for every preserved file.
- `reports/` — selected final audit, stage closure, acceptance-ledger and
  academic-report source documents.

## Policy

1. Preserve closure evidence that a reviewer needs to understand what was built,
   how it was verified and what remains open.
2. Do not commit the full historical log, screenshot and extract archive.
3. Do not commit credentials, tokens, private keys, personal data or generated
   build output.
4. Keep historical completion reports unchanged, including their original test
   counts. Current results are recorded in
   [`../V2_2_COMPLETION_REPORT.md`](../V2_2_COMPLETION_REPORT.md).
5. Preserve owner-created design materials and the existing presentation
   database; this directory only holds copied documentation.

## Review performed

Every preserved Markdown file was scanned for common credential and token
patterns (`password=`, `api_secret=`, bearer tokens, AWS/GitHub/OpenAI keys and
private-key headers). The only matches were JavaScript parameter assignments in
the API reference (for example `this.password = password`), not values.
Non-local email addresses were not found. Image, screenshot and log evidence
was not committed; it remains in the local validation workspace.

## Reproducing the archive

The separately produced curated archive is created from this directory. It is
not committed to Git. See the manifest for its path and hash.
