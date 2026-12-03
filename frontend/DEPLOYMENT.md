# Deployment Guide — Planned Vercel Setup

> **Status: planned, not completed.** EstateVista has not been deployed from
> this repository yet. This document describes the intended Vercel
> configuration and the checks to run after deployment. It is not evidence that
> a deployment exists.

---

## Target platform

EstateVista is a static multi-page site with no build step. The planned host is
[Vercel](https://vercel.com/), using the approved GitHub source and a separately
authorized production promotion.

| Setting | Planned value |
|---|---|
| Platform | Vercel |
| Framework preset | **Other** |
| Root directory | `frontend` |
| Build command | **None** — leave empty |
| Output directory | `frontend` (`.` relative to the Root Directory) |
| Install command | **None** |
| Environment variables | None are consumed by Vercel itself; the deployed HTML must set `window.ESTATEVISTA_CONFIG.apiBaseUrl` to the API host (see below) |
| Production branch | `main` |
| Source repository | `https://github.com/OmkarAKadam/estatevista.git` |

No `vercel.json` is currently committed. Vercel's zero-config static deployment
is expected to work with the settings above. Add configuration only if the
platform requires it during setup.

**Required runtime configuration.** `assets/js/core/config.js` refuses to use a
production API unless `window.ESTATEVISTA_CONFIG.apiBaseUrl` is injected before
the module scripts load. A deployed page without that value shows the curated
service-unavailable state on public property pages and cannot authenticate.
There is no frontend-to-API proxy and no production hostname committed to the
repository; injecting the approved API host is a deployment prerequisite, not
an optional tuning step.

The injected value must be an absolute `http(s)` URL with the exact `/api/v1`
path, no credentials, query string or fragment. HTTPS is required for every
non-local hostname, and the frontend origin must remain in the backend's exact
CORS allow-list. Example:

```html
<script>
  window.ESTATEVISTA_CONFIG = {
    apiBaseUrl: "https://api.example.com/api/v1",
    webSocketUrl: "wss://api.example.com/ws",
    publicRequestTimeoutMs: 15000,
    publicRequestDeadlineMs: 30000
  };
</script>
```

`publicRequestTimeoutMs` and `publicRequestDeadlineMs` are optional. They are
bounded to 1,000–60,000 ms and default to 15,000 ms per attempt and 30,000 ms
for all automatic public-read retries. Invalid runtime configuration produces a
safe service message instead of a request to an unapproved origin. Do not use
these settings to work around an unavailable API; fix the deployment or backend
instead.

**Rate-limit handling.** Public reads that receive `429` are not retried
automatically. A readable `Retry-After` value (delay-seconds or HTTP-date) is
honoured for its full duration as an absolute expiry timestamp shared by all
public-read channels; a later response cannot shorten it, and waits longer than
one JavaScript timer are chunked against that expiry. Missing, malformed or
CORS-inaccessible values fall back to a documented 60-second cooldown. The
backend exposes `Retry-After` and `X-CSRF-TOKEN` to the approved exact origin.
Verify browser access to both headers on the hosted topology before release.

---

## Prerequisites

Before deploying:

- The Stage 6 documentation changes are reviewed and merged.
- A GitHub repository exists and contains the project.
- The production branch is `main`.
- A Vercel account is available.
- The custom `404.html` root-relative paths have been verified locally (see
  [Custom 404 behavior](#custom-404-behavior)).
- The repository URL is recorded in `README.md`; the demo URL is added only after a real deployment exists.

These prerequisites are not all complete yet.

---

## Planned GitHub integration

1. In Vercel, choose **Add New → Project**.
2. Select the existing GitHub repository
   `https://github.com/OmkarAKadam/estatevista.git`.
3. Set the framework preset to **Other** and Root Directory to `frontend`.
4. Leave the build command, install command and output directory at their
   no-build defaults; the output is the `frontend` root.
5. Disable automatic production promotion from GitHub before connecting the
   production project. Prepare the approved revision in isolated staging.
6. Inject `window.ESTATEVISTA_CONFIG.apiBaseUrl` into the staging HTML before
   the module scripts load, using the approved staging API hostname.
7. Verify the staging build and runtime configuration. Promote the approved
   production artifact only after the required checks and explicit approval.

See the [production security checklist](../docs/STAGE_9_PRODUCTION_SECURITY_CHECKLIST.md)
for the P-12 release gates.

The GitHub remote exists and is recorded in `README.md`. No Vercel project,
deployment, or production API hostname is configured by this document.

---

## Custom 404 behavior

Vercel static hosting uses a root `404.html` file for unmatched routes.

**Current state:** `404.html` uses root-relative paths for every local resource
and link, including `/assets/css/theme.css`, `/assets/css/components.css`,
`/assets/js/main.js`, `/assets/images/brand/favicon.svg`, `/index.html`,
`/properties.html`, `/about.html` and `/contact.html`. External Bootstrap and
Google Fonts URLs are unchanged. The skip link still targets the in-page
`#main` anchor.

This was verified locally with a server that returns the root `404.html` with an
HTTP 404 status for unmatched paths, emulating Vercel's custom 404 behaviour:

- `/404.html` returned 200 with the custom page, theme and component styles,
  running JavaScript and Bootstrap.
- A nested missing route such as `/properties/nonexistent-page` returned 404 and
  loaded the same styled page.
- All four local assets and all navigation links returned 200 from the nested
  route, with no local asset failures or JavaScript exceptions.

Production verification on Vercel is still pending. After deployment, test both:

- A missing top-level route, for example `/missing-page`.
- A missing nested route, for example `/missing/nested-page`.

Confirm each response uses the custom page with the intended HTTP 404 status,
loaded styles and scripts, and navigation links that resolve to the root-level
pages.

---

## Post-deployment verification checklist

### Pages and navigation

- [ ] The homepage loads at `/` and at `/index.html`.
- [ ] Primary navigation works from every page.
- [ ] The mobile navigation opens, closes and returns focus appropriately.
- [ ] `properties.html` renders all five listings.
- [ ] `about.html` and `contact.html` load with their page-specific styling.
- [ ] `404.html` is served for an unmatched route with a 404 status.
- [ ] The footer year and footer links render correctly.

### Listing and detail behaviour

- [ ] Keyword, property-type, minimum-price and maximum-price filters update the
      listing grid.
- [ ] Sorting by price ascending and descending works.
- [ ] Filter state survives a page reload through the query string.
- [ ] Clearing filters returns to the full collection.
- [ ] `property-details.html?id=sunlit-courtyard-villa` renders the correct
      property.
- [ ] An unknown or missing `?id=` value shows the property-not-found state.
- [ ] Gallery thumbnails change the main image and keyboard arrow keys work.
- [ ] Related properties render and link correctly.

### Contact form

- [ ] Empty submissions show field-level validation messages.
- [ ] Invalid email addresses are rejected.
- [ ] Valid submissions show the local demonstration notice.
- [ ] No network request is made when the form is submitted.
- [ ] The page clearly states that submissions are not sent or stored.

### Visual and runtime checks

- [ ] Pages are checked at mobile, tablet and desktop widths.
- [ ] No horizontal page overflow appears at the checked widths.
- [ ] Bootstrap styles and Fraunces/Inter fonts load from their CDNs.
- [ ] Font fallbacks remain readable if a CDN is blocked.
- [ ] Deep links to property details work directly, not only through the
      listing page.
- [ ] The browser console shows no unexpected errors.
- [ ] Local images and the favicon load with successful responses.

### Platform checks

- [ ] The production deployment is built from the intended `main` commit.
- [ ] HTTPS is active and the site does not redirect to an insecure URL.
- [ ] Cache headers and asset responses are appropriate for a static site.
- [ ] The final deployment URL is added to `README.md`.

---

## HTTPS

Vercel provides HTTPS automatically for its generated deployment domains. No
manual certificate setup is planned. After a custom domain is attached, verify
that HTTPS works for both the apex and `www` variants if both are configured.

---

## Custom domain

The custom domain is optional and has not been chosen.

Planned steps:

1. Open the Vercel project.
2. Go to **Settings → Domains**.
3. Add the domain.
4. Follow Vercel's DNS instructions for the apex and/or `www` record.
5. Wait for DNS verification and certificate issuance.
6. Decide whether one hostname should redirect to the other.
7. Update the live demo URL in `README.md`.

Do not add a domain until the repository owner has confirmed ownership and DNS
access.

---

## Rollback

If a deployment has a problem:

1. Open the Vercel project's **Deployments** list.
2. Select the last known-good production deployment.
3. Promote it back to production, or redeploy that commit.
4. If the problem is in the repository, revert the offending commit on `main`
   and push the revert.

Because the site is static, there is no database migration or server rollback to
coordinate.

---

## Troubleshooting

### The site loads without Bootstrap styling

- Confirm the Bootstrap CDN request succeeds.
- Confirm the `integrity` and `crossorigin` attributes in the page head still
  match the pinned Bootstrap 5.3.3 files.
- Confirm `theme.css` loads after Bootstrap.

### Fonts fall back to system fonts

- Google Fonts requires network access.
- The fallback stacks are intentional; a blocked font CDN is not a deployment
  failure by itself.
- If privacy or offline use matters, self-hosting the fonts is a future option,
  not part of the current implementation.

### Listings or details are empty

- Confirm JavaScript is enabled.
- Confirm `assets/js/data.js` and the page-specific scripts return successful
  responses.
- Check the browser console for blocked assets or script errors.
- Confirm the details URL includes a valid `?id=` value.

### The custom 404 page is unstyled

The current `404.html` uses root-relative paths for its local assets and
navigation, so nested missing URLs should render correctly. If it is still
unstyled after deployment:

- Confirm the platform serves the root `404.html` for unmatched paths.
- Confirm the stylesheet, script, favicon and navigation references in
  `404.html` all begin with `/`.
- Check the browser network panel for the actual requested URLs and statuses.

### The contact form does not send anything

This is intentional. The form is a client-side validation demonstration with no
backend or external form service.

### The deployment shows older content

- Check which branch and commit Vercel deployed.
- Confirm the production branch is `main`.
- Confirm the latest commit was pushed successfully.
- Use the deployment list to inspect the commit SHA.

### A `.html` URL redirects unexpectedly

The planned configuration does not require clean URLs. If clean URLs are enabled
later, review internal links and the active-navigation script before changing
the setting.

---

## Out of scope

This deployment phase does not add:

- A backend or serverless functions. The API is a separately deployed Spring
  Boot service; this frontend deployment does not create or proxy it.
- A database.
- Chat or conversational functionality.
- Animations or new interactive features.
- Analytics, tracking or advertising.
- SEO/social metadata beyond what already exists.
