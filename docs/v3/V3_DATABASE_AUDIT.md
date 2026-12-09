# EstateVista V3 Database and Persistence Audit

| Field | Value |
|---|---|
| Document | V3 Database and Persistence Audit |
| Status | **Audit output (Stage 1)** — findings are proposals pending owner review |
| Date | 2026-12-09 |
| Baseline | `v2.0.0-s7` (`0b0a914540974f60ccbbc9b9608794768af1b515`) |

## 1. Scope and method

Reviewed all Flyway migrations V1–V20, JPA entities, repositories, and the
persistence configuration relevant to the V3 work programme (identity linking,
property coordinates, visit scheduling, audit history, retention).

## 2. Migration integrity

- Migration chain is linear V1–V20 with later hardening migrations
  (V18 inquiry lifecycle tightening, V19 chat idempotency).
- `application.yml` sets `flyway.validate-on-migrate: true`, `clean-disabled:
  true`, and Hibernate `ddl-auto: validate`; no schema drift is silently created.
- Baseline run in Stage 1 validated all migrations on a disposable PostgreSQL 18
  cluster (`estatevista_test`): "Successfully validated 20 migrations" and
  schema state reached version `v20`.

## 3. Constraint and integrity findings

| ID | Title | Severity | Status |
|---|---|---|---|
| DB-01 | `properties.latitude/longitude` nullable with range checks only; no lat/long pair constraint | Medium | Confirmed |
| DB-02 | No Google identity provider/subject storage yet (`users.password_hash` NOT NULL with no identity link table) | High (for V3 readiness) | Confirmed |
| DB-03 | Conversation status/participant invariants not DB-enforced | Medium | Confirmed |
| DB-04 | No retention/purge strategy for notifications, messages, audit logs, tokens, rate-limit events, outbox dead letters | Medium | Confirmed |

## 4. Data growth and retention

- Spring Session JDBC cleanup is configured (expiry cleanup).
- Rate-limit events use per-key window deletes; no global expired-row purge job
  identified in the reviewed service.
- Notification, message, read-state, audit, and outbox tables lack an explicit
  retention policy; retention decisions are deferred (V3-05, V3-06, V3-15).

## 5. Entity-to-schema consistency

- Key entity fields, nullability, lengths, and check constraints reviewed against
  migrations; no critical mismatch confirmed in the inspected subset.

## 6. V3 schema implications (future work, no schema changes in Stage 1)

- Property coordinates: nullable lat/long with range checks exist; pairing and
  geo-index requirements are Stage 4 considerations (approved V3 direction).
- Google identity linking: requires new identity-link model/migration (V3-08).
- Visit scheduling: requires new domain model/migration (V3-05 approved feature).
- Audit history: existing `audit_logs` storage supports bounded admin summary;
  standalone history endpoint is deferred (V3-06).

## 7. Conclusion of database audit

Persistence architecture is consistent and hardened for V2 baseline behaviour;
Stage 1 made **no schema changes** and did not modify released migrations.
Identified gaps are forward-looking and should be resolved only in later stages
with owner approval and stage-specific verification.

---

*Cross-reference: [V3_FINDINGS_AND_STAGE2_SCOPE.md](V3_FINDINGS_AND_STAGE2_SCOPE.md).*
