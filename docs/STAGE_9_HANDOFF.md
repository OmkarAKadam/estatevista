# Stage 9 handoff from Stage 8

This register records inherited work and owner decisions for Stage 9 planning. The Stage 8 implementation continues to use the approved single-instance topology.

## Deployment prerequisites

- Verify F-6 configured logout-cookie issuance and expiration on the selected hosted topology. Stage 9.2 uses the Spring Session cookie serializer for both paths. See the [production security checklist](STAGE_9_PRODUCTION_SECURITY_CHECKLIST.md).
- Resolve P-12 exact production hostnames, accepted web and WebSocket origins, cookie attributes/scope and TLS/WSS routing. Verify the selected single-instance topology in deployment smoke tests.
- Preserve F-7 single-instance guarantees. Multi-instance deployment requires explicit approval and verification of coordinated session revocation, CSRF bootstrap and transport authorization.
- Configure production secrets through the deployment environment. Verify Java 21, production session configuration, clean and in-place production database migrations, and the final deployment configuration.
- Preserve security audit events used to derive the account lifecycle revision. Any audit retention policy must preserve these semantics.
- Agree on the operational activation-token delivery process and evaluate the email-provider decision. The currently approved owner delivery is a fallback.
- Rehearse token-bearing packaged bootstrap and reissue in a trusted, unrecorded operator terminal before release. Stage 8.7 verified packaged recovery and the refusal of redirected bootstrap, and exercised the token-bearing service paths with disposable PostgreSQL fixtures.
- Verify real Cloudinary upload, image transformation and deletion, the approved URL host/path behavior, Linux WebP support, and production migration and CI evidence.

## Quality verification

- Verify Firefox, WebKit and Safari, physical devices and assistive technology. Complete accessibility, performance and manual user acceptance checks, including project-wide interaction target consistency.
- Verify genuine protected-page BFCache restoration on an eligible supported browser/topology. Preserve private response caching controls and distinguish a persisted restoration from ordinary back navigation.

## Product and documentation decisions

- S8-D08 general-purpose notification deduplication and S8-D09 notification retention remain pending owner decisions. Additional notification triggers require a separate scope decision.
- Review outstanding formal documentation approvals and Stage 1 conditional approval obligations.
- Plan the complete frontend visual redesign as a separate workstream.
- Review the chat-only idle policy with the owner. The approved implementation treats WebSocket traffic as passive. A future change could renew the idle clock only for the first successful persisted user-initiated send, in the same transaction under the already bound JDBC lease. Passive frames and idempotent retries would leave the clock unchanged. The absolute cutoff, lock order and revocation would still govern the send. This option benefits chat-heavy workflows and expands the server actions that maintain an idle lease.

## Stage 9.3 addendum (single-origin deployment preparation)

The owner-approved Stage 9.3 infrastructure direction (zero recurring cost,
Render Free backend serving the packaged frontend, Neon Free PostgreSQL, Cloudinary
Free, Render-provided HTTPS subdomain, single-origin frontend/REST/WebSocket,
Java 21 on Linux, Docker, GitHub Actions, controlled manual promotion) was assessed
and prepared locally:

- The frontend is packaged into the Spring Boot JAR; public static GET routes are
  permitted in the security chain while `/api/**`, `/actuator/**`, `/ws` and `/error`
  remain deny-by-default.
- Same-origin REST and WebSocket endpoint configuration was prepared in the
  frontend runtime configuration.
- Minimal Java 21 Docker runtime and Render Blueprint (`render.yaml`) were added.
- Database, media, deployment and security documentation was updated.

Hosted verification, P-12 closure and production promotion remain owner decisions
and separate authorization; they were not executed in Stage 9.3.
