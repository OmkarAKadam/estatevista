# EstateVista

A responsive, multi-page property discovery website built with static HTML, CSS
and vanilla JavaScript. It presents fictional property listings across India
with search, filtering, sorting, detail views, a small image gallery, an About
page, a Contact page with client-side validation, and a custom 404 page.

There is no frontend framework and no build step. Public property listings and
details, account registration, login, session detection, current-user retrieval,
and logout are integrated with the Spring Boot API. The approved deployment
packages these sources into the Spring Boot artifact, so the frontend, REST API
and WebSocket endpoint share one origin; the local `dev-server.mjs` runs the
frontend on a separate port for UI work. The home-page
"Latest properties" rail lists recently added published listings from the
public API; a separate `featured` endpoint remains denied pending an approved
contract. See
[`docs/AUTHENTICATION.md`](docs/AUTHENTICATION.md) for the authentication
contract and development setup.

All company details, agent names, listings, prices, testimonials and contact
details are invented for demonstration purposes.

> **Fictional content notice.** EstateVista is a demonstration project. No
> listing on this site represents a real property, and no contact detail belongs
> to a real company.

---

## Repository and demo links

| Item | Value |
|---|---|
| GitHub repository | https://github.com/OmkarAKadam/estatevista.git |
| Live demo | _TBD — no Vercel deployment has been performed_ |
| Deployment guide | [`DEPLOYMENT.md`](DEPLOYMENT.md) |
| Stage 5 QA record | [`docs/QA.md`](docs/QA.md) |

---

## Table of contents

- [Project overview](#project-overview)
- [Visual preview](#visual-preview)
- [Repository and demo links](#repository-and-demo-links)
- [Stage status](#stage-status)
- [Technology](#technology)
- [Project structure](#project-structure)
- [Pages](#pages)
- [Local development](#local-development)
- [Stylesheet order](#stylesheet-order)
- [Design tokens](#design-tokens)
- [Component foundations](#component-foundations)
- [Accessibility baseline](#accessibility-baseline)
- [Stage 5 QA summary](#stage-5-qa-summary)
- [Property data](#property-data)
- [Known limitations](#known-limitations)
- [Deployment](#deployment)
- [Future direction](#future-direction)
- [Credits](#credits)
- [Troubleshooting](#troubleshooting)
- [Roadmap](#roadmap)

---

## Project overview

EstateVista is a static demonstration of how residential property listings can
be presented with clarity and restraint. The site uses Indian Rupees (INR) and
a small, curated fictional dataset rather than a large generated catalogue.

Implemented functionality includes:

- A homepage hero, homepage search, latest-properties rail and category links.
- A property listing page with keyword, type, minimum-price and maximum-price
  filters, sorting, and shareable query-string state.
- A property details page driven by `?id=<uuid>`, fetched from the live public
  API, with a selectable image gallery and a related-properties rail.
- An About page describing the fictional studio.
- A Contact page with a client-side validated demonstration form.
- A custom 404 page.
- Buyer registration and login pages integrated with the session-based backend.
- Authentication-aware navigation with current-user detection and logout.

Published listings and detail data are fetched from the EstateVista API; the
browser applies the minimal keyword/type/price filters to the loaded page and
handles gallery selection. The contact form is client-side only. Authentication
also uses the EstateVista API.

---

## Visual preview

Screenshots of the current build, captured from the locally served site at a
1440 × 1000 desktop viewport.

### Homepage

![EstateVista homepage with hero, search form and site navigation](docs/screenshots/homepage.png)

### Property listings

![Property listings page with filters and a grid of property cards](docs/screenshots/property-listings.png)

### Property details

![Sunlit Courtyard Villa details page with gallery, price and property facts](docs/screenshots/property-details.png)

---

## Stage status

**V1 Stages 1–5 are complete; V1 Stage 6 (documentation + deployment) closed;
V2 (including Stage 9 redesign, Stage 9.1–9.3 verification, V2.2 remediation)
released as `v2.0.0-s7`.** EstateVista V3 (target `v3.0.0`) Stage 1 is
executed and awaiting owner review; Stage 2+ are not started. See
[`../docs/V3_BACKLOG.md`](../docs/V3_BACKLOG.md) and
[`../docs/v3/V3_ROADMAP_AND_SCOPE.md`](../docs/v3/V3_ROADMAP_AND_SCOPE.md).

V1 history (retained): foundation; homepage; listings; detail; QA; docs;
registration/login/session; property management/listing/detail. V2 Stage 3.7
registration, login, session, logout; V2 Stage 4.7/4.8 property management,
public listing/detail; Stage 9 redesign; Stage 9.1 acceptance; Stage 9.2
security; Stage 9.3 release hardening; V2.2 remediation.

The GitHub remote exists and is linked above. No Vercel deployment has been
performed; the live demo link remains a placeholder. Approved production
deployment is single-origin Spring Boot hosting (see Deployment); Vercel
hosting mentioned in older drafts is not the current approved target.

---

## Technology

| Concern | Choice |
|---|---|
| Markup | HTML5 |
| Styling | CSS3 with custom properties |
| Behaviour | Vanilla JavaScript: ES modules for authentication and existing classic scripts for the property catalogue, with modern browser APIs such as `URLSearchParams` and `Element.closest` |
| UI framework | Bootstrap 5.3.3 served from pinned local `/vendor/bootstrap/5.3.3` |
| Typefaces | Cormorant Garamond (display), Crimson Pro (editorial), Manrope (body/controls); locally hosted WOFF2; OFL licences |
| Currency | Indian Rupees (INR, ₹) |
| Property data | Published listings/details fetched from `/api/v1/properties`; homepage "Latest properties" from public API; no `featured`; no `assets/js/data.js`; no `is_featured` schema; featured remains denied pending approved contract |
| Authentication | Session-based Spring Boot API; secure HttpOnly session cookie + CSRF token repository; preserved session/CSRF model |
| Build step | None |
| Hosting | Approved target: single-origin Spring Boot static hosting; Vercel static hosting mentioned in older drafts is not the current approved target; not deployed |

No `package.json` exists by design. There is nothing to install, bundle or
compile. Bootstrap and web fonts are served locally from `vendor/`; no runtime
CDN is required for full visual treatment (CSP restricts external assets).
Authentication features require the backend API described in
[`docs/AUTHENTICATION.md`](docs/AUTHENTICATION.md); public property listings
still work when only the API property endpoints are available, per Known
limitations.

---

## Project structure

```text
EstateVista/
├── index.html                  Homepage
├── properties.html             Listing browse page
├── property-details.html       Single listing (?id=<uuid>)
├── about.html                  Company and studio information
├── contact.html                Contact details and demonstration form
├── login.html                  Buyer login page
├── register.html               Buyer registration page
├── 404.html                    Custom not-found page
├── dev-server.mjs              Zero-dependency static development server
├── assets/
│   ├── css/
│   │   ├── theme.css           Tokens, Bootstrap overrides, base elements
│   │   ├── components.css      Buttons, badges, chips, cards, forms, auth nav
│   │   ├── home.css            Homepage composition
│   │   ├── property-details.css Single-listing composition
│   │   ├── about.css           About-page composition
│   │   ├── contact.css         Contact-page composition
│   │   └── auth.css            Login and registration page composition
│   ├── js/
│   │   ├── data.js             Local featured-showcase dataset (global array)
│   │   ├── main.js             Shared progressive enhancement
│   │   ├── home.js             Featured rail and homepage search
│   │   ├── property-card.js    Shared property-card renderer
│   │   ├── properties.js       Live listing fetch, filters, sorting and grid
│   │   ├── property-details.js Live detail fetch, renderer and gallery
│   │   ├── public/
│   │   │   └── property-public-api.js  Read-only public API bridge
│   │   ├── contact.js          Contact-form validation
│   │   ├── core/
│   │   │   ├── api.js          Credentialed API client and CSRF memory
│   │   │   └── config.js       API base URL resolution
│   │   └── auth/
│   │       ├── auth-state.js   In-memory presentation state
│   │       ├── auth-service.js Register, login, session, logout
│   │       ├── auth-ui.js      Navigation, form helpers, safe redirects, guard
│   │       ├── auth-init.js    Per-page session bootstrap
│   │       ├── login-page.js   Login validation and messaging
│   │       └── register-page.js Registration validation and messaging
│   └── images/
│       ├── about/              Studio interior photograph
│       ├── brand/              favicon.svg and property-placeholder.svg
│       ├── categories/         Apartment, villa and row-house tiles
│       ├── heroes/             Homepage hero photograph
│       ├── properties/         Five listing photographs
│       └── team/               Reserved directory; only .gitkeep is committed
├── docs/
│   ├── AUTHENTICATION.md       Stage 3.7 authentication contract and checklist
│   ├── QA.md                   Stage 5 QA record
│   └── screenshots/            README preview images (3 PNGs)
├── DEPLOYMENT.md               Planned Vercel deployment guide
├── .gitattributes              Text and binary file handling
├── .gitignore
└── README.md
```

The `assets/images/properties/` and `assets/images/heroes/` directories retain
`.gitkeep` files so the directories exist even when empty. The `team/` directory
is reserved for future portraits; no team photography is currently committed.

---

## Pages

| Page | Purpose |
|---|---|
| `index.html` | Homepage with hero, search, featured properties and categories |
| `properties.html` | Full listing grid with filters, sorting and URL-driven state |
| `property-details.html` | Single property view selected by `?id=<uuid>` and fetched live |
| `about.html` | Fictional studio story, mission, values and team section |
| `contact.html` | Studio details and client-side validated demonstration form |
| `login.html` | Buyer login, session bootstrap and authenticated redirect |
| `register.html` | Buyer registration with client-side validation |
| `404.html` | Custom page for unmatched routes |

The listing and details pages depend on `assets/js/data.js`; the homepage also
uses it for the featured rail. Authentication pages and the shared header load
the ES-module auth layer from `assets/js/core/` and `assets/js/auth/`.

---

## Local development

The site is static, so any static file server works. The repository includes a
zero-dependency Node.js server, which is the recommended option because it keeps
the frontend and API hostnames aligned for cookie credentials.

From the repository root:

```bash
node frontend/dev-server.mjs
```

Then open <http://localhost:5500/>. If you use Python or `npx serve`, run the
command from the `frontend` directory so the site root is served, not the
repository root:

```bash
cd frontend
python -m http.server 5500
# or
npx serve .
```

`npx serve` downloads a temporary package on first use, so it requires Node.js
and network access.

Authentication requires the separate Spring Boot API running on
`http://localhost:8080` with the frontend origin allowed in
`APP_CORS_ALLOWED_ORIGINS`. See [`docs/AUTHENTICATION.md`](docs/AUTHENTICATION.md)
and `docs/DEVELOPMENT_SETUP.md` for the backend and database setup. Public
listings and details require the API; the home-page featured showcase and
contact form work without it.

**Why use a server instead of opening the files directly?** The pages load
relative assets, resolve query parameters such as `?id=` and the listing
filters, and the authentication modules use `fetch()`. Serving over HTTP keeps
that behaviour consistent across browsers. Opening `index.html` through
`file://` may work for basic reading, but it is not the recommended development
path.

The property dataset is a plain JavaScript global specifically so that no
`fetch()` or CORS setup is required for the catalogue. To stop the server, press
`Ctrl+C` in the terminal.

---

## Stylesheet order

This order is required — custom tokens must load after Bootstrap so the
overrides win:

1. Google Fonts stylesheet
2. Bootstrap 5.3.3 (`bootstrap.min.css`, CDN, with `integrity`)
3. `assets/css/theme.css`
4. `assets/css/components.css`
5. The page-specific stylesheet where one exists (`home.css`,
   `property-details.css`, `about.css`, `contact.css` or `auth.css`)

Bootstrap's JavaScript bundle is included on every page because the responsive
navigation uses the Bootstrap collapse component.

---

## Design tokens

All tokens live in `:root` inside `assets/css/theme.css`. Use the token, never a
raw hex value.

### Colour

| Token | Value | Role |
|---|---|---|
| `--ev-forest-900` | `#14342B` | Primary brand, headings, primary buttons |
| `--ev-forest-700` | `#1E4D3F` | Hover and active states |
| `--ev-sage-300` | `#9DB5A5` | Focus ring, muted accents |
| `--ev-terracotta-500` | `#C05B36` | Accent marks and decorative fills |
| `--ev-terracotta-700` | `#A44A2A` | Accent text and accent buttons (AA on white) |
| `--ev-ivory-50` | `#FAF7F2` | Page background |
| `--ev-sand-100` | `#F0EAE0` | Alternate surfaces, image placeholders |
| `--ev-charcoal-900` | `#1C1C1A` | Body text |
| `--ev-slate-600` | `#5F6660` | Metadata and secondary text |
| `--ev-hairline` | `#E2DCD2` | Borders and dividers |
| `--ev-status-available` | `#2F6F4F` | "Available" status |

Contrast note: white text on `--ev-terracotta-500` measures about 4.4:1, which
is below the 4.5:1 AA threshold for normal text. Use `--ev-terracotta-700`
(≈5.8:1) whenever text sits on a terracotta fill. `--ev-terracotta-500` is for
non-text accents.

### Typography

- Headings: `--ev-font-display` (Fraunces), weight 600, tight tracking.
- Body and UI: `--ev-font-body` (Inter), base 16px, line-height 1.6.
- Metadata: `--ev-text-sm` (14px) with muted colour and tabular numerals.
- Prices use `font-variant-numeric: tabular-nums` so digits align across card
  grids.

### Spacing and layout

- 8px scale: `--ev-space-1` (4px, fine adjustments) through `--ev-space-9`
  (96px).
- Content width `--ev-container-max: 1240px`.
- Grid gutter `--ev-grid-gutter: 24px`, applied through `--bs-gutter-x`.
- Section rhythm `--ev-section-pad-y: clamp(40px, 6vw, 96px)`.
- Radii: 4 / 8 / 12 / 16 px plus a pill.
- Shadows are limited to three restrained tokens.

---

## Component foundations

- **Buttons** — `.btn-primary` (forest solid), `.btn-secondary` (forest
  outline), `.btn-accent` (terracotta solid), `.btn-ghost` (inline text),
  `.btn-sm`. All share a 48px minimum height, 8px radius and a 150ms transition.
- **Badges and chips** — `.ev-badge` with `--accent`, `--available`,
  `--neutral` modifiers; `.ev-chip` for filter controls using `aria-pressed`.
- **Property card** — `.card-estate` with `__media`, `__body`, `__price`,
  `__title`, `__meta`, `__footer`. The card uses a stretched link so the whole
  surface is clickable without nesting anchors. `property-card.js` is the shared
  renderer used by the listing grid and the related-properties rail. The homepage
  currently builds its cards in `home.js`; consolidating the two renderers is a
  future maintenance cleanup, not a functional difference.
- **Save control** — `.ev-favorite`, a glass-overlay button driven by
  `aria-pressed`.

---

## Accessibility baseline

- A visible `:focus-visible` outline (3px sage) is defined globally; Bootstrap
  outlines are never removed without a replacement.
- `.ev-skip-link` provides a keyboard bypass to `#main` on every page.
- Motion is suppressed under `prefers-reduced-motion: reduce`, including card
  lift and image zoom.
- Colour pairs were chosen to target AA contrast on body text; see the
  terracotta note above.
- Landmarks: every page has a single `<main id="main">`.
- Interactive components use native buttons, links and form controls where
  possible, with ARIA state kept in sync by JavaScript.

The project does not claim full WCAG conformance. See the Stage 5 QA record for
the scope and limits of the completed audit.

---

## Stage 5 QA summary

Stage 5 completed a responsive, accessibility and functional QA pass. The
reported coverage was:

- Six pages audited.
- Eight viewport sizes.
- Responsive layout and horizontal-overflow checks.
- Functional regression coverage across the site.
- Keyboard navigation and focus checks.
- JavaScript-disabled fallback checks.
- Axe-core scans with **zero violations across 18 audited runs**.

The full record is in [`docs/QA.md`](docs/QA.md). That record documents the
Stage 5 scope and does not certify later changes or claim full WCAG compliance.

---

## Property data

Public listing and detail pages fetch published properties from
`GET /api/v1/properties` and its detail/image/related endpoints through
`assets/js/public/property-public-api.js` and the shared `assets/js/core/api.js`
client. Detail URLs use the server-generated UUID (`?id=<uuid>`). A malformed
ID, a hidden or missing property, or a network failure renders a curated state;
server text is inserted only with `textContent`.

The homepage "Latest properties" section renders published listings returned
by `GET /api/v1/properties`. No `assets/js/data.js`, `window.EV_PROPERTIES`,
local showcase array, `featured`, or `is_featured` contract exists. A
`featured` API endpoint remains denied pending an approved contract.

Prices are formatted at render time by the shared helpers in `property-card.js`
and the homepage card renderer in `home.js`, using Indian conventions such as
`₹4.85 Cr` and `₹95 L`.

Live property records are supplied by the API; per-property image records,
amenities, location and category/subtype data come from the public API response.
No local showcase record shape exists in source.

Live detail data supplies its own `amenities` list; when none is supplied, the
details page shows its documented fallback text.

---

## Known limitations

- **Property listings and details require JavaScript.** The listing grid,
  details view and gallery are rendered client-side. `<noscript>` notices
  explain the limitation, but the pages cannot show listings without
  JavaScript.
- **The contact form is client-side only.** It validates locally and does not
  send, store or forward submissions. There is no contact backend or form
  service.
- **Property and company content is fictional.** Names, prices, addresses,
  telephone numbers, email addresses, testimonials and listings are invented.
- **Authentication requires the API.** The static site has no server-side
  logic of its own. Registration, login, session detection and logout fail
  with a safe network message when the backend is not running. The API's CORS
  configuration must allow the exact frontend origin.
- **Implemented V2 scope:** authentication, authorization, property discovery
  + detail, property management, images, favorites, inquiries, conversations
  + messages, notifications, dashboards, admin user/property management, chat,
  read states, etc. **Still deferred:** saved-search UI, `featured` rail +
  contract, standalone admin audit-log endpoint (V3-06), maps, Google Sign-In
  and other approved V3 additions (see V3 backlog); nothing extra should be
  assumed implemented. Homepage `latest`, not `featured`, is shown.
- **Single-origin deployment is the approved target;** local `dev-server.mjs`
  splits ports only for UI work.

---

## Deployment

Deployment is not completed. The approved target recorded in V3 is
**single-origin Spring Boot** (packaged static frontend + API + WebSocket on
one origin); Vercel static hosting was considered earlier and is not the
current approved target. See [`DEPLOYMENT.md`](DEPLOYMENT.md) (frontend
guide) and [`../docs/V3_BACKLOG.md`](../docs/V3_BACKLOG.md) `V3-01`.

Deployment shape (single-origin Spring Boot; see [`DEPLOYMENT.md`](DEPLOYMENT.md)):

- Packaged static `frontend/` served by Spring Boot; REST + WebSocket share
  origin; no `frontend-to-API proxy` for cross-origin CDN; exact-origin CORS;
  secure session cookie; CSRF; HTTPS in production.
- API base URL handling per approved single-origin setup; `window.ESTATEVISTA_CONFIG`
  runtime overrides remain supported for split-origin dev, with absolute HTTPS
  URL ending in `/api/v1` when used.
- Public read timing is bounded by the optional `publicRequestTimeoutMs`
  (default 15,000 ms) and `publicRequestDeadlineMs` (default 30,000 ms)
  runtime settings. See [`DEPLOYMENT.md`](DEPLOYMENT.md) for the validated
  configuration shape.
- A `429` is never automatically retried. A readable `Retry-After` value is
  enforced in full as a shared absolute cooldown expiry; the 60-second fallback
  applies when the value is missing, malformed or not exposed by CORS.
- The custom `404.html` handles unmatched routes. Its local asset, favicon,
  script and navigation references use root-relative paths, so they still
  resolve when the page is served for a nested missing URL. The local server
  emulating custom-404 fallback was used for verification; production
  verification on the approved host is still pending. See
  [`DEPLOYMENT.md`](DEPLOYMENT.md).

---

## Future direction

V3 approved scope and sequencing are authoritative in
[`../docs/v3/V3_ROADMAP_AND_SCOPE.md`](../docs/v3/V3_ROADMAP_AND_SCOPE.md)
and [`../docs/V3_BACKLOG.md`](../docs/V3_BACKLOG.md); Stage 1 is executed and
Stage 2+ are not started. Planned, not implemented in the current build,
include (non-exhaustive): property comparison; recently viewed; simplified
visit scheduling; EMI calculator; property sharing; public agent profiles;
rule-based recommendations; basic reporting + admin moderation; enhanced
gallery; Google Sign-In; transactional email; maps (MapLibre + OpenFreeMap);
motion/accessibility polish; further redesign completion (Stages 6–8 per
roadmap; V2 stage-9 redesign baseline already incorporates Verdant Atelier);
production deployment (V3-01); audit-history endpoint (V3-06); retention
(V3-05/V3-15). **Not** accurate to say chat, inquiries, database catalogue,
or real enquiry handling are future work: they are implemented in V2.

---

## Credits

- **Bootstrap 5.3.3** — front-end component framework; vendored locally at
  `frontend/vendor/bootstrap/5.3.3/` with retained `LICENSE`.
- **Typefaces** — Cormorant Garamond, Crimson Pro, Manrope (+ Fraunces and
  Inter retained in `vendor/fonts/`); locally hosted WOFF2; SIL Open Font
  License (`OFL.txt`) retained per family. (Earlier Fraunces/Inter references
  in this README are superseded.)
- **Images** — the repository does not record the origin, author or license of
  some WebP photographs. Image provenance and licensing **require verification**
  before public reuse or redistribution; owner-created design materials are
  preserved outside the release per V3 backlog.

No image source or license is asserted here beyond what the repository can
currently establish.

---

## Troubleshooting

**Pages show unstyled content.** Confirm `theme.css` loads *after*
`bootstrap.min.css`, confirm `/vendor/bootstrap/5.3.3/bootstrap.min.css` is
served, and no `integrity` attribute on local assets has been broken by hand.

**Fonts fall back to Georgia or a system sans-serif.** Confirm the local
`/vendor/fonts/` WOFF2 files are served and not blocked by CSP or a server
misconfiguration. The fallback stacks in `--ev-font-display`, `--ev-font-body`
and `--ev-font-editorial` are intentional and keep the layout readable if a
font file cannot load. There is no Google Fonts CDN requirement.

**Listings or homepage "Latest properties" are empty.** Confirm JavaScript is
enabled, the backend API + published listings are available, and there are no
blocked/missing scripts. Check the browser console. There is no
`assets/js/data.js` local featured dataset. (Homepage `latest`, not `featured`,
is shown.)

**The contact form appears to do nothing.** That is expected. It validates
locally and deliberately sends nothing; there is no contact backend.

**The header still shows "Log in" after signing in, or login reports a network
error.** Confirm the backend is running on port 8080, the frontend was opened at
`http://localhost:5500` (or `127.0.0.1:5500`) consistently, and the exact
frontend origin is present in `APP_CORS_ALLOWED_ORIGINS`. See
[`docs/AUTHENTICATION.md`](docs/AUTHENTICATION.md).

**A nested missing URL produces an unstyled 404 page.** This should not happen in
the current build: `404.html` uses root-relative paths for its local assets,
favicon, script and navigation. If it happens after deployment, confirm the host
serves the root `404.html` and that those references begin with `/`. See
[`DEPLOYMENT.md`](DEPLOYMENT.md).

---

## Roadmap

V1 history (complete): foundation; homepage; listings; property details; QA;
documentation + repository hygiene + deployment prep. V1 Stage 2 homepage
"featured" wording is superseded: homepage `latest`, not `featured`, is shown;
no `featured` contract exists.

Current roadmap authority:

- EstateVista V3 ten-stage programme:
  [`../docs/v3/V3_ROADMAP_AND_SCOPE.md`](../docs/v3/V3_ROADMAP_AND_SCOPE.md).
- Preliminary approved backlog: [`../docs/V3_BACKLOG.md`](../docs/V3_BACKLOG.md).
- V3 Stage 1 executed; Stage 2+ not started; see V3 progress + findings in
  [`../docs/v3/`](../docs/v3/).
- V2 release record: [`../ESTATEVISTA_V2_FINAL_RELEASE_REPORT.md`](../ESTATEVISTA_V2_FINAL_RELEASE_REPORT.md)
  and [`../docs/V2_2_COMPLETION_REPORT.md`](../docs/V2_2_COMPLETION_REPORT.md).
