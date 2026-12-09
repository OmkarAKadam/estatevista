# EstateVista V2 final defect register

The audit confirmed four defects or documented capability gaps at `671cc09`.

| ID | Severity | Area | Demonstration impact |
| --- | --- | --- | --- |
| FA-001 | P1 | Provider-backed property photographs under the packaged content policy | Blocks a demonstration that uses standard provider-hosted photos. Same-origin fixtures display. |
| FA-002 | P2 | Unknown public URLs | Does not block rehearsed routes. A typo or stale link loses the branded recovery path. |
| FA-003 | P3 | Contact confirmation copy | Does not block the inquiry demonstration. The confirmation incorrectly describes the application. |
| FA-004 | P2 | Documented administrator audit history | Blocks a dedicated audit-history walkthrough. The dashboard activity summary and lifecycle audit writes are available. |

## FA-001 — Packaged policy blocks provider-hosted listing photographs

- **Affected pages and sources.** Property discovery and the property details gallery were reproduced. Previews and saved cards use image URLs under the same document policy. See [SecurityConfig.java](../../../backend/src/main/java/com/estatevista/config/SecurityConfig.java), [CloudinaryImageStorage.java](../../../backend/src/main/java/com/estatevista/property/image/CloudinaryImageStorage.java), [property-card.js](../../../frontend/assets/js/property-card.js) and [property-details.js](../../../frontend/assets/js/property-details.js).
- **Preconditions.** Serve a packaged page under its current CSP and return a published listing whose image is on the application's designated Cloudinary delivery host. The audit changed only the first listing's image URL in a local browser response, used a synthetic provider-format path and guarded the external route.
- **Reproduction.** Open property discovery; allow the browser to render that listing; inspect the thumbnail and the browser's security-policy event.
- **Expected.** A listing using the configured provider can display its approved photograph.
- **Actual.** Chromium emitted an `img-src` violation and the card substituted its placeholder. The route guard recorded zero outbound provider requests. The same page displayed locally hosted fixture photos.
- **Probable cause.** The adapter returns `res.cloudinary.com` image URLs. The document policy sets `default-src 'self'` without an image-specific source list, so off-origin images inherit the same-origin restriction.
- **Minimal correction.** Align image delivery and the document policy for the approved topology. Prefer an image-only rule scoped to the approved delivery origin or an existing same-origin delivery path. Verify the same policy still denies unapproved hosts and retest property cards and galleries.
- **Evidence.** [Browser observation](evidence/visual-findings.json) · [Card placeholder](evidence/media-policy-fallback-390.png) · [Gallery observation](evidence/gallery-and-css.json) · [Gallery placeholder](evidence/media-policy-gallery-1440.png)

This confirms behavior under the packaged local policy using a synthetic provider URL. Actual Cloudinary uploads, transformed assets and hosted deployment were outside scope.

## FA-002 — Misspelled public path returns an authentication error

- **Affected route and sources.** Unknown public page routes. See [SecurityConfig.java](../../../backend/src/main/java/com/estatevista/config/SecurityConfig.java) and [404.html](../../../frontend/404.html).
- **Preconditions.** Open the packaged application as a guest.
- **Reproduction.** Navigate to `/final-audit-missing-page`, then open `/404.html` directly.
- **Expected.** The unknown public path returns HTTP 404 and displays the branded recovery page with links back to browsing.
- **Actual.** The unknown path returned HTTP 401 without the recovery page. Direct `/404.html` displayed the correct heading and links.
- **Probable cause.** The static allowlist admits the dedicated file. The default security matcher handles the unknown path before the public page fallback can render it.
- **Minimal correction.** Route unknown public document requests through the branded 404 without changing authentication and deny-by-default behavior for API, actuator or WebSocket routes.
- **Evidence.** [Retest log](evidence/live-retests.txt) · [Unknown route screenshot](evidence/unknown-route-390.png)

## FA-003 — Contact submission incorrectly says the application has no backend

- **Affected page and sources.** [contact.html](../../../frontend/contact.html) and [contact.js](../../../frontend/assets/js/contact.js).
- **Preconditions.** Open Contact and enter valid synthetic values in the demonstration form.
- **Reproduction.** Submit the valid form and read the visible confirmation.
- **Expected.** The confirmation explains that this form runs locally and directs visitors to a property inquiry when appropriate.
- **Actual.** The form correctly validates locally and makes no POST. Its confirmation also states “EstateVista has no backend,” which contradicts the live application.
- **Probable cause.** The demonstration form retained copy from the earlier standalone frontend.
- **Minimal correction.** Replace the outdated sentence and retain the explicit no-delivery description. A new contact service is unnecessary for this correction.
- **Evidence.** [Contact confirmation screenshot](evidence/contact-confirmation-390.png) · [Retest log](evidence/live-retests.txt)

## FA-004 — Documented administrator audit history route is unavailable

- **Affected module and sources.** Audit history contract in [API specification §15](../../API_SPECIFICATION.md) and [FRD §12](../../FRD.md), implemented audit writes in [AuditEventService.java](../../../backend/src/main/java/com/estatevista/audit/AuditEventService.java), and the [security route configuration](../../../backend/src/main/java/com/estatevista/config/SecurityConfig.java).
- **Preconditions.** Sign in as an owner-authorized administrator on the isolated application with audit events present.
- **Reproduction.** Open the administrator dashboard, then request the documented `/api/v1/admin/audit-logs?page=0&size=10` history route in the same session.
- **Expected.** An authorized administrator can retrieve the documented read-only audit history.
- **Actual.** The dashboard returned HTTP 200 with recent activity. The dedicated audit history route returned HTTP 404. The database contained account lifecycle audit records.
- **Probable cause.** Audit writes and the whitelisted dashboard aggregate have implementations. The documented standalone history endpoint has no application controller mapping.
- **Minimal correction.** Resolve the acceptance scope for dedicated history. If it is deferred, explicitly align the FRD and API specification with the existing dashboard and operational audit evidence. If required, deliver a narrowly authorized, read-only and paginated endpoint with redacted fields as a separately approved correction.
- **Evidence.** [Independent contract checks](evidence/contract-cases.txt) · [Database result](evidence/live-cases.json)

## Separate from confirmed defects

- **Environment blocker.** Valid image upload returned HTTP 503 because the test application intentionally had provider storage disabled. The same run rejected an unsupported type with HTTP 415 and verified metadata editing. Live provider upload and cleanup remain outside the local audit evidence.
- **Known limitation.** Contact is a local demonstration and does not send or store a message. Account activation uses out-of-band token delivery in the approved workflow.
- **Browser coverage limit.** Chromium results cannot establish Firefox, WebKit, physical-device or assistive-technology compatibility.
- **Optional.** Defer broad visual redesign, dashboard changes, provider substitutions and architectural changes. No confirmed P0 or P4 finding was recorded.
