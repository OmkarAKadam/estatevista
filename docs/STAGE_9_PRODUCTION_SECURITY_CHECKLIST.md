# Stage 9 production security verification

**P-12 remains open.** The Stage 9.3 approved topology serves the static
frontend, REST and WebSocket from a single origin on a Render Free web service
(Docker, Java 21) with the database on Neon Free PostgreSQL and media on
Cloudinary Free; the frontend is packaged into the Spring Boot artifact and the
API uses relative same-origin REST and WebSocket endpoints. Exact staging and
production FQDNs, provider settings and credentials remain owner decisions.
Run the checks on isolated hosted staging before requesting production
authorization. Local Java 21 and browser results are separate evidence.

The local same-origin packaging, Docker runtime configuration and static-route
authorization prepared during Stage 9.3 are reviewed; the hosted execution of
the P-12 gates still requires separate authorization and evidence.

| Gate | Hosted verification and release evidence |
|---|---|
| Hostnames and TLS | Record the exact HTTPS site and API origins under the same registrable domain, plus the direct `wss://<api-host>/ws` endpoint. Verify browser trust, hostname, chain, expiry, redirect and renewal behavior. Rehearse reverting invalid proxy or certificate configuration. |
| Runtime frontend | Pin the final Verdant Atelier revision. Verify `window.ESTATEVISTA_CONFIG` sets the exact HTTPS `/api/v1` target before modules load. Verify WSS derivation or its explicitly configured equivalent. Exercise credentialed requests on all protected pages. |
| Session and CSRF | Verify the API sets a host-only, Secure, HttpOnly cookie with approved SameSite and path attributes. Check credentialed cross-origin requests, session-bound CSRF exchange and rotation, exact Origin/Referer validation, rejection of stale credentials and logout expiration matching issuance. The same-name cookie on other scopes and unrelated sessions must survive logout. |
| CORS response headers | In the browser at the allowed site origin, read `X-CSRF-TOKEN` and the live limiter's `Retry-After`. Verify the recovery window and a subsequent successful call. Verify the unapproved origin does not receive credentialed access. |
| Trusted proxy and rate limits | Define the authorized proxy hops and prevent direct bypass of their forwarding policy. Verify effective remote address, scheme and address isolation from approved ingress. Confirm rate buckets and `Retry-After` behind the actual proxy without exposing forwarded headers or security credentials in evidence. |
| WebSocket | Verify direct WSS upgrade, exact origin and session-bound CSRF on CONNECT, denied role/origin cases, reconnect and idle timeouts with the deployed proxy. Verify final dispatch, logout/expiry/revocation closure and preservation of unrelated connections. |
| Single serving JVM | Disable scaling and automatic promotion. Prove the old JVM has stopped serving and releasing protected socket traffic before its replacement accepts requests, during deploy, maintenance and rollback. Record timestamps/process evidence and plan a maintenance window. Never infer non-overlap from replica count alone. |
| Health and metrics | Use authorized probes. Verify minimal public health responses, no public operational details or metrics and restricted diagnostic access. Check service health, database use, timeouts and abnormal revocation/denial rates after release or rollback. |
| Audit and recovery | Record credential-safe evidence for successful login, role and owner changes, expiry, rate limits, and rollback. Protect historic lifecycle revision events. Confirm the selected restore procedure and production owner rehearsal under the separately approved runbooks. |

The stage handoff and release review must record the approved hostnames and owners, verification artifacts and residual decisions. Production promotion still requires separate authorization.
