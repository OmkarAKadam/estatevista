# EstateVista V3 Architecture and Technology Decisions

| Field | Value |
|---|---|
| Document | V3 Architecture/Technology Decision Record |
| Status | **Approved (owner decisions)** |
| Date | 2026-12-09 |

## 1. Retained foundations (approved)
| Area | Decision | Rationale |
|---|---|---|
| Backend | Keep Spring Boot modular monolith | Preserves working V2 behavior and test investment; avoids rewrite risk |
| Database | Keep PostgreSQL | Existing schema/Flyway/JPA/test infrastructure are stable |
| Migrations | Keep Flyway; never edit released migrations | Preserves schema history and deployed compatibility |
| Frontend | Keep HTML/CSS/vanilla JS | Owner-approved; avoids framework migration risk |
| Media | Keep Cloudinary integration | Existing upload/delete/outbox flow already implemented |
| Deployment shape | Single-origin Spring Boot deployment | Matches current packaging and simplifies CORS/session handling |

## 2. Approved V3 technology choices
| Capability | Decision | Notes |
|---|---|---|
| Google sign-in | Spring Security OAuth2/OIDC | Must preserve existing role/status/session/CSRF model |
| Transactional email | Brevo HTTP API | Used for activation/recovery/approved email workflows; secrets via env |
| Maps | MapLibre + OpenFreeMap | Zero-recurring-cost target; coordinates/model changes deferred to Stage 4 |
| Cost | Zero recurring infrastructure cost target | Subject to verified feasibility; no paid service without approval |

## 3. Explicit non-decisions / exclusions
- No frontend framework migration.
- No PostGIS, no microservices, no unnecessary infrastructure.
- No provider-independent image storage.
- No multi-instance architecture.
- No WebSocket idle-policy modification.
- No AI-powered recommendations.

## 4. Security/quality constraints
- Backend remains authoritative for validation, authorization, and business rules.
- Every endpoint change must be covered by request/service/DB validation as appropriate.
- No secrets in repo/docs/logs; env vars only.
- Existing tests must not be weakened to pass.

## 5. Verdant Atelier frontend foundation

The owner approved and closed Section A. A-IV implements the approved inventory, visual design, architecture and interaction decisions for adoption during the redesign. The finalized EstateVista wordmark and favicon retain their original colours and artwork.

### Colour, borders and elevation

| Role | Tokens and values |
|---|---|
| Brand | Deep Forest `--ev-forest-900` `#1E3A2E`, Alabaster Linen `--ev-ivory-50` `#FAF8F5`, Muted Bronze `--ev-bronze` `#6D5C39` |
| Supporting | Forest Green `--ev-forest-700` `#2E5141`, Soft Sage `--ev-sage-300` `#9DB5A5`, Warm Sand `--ev-sand-100` `#F0EAE0` |
| Neutral | White `--ev-white` `#FFFFFF`, Hairline `--ev-hairline` `#E2DCD2`, Slate `--ev-slate-600` `#5F6660`, Charcoal `--ev-charcoal-900` `#1C1C1A` |
| Success | `--ev-success` `#2F6F4F` on `#EDF2EC` |
| Warning | `--ev-warning` `#94651C`, with stronger warning text `#764F12` on `#F8EEDB` |
| Danger | `--ev-danger` `#983E35` on `#F8EBE8`, with pressed destructive action `#762B24` |
| Information | `--ev-info` `#355F80` on `#EAF1F6` |

Use semantic `--ev-color-*` roles for surfaces, text, borders, hover, selected, disabled, focus and feedback. Use the darker control border for essential UI boundaries and hairline for decorative dividers. Use bronze and forest for ordinary links and actions. Legacy terracotta primitives remain available for existing branded accents where used. Feedback uses explicit language and, where helpful, outline icons. Use bronze focus outlines on light surfaces and linen on dark surfaces.

Radii derive from `--ev-radius-xs/sm/md/lg/pill` (4/8/12/16/999px). Forest-tinted `--ev-shadow-xs` gives minimal elevation, `--ev-shadow-sm` supports card hover and `--ev-shadow-md` is for raised menus, dialogs and overlays.

### Typography

Use local normal-style WOFF2 files. The font axes support Manrope 200–800, Cormorant Garamond 300–700 and Crimson Pro 200–900. Cormorant Garamond serves display headings, Crimson Pro serves editorial prose, and Manrope serves functional copy, navigation, controls, prices, tables and workspaces. Add an `ev-type-*` class to the appropriate semantic heading or text element. Existing page headings retain their legacy scale until page adoption.

| Role / class suffix | Desktop | Mobile |
|---|---:|---:|
| Hero / `hero` | 64–80px | 40–48px |
| Public page / `page` | 48–56px | 32–40px |
| Section / `section` | 36–44px | 28–32px |
| Editorial subheading / `editorial-heading` | 26–32px | 24–28px |
| Editorial description / `editorial` | 20–22px | 18–20px |
| Dashboard / `dashboard` | 28–32px | 24–28px |
| Card / `card` | 18–20px | 16–18px |
| Standard body | 16px | 16px |
| Navigation and buttons / `action` | 14–15px | 14–15px |
| Tables / `table` | 14px | 14px |
| Labels and metadata / `label`, `ev-meta` | 12–14px | 12–14px |

Sizes use relative units and fluid scaling. Heading line height is 1.15 for display and 1.35 for functional headings. Body and editorial copy use 1.6 with an editorial measure of 68ch.

### Layout and stylesheets

The no-build stack keeps local Bootstrap 5.3.3 CSS, then `theme.css` (tokens, font faces, base styles, layout and type utilities) and `components.css` (shared components and interaction/motion utilities). Load layout, feature and page sheets after the foundation. Preserve the existing deliberate final `workspace.css` overrides on workspaces until shell consolidation. Keep product markup, CSS and vanilla ES modules self-hosted, with external styles and scripts.

Use the 4/8/12/16/24/32/48/64/96px spacing tokens, a 24px grid gap, 16–20px mobile gutters and the existing `clamp(40px, 6vw, 96px)` section padding. `ev-container` caps standard pages at 1240px. Add `ev-container--wide` for discovery up to 1440px or `ev-container--bleed` to a page-level container for full width. Use `ev-content--auth` for an auth region up to 30rem and fluid width for workspaces. `ev-grid` wraps equal tracks with an optional `--ev-grid-min` set in an external stylesheet. Retain Bootstrap's breakpoints below 576px, then at 576, 768, 992, 1200 and 1400px.

### Component contracts

| Use | Foundation classes |
|---|---|
| Actions | Bootstrap `btn` with `btn-primary`, `btn-secondary`, `btn-accent`, `btn-ghost`, `btn-danger` or `btn-on-dark`. Use `btn-sm` and `btn-lg` for size |
| Fields | `form-label`, `form-control`, `form-select`, `ev-field-help`, `ev-field-error` and `ev-field-success`. Link feedback via `aria-describedby`, mark errors with `aria-invalid` |
| Selection and status | `ev-chip` on a button with `aria-pressed`; `ev-badge` with a named semantic modifier and meaningful status text |
| Grouping | `ev-section-heading`, `ev-divider`, `ev-surface` with optional `--card` or `--raised`, `ev-empty-state` with a heading and context |
| Feedback and loading | `ev-notice` with `--success`, `--warning`, `--danger`, `--info`, and optional `--inline`; `ev-skeleton` shapes or `ev-skeleton-shimmer`. Hide decorative loading shapes from assistive technology and expose a text status. |

Use native labels, buttons, links and form control semantics. Reserve live regions for dynamic feedback and alerts for urgent updates. Target WCAG 2.2 AA with 4.5:1 contrast on normal text, 3:1 on large text and essential UI indicators, visible keyboard focus, approximately 44px targets, appropriate alt text, 200% text resizing and narrow-width wrapping. Application-wide conformance verification belongs to Stage 9.

### Icons, imagery and motion

Use the trusted `createIcon` registry in `assets/js/ui-icons.js` for new Lucide-style outline icons. It creates a current-colour SVG from fixed local paths, with a 24px view box and 1.75px default stroke. `ev-icon--inline` gives 18px and `ev-icon--feature` gives 40px. Pair decorative icons with adjacent text, or supply a label for a meaningful standalone icon. The dashboard navigation wrapper retains its established dimensions and stroke. The Google mark belongs to authentication-component redesign.

Use realistic Indian residential and commercial photography with natural daylight, warm interiors, natural materials and greenery. Avoid strong filters and generic luxury imagery. Preferred aspects are 16:9 or wider for the homepage hero, 4:3 for standard property cards, 4:3 or square for compact previews, 4:5 for category cards, 3:2 or 4:5 for editorial imagery, 1:1 for agents and portrait or adaptive full height for auth. Apply `ev-image-cover` or `ev-image-contain` in a sized image wrapper. Existing photos, placeholders, Cloudinary and brand assets remain in use.

Use 150ms for button/icon feedback and colour, 240ms for cards and menus, 280ms for dialogs, 300ms for sidebar and mobile-menu entry, 420ms for section reveal, 700ms for hero entry and 80ms for stagger. The opt-in `ev-motion-fade/rise/scale/slide` classes use these duration modifiers. `ev-hover-elevate` and `ev-press` provide subtle feedback. Loading uses one shared `ev-shimmer` keyframe across public, inquiry, chat and management skeletons. The IntersectionObserver adds a reveal class to already-visible content. Reduced-motion mode disables foundation entrances, movement feedback and shimmer. Use restrained motion in authenticated views.

### Review and subsequent adoption

Run `node frontend/dev-server.mjs` from the repository root and open [the local showcase](http://localhost:5500/dev/design-foundation.html). The showcase serves its assets locally, applies a strict development CSP and needs no backend. Maven copies only allowlisted production paths from `frontend/`. The showcase lives outside that allowlist in `frontend/dev/`.

Remaining global component adoption, workspace shells, pagination, dialogs, map style consolidation, property cards, tables, messaging, gallery and the 41 page compositions remain in the subsequent redesign phases. Keep product behavior and security contracts during adoption. Follow the [roadmap and owner review gates](V3_ROADMAP_AND_SCOPE.md#7-progress).

### B.1 public navigation and footer

The seven public pages use the full navigation and horizontal footer. Login, registration, activation, account email and the branded error page use a reduced navigation link set and a compact footer. Workspaces and Favorites are outside the public chrome and ship without a public footer.

The page HTML ships with static links and the finalized wordmark. `frontend/dev/sync-public-chrome.mjs` owns the shared header/footer markup. Run `node frontend/dev/sync-public-chrome.mjs` from the repository root after editing either variant. This is an authoring command for checked-in HTML. The app serves the checked-in HTML directly and the node:test suite checks that copies match. Mobile visitors without scripting can use the fragment-based Menu and Close menu links. Footer links are available in the initial HTML.

`auth/site-navigation.js` selects the public enhancement for `[data-public-header]` and selects the shared workspace renderer for authenticated workspace entry points. `auth/public-navigation.js` uses the existing auth subscriber, `[data-auth-nav]`, logout hooks and role routes. Guests see Log in and Register. Buyers receive Favorites and authenticated roles receive Notifications with the unread count. The shared notification indicator uses the existing passive count request, reconciliation and visibility refresh on public pages. The workspace retains its STOMP behavior. The account disclosure shows identity, Dashboard, Profile, relevant role shortcuts, Notifications and Log out. The administrator Account management link appears only after the same server-authorized read used to check owner access in the workspace. Session state and requests use the existing auth and CSRF services.

The token-driven `public-chrome.css` loads on the 12 affected pages. Desktop uses one row inside a 1440px max container, with a sticky 80px default and an effective 68px visible height on scroll. The homepage initial bar blends into the existing linen hero. The solid scrolled state uses the same reserved header space. Image-overlay integration can be revisited with the homepage composition. Below 992px the 64px header opens a full-width panel with public and role-specific links. Keyboard Escape, focus exit and outside click dismiss disclosures. The breakpoint resets mobile state and the expanded mobile panel presents account links directly. Reduced motion suppresses animations. All 12 pages start with a skip link to their main content.

The full Deep Forest footer has one horizontal row of brand, Explore, Company and Account content plus a slim copyright and back-to-top row. The public footer measured 169px at 1440px and 1920px with default text. The compact authentication and error footer measured 72px at desktop widths. Links wrap into two columns on narrow screens and the rows can grow under text resizing. See the local `docs/validation/v3-redesign-b-1-report.md` for verification and responsive measurements. The owner approved and closed B.1 before assigning B.2–B.5. The current public footer is preserved for that assignment. Its visual refinement is assigned to the public website redesign.

### B.2–B.5 workspace and global components

The 29 authenticated entry points, including Favorites and standalone messaging, share the `mgmt-shell` layout, `workspace.css` and `dashboard/workspace-navigation.js`. The existing guards and `management/management-shell.js` mount the rail only for a permitted identity, preserve the administrator owner capability check and mark the active route. The 248px Deep Forest rail and 68px topbar sit alongside fluid workspace content at 992px and above. Below that breakpoint the rail becomes an inert-when-closed drawer. Escape, outside click and breakpoint changes dismiss it. The topbar supplies page context, one live unread count through the existing notification hub, and a native account disclosure with the existing logout and CSRF flow. The public navbar is absent from workspace chrome.

The existing `EVPropertyCard` entry points share a 4:3 media frame, photograph or approved placeholder, price and purpose, linked title, optional location and supported facts, and an adaptive action row. The registry supplies outline icons. Independently focusable Favorite, Compare and Agent profile controls sit above the stretched title link. Comparison and agent listing views use the existing Favorites bridge and batched status read. Comparison eligibility and storage, favorite restrictions and request semantics, and unavailable listing behavior keep their existing contracts.

`components.css` owns the search-input treatment, numbered and sequential pagination treatments, native dialog surface, action disclosures, semantic feedback, toast and skeleton presentation. `property-management.css` owns the scroll-contained management table and compatible record view. Caption and header semantics, pagination parameters, form values, validation and destructive confirmation steps stay with their callers. Dashboards share the skeleton and status presentation for pending sessions, fetch failures, permission messages and empty results. The account drawer, native confirmations and feedback respect reduced motion. Use the existing text-based messages and service methods when adopting the shared patterns in later phases.

Individual page compositions, gallery and map layout, detailed data density and public footer visual refinement remain assigned to their corresponding page redesigns. See `docs/validation/v3-redesign-b-2-to-b-5-report.md` for responsive and interaction verification. The owner subsequently approved consolidated Section B when assigning C.1.

### C.1 homepage and contextual property collections

The owner directed a full-width architectural carousel under the existing public header, a separate discovery form beside the latest listings, and eligible recommendations and history ahead of editorial content. Four static scene definitions link to the catalogue or existing apartment, independent house and office space subtype searches. The first scene renders in HTML. The remaining images load on selection and crossfade after decoding. The page uses local WebP assets and portrait candidates. The public header retains its existing scroll threshold and dimensions, with light controls over photography and a translucent linen surface on scroll.

The homepage requests ten newest published summaries on page zero. Shared compact cards retain the primary photograph, optional facts, linked title, favorite state and comparison control. The property type overlays the image. Agent profiles remain available through property details. For the homepage, a recommendation requires a real history or eligible favorite signal. Related ranking, fallback for established signals, history storage and stale-entry handling remain in their existing services.

To adopt a contextual collection, load `property-carousel.js` once, place a `[data-property-track].property-track` element inside a section with an h2, and render one shared card wrapper per result. The module labels the native scrolling region, adds directional buttons, and observes track size, scroll position and child replacement. The owner accepted the C.1 design and directed stepped automatic motion for contextual collections. The default advances one card plus its gap every 3.5 seconds with an 800ms eased movement and a smooth return to the start. A single set of interactive cards preserves identity and selection. Hover, focus, manual input, visibility, reduced motion and collection state govern scheduling. Pause/resume remains keyboard accessible while visually hidden until focused; previous/next controls remain visible. Explicit callers can configure mountPropertyCarousel(track, { autoplay, interval }) and call its returned disposer when removing the component. The homepage hero retains its separate seven-second cadence and integrates a keyboard-focusable Pause control into its progress indicators. Ordinary pointer presence does not pause the hero; focus, explicit pause, document visibility, intersection and reduced motion govern scheduling. Manual arrows restart a full interval. The calling page owns fetching, status, retry, eligibility and removal. Empty conditional sections use the HTML hidden attribute. Related and public agent collections adopt the carousel in their own phases. The main catalogue retains grid, filters, map and pagination. C.8 owns the later footer treatment.

The owner formally approved and closed C.1 when assigning C.2. The homepage references supplied by the owner informed composition. Production images comprise existing repository photographs, local responsive crops and one generated sandstone office courtyard. The consolidated C.1 correction removes an erroneous whole-hero hover pause and visually hides, but retains keyboard access to, the pause control. A 35-second real-browser recording with the pointer resting over the hero shows the four-scene cycle continuing. See the ignored `docs/validation/v3-redesign-c-correction/report.md` for this correction evidence.

The owner formally approved and closed C.1 when assigning C.2. The Properties page decision and C.2 refinement status follow.

### C.2 Properties page

The owner assigned C.2 and formally closed C.1. The Properties page retains the shared public header and footer, with a compact editorial introduction, prominent keyword/purpose/budget search, existing advanced filters and a results/sort toolbar. Existing filters, IDs, URL serialization, API requests, pagination, active chips, favorites, comparison, loading, empty and failure states remain in their controller. The main catalogue is a responsive static grid using shared C.1 cards and motion. C.2-R1 uses a page-specific CSS Grid to align five search controls in one desktop row and group them at intermediate/mobile sizes. C.2-R2 uses an inline-size container query for two map-mode card columns up to 330px wide, switches to one column when the list panel is narrower than 680px, balances the wide desktop split at approximately 54/46, and makes the map column sticky below the shared navbar. The map remains stacked above listings below 1200px. The consolidated correction also makes map mode a grid at its base rule, preventing Bootstrap catalogue columns from falling back to three cramped cards when the list panel is 646px at a 1280px viewport. The main catalogue remains static. Page-scoped Bootstrap row gutters prevent overflow at 320px and 200% text. C.2 was formally approved and closed by the owner when assigning C.3 on 14 December 2026. During the later correction, the initially selected `estatevista` database was confirmed empty and carried a V17 checksum mismatch; read-only discovery identified the already-seeded `estatevista_demo`, whose V1–V28 history validates against the checkout. The packaged application now serves actual published results from that existing demo database without reseeding or altering it. OpenFreeMap tiles and Cloudinary image delivery remain inaccessible to this environment. Owner visual feedback for About was provided under C.6-C.7; C.8 retains the footer redesign. The full correction record is in ignored `docs/validation/v3-redesign-c-correction/report.md`.

## 6. Decision control
- Approved decisions may be reconsidered only with evidence of a material technical conflict, documented impact, and owner approval.


### C.3 Property details page

The owner authorized C.3 and formally approved and closed C.2 on 14 December 2026. The owner reviewed C.3 and formally approved and closed it on 14 December 2026. This consolidated correction improves the bounded architectural gallery, separates five or fewer quick facts from category-specific full specifications, groups agent profile/inquiry/visit/report/messaging actions in one contact panel, and presents sharing in a keyboard-operable disclosure. It retains the existing property, media, favorites, comparison, chat, inquiry, visit/report, sharing, MapLibre, EMI and related-property contracts. The actual packaged app was verified against `estatevista_demo` (published residential sale/rent and commercial sale/rent records, property images and V1–V28 Flyway validation); no database writes or reseeding were performed. The final frontend suite and packaged asset hashes are recorded in ignored `docs/validation/v3-redesign-c-correction/report.md`. Desktop gallery height measures 560px at 1440px and 1920px, with support images aligned to the lead image; mobile and narrow layouts are recorded there. Cloudinary and OpenFreeMap requests are blocked by the environment, so fallback image and map-unavailable presentation were verified instead of live external media. C.3 is formally approved and closed. About visual review was completed under C.6-C.7; C.8 retains the footer.

### C.4 Property comparison page

C.4 was assigned together with C.5 after the owner approved and closed C.3 on 14 December 2026. The comparison page now presents the existing three-property shortlist in a semantic comparison matrix with aligned attributes, bounded 16:10 property photography, category-specific facts, accessible actions and restrained difference emphasis. A targeted visual refinement removed the enclosing table card, filled label cells and beige heading bands, tightened the property actions, and made the main document scroll naturally while retaining horizontal scrolling only when needed. Horizontal guidance now appears only when measured overflow exists. Existing compatibility, maximum selection, local persistence, cross-page updates, stale cleanup and favorites behavior remain in their established services. Live properties from `estatevista_demo` covered sale/rental and residential/commercial scenarios; failure and missing-value scenarios are browser fixtures. The owner formally approved and closed C.4 on 14 December 2026 after reviewing the implementation and its targeted refinement.

### C.5 Public agent profile page

C.5 uses the public agent API fields in a compact portrait-led identity, biography, professional details and existing public contact links. Missing optional fields are omitted and an unavailable portrait falls back to a name monogram. The published-property page remains paginated; its existing shared property-card renderer is mounted in the shared C.1 carousel with its current interaction, pause, reduced-motion and cleanup architecture. A shared fixed comparison tray replaces the former inline feedback strip on the homepage, Properties, Favorites, Property Details and agent profile consumers; it displays selection count, Compare and Clear controls, and uses a separate timed live status for success and error feedback. The comparison page itself has no redundant tray. Selection state still comes from the existing local comparison store and cross-tab storage event. The verified demo agent has 35 published properties; the live profile contains a biography and agency, while portrait and public contact fields are absent. The latest full frontend suite passed 135/135 and offline packaging succeeded with tests skipped. C.4/C.5 browser measurements, screenshots, fixtures and packaged-resource hashes are in the ignored `docs/validation/v3-redesign-c-4-to-c-5-refinement/` report. The owner formally approved and closed C.4 and C.5 on 14 December 2026 when assigning consolidated C.6-C.7.

### C.6 About and C.7 Contact pages

The owner supplied visual feedback for C.6-C.7 and formally closed C.4 and C.5 on 14 December 2026. The refinement replaces About's panoramic hero with a compact typographic introduction; retains the asymmetric story with premium photo motion; compacts the three-principle forest manifesto; and gives the Discover/Evaluate/Connect journey a coherent heading, scroll-linked image/count/caption/progress and mobile chapter photos. The redundant architectural interlude and oversized closing CTA were removed. In their place are a clearly disclosed illustrative people collage, and a mirrored four-chapter scroll narrative for platform capabilities with direct keyboard/mouse selection and a compact action strip. Contact retains its opening form and contract, uses a landscape image sized to the form, presents four existing pathways in an open two-by-two grid, refines native FAQ disclosures and removes the closing image/CTA. Local architectural assets and existing Verdant Atelier typography/tokens remain in use; repeated About imagery was reduced. Shared navigation/footer markup and the C.8 footer were left untouched.

The About observer activates chapters in both scroll directions without intercepting scrolling; direct feature selection shares active state with the observer. Essential content remains visible without JavaScript, reduced motion removes transitions and sticky image positioning, and mobile layouts associate each chapter with its image. Focused page contracts were updated, and the final frontend regression suite passes 137/137. Packaged Chromium verification covered 320, 390, 768, 1024, 1440, 1920px and 844×390 landscape; image resources loaded, content stayed within the scrollable client width, the public navbar remained at viewport top, and forward/reverse chapter changes, keyboard selection, FAQ expansion and reduced motion worked. At 390px, a root-font-size 200% enlargement surrogate reflowed About and Contact without horizontal overflow; it is documented as an emulation rather than native browser zoom. Contact success and 503 failure were browser fixtures that mocked only the `/api/v1/contact` POST; success cleared the form, failure retained its input. No real email was submitted. The guest auth bootstrap returned expected 401 responses; no script exceptions, failed local assets or CSP violations were observed.

Offline Maven packaging succeeded with tests skipped. The 76,635,291-byte JAR contains 185 static resources; SHA-256 checks for the two page HTML files, both page stylesheets and three relevant controllers match the checkout, and frontend tests are excluded. The packaged Spring Boot application started on port 8080, health returned `UP`, and Flyway validated V1-V28 against the existing `estatevista_demo` database without reseeding. The pages and assets returned HTTP 200 on the same origin. Browser form submissions remained mocked, so live Contact backend acceptance and email-provider delivery were not tested. No backend regression rerun was needed because backend source was unchanged. Screenshots, recordings, measurements, package logs/hashes and the consolidated report are in ignored `docs/validation/v3-redesign-c-6-to-c-7-refinement/`; first-pass C.6-C.7 evidence remains in `docs/validation/v3-redesign-c-6-to-c-7/`. The owner formally approved and closed C.6-C.7 on 14 December 2026 while authorizing C.8.

### C.8 Public footer redesign

C.8 carries the approved Verdant Atelier system into a shared, brand-led public footer. A compact introductory/navigation row leads into an oversized horizontal EstateVista signature and a minimal copyright/back-to-top row. The alternate light-on-forest SVG preserves the approved wordmark geometry and uses Linen for Estate and Muted Bronze `#C4AB7C` for Vista; the latter measures 5.567:1 against Deep Forest. Guest and authenticated account links continue to use the existing public navigation renderer; full and compact footer variants remain distinct. Footer reveal is progressive and observer-driven: essential content stays visible without JavaScript and with reduced motion. Back-to-top respects reduced motion, preserves its fragment fallback and returns keyboard focus to the public brand. The compact authentication and branded-error variant uses the original Forest/Bronze wordmark on Alabaster Linen with a hairline, centered copyright and responsive links; its desktop height is 73px.

The owner formally approved and closed C.6-C.7 on 14 December 2026 at C.8 assignment. The owner reviewed the public footer composition and requested two final visual corrections: restore bronze Vista and lighten the compact authentication/error footer. Those corrections preserve the public footer composition and motion, and apply compact markup through the shared synchronization helper. Focused browser verification covers 1440px, 390px and 320px, link hover/focus, original logo asset use and responsive overflow. The full frontend regression passed 142/142. The current JAR packages 187 frontend resources; source/package hashes match all eight changed or relevant assets. The packaged application runs on the existing demo database with Flyway V1-V28 validated. Backend provider, native browser zoom and external CDN/map availability remain verification obligations where the environment restricts them. The owner formally approved and closed C.8 and Section C on 15 December 2026 at the Section D assignment; the final committed Section C checkpoint is `c8dac27c4a97f7bef3785f9f34f1255cd7a75364`. This refinement did not repeat consolidated Section C verification. The exact C.4-C.5 inventory discrepancy is reconciled in the C.8 execution report. Local-only screenshots, browser evidence and report are in ignored `docs/validation/v3-c-8-refinement/` and `docs/validation/v3-redesign-c-8/`.

### D.1-D.4 Authentication and account access redesign

Section D began from the formally closed Section C checkpoint `c8dac27c4a97f7bef3785f9f34f1255cd7a75364` on `v3-stage-6-8-frontend-redesign`; the starting tree was clean except for the pre-existing untracked `debug.log`. Login, registration, recovery requests and account activation now share the page-specific `auth.css` composition: the approved compact navigation/footer remain in place, forms occupy a focused left region, and the existing local `studio-court.webp` image forms a decorative architectural panel at desktop widths. Tablet layouts place a secondary wide image after the form; mobile is form-first with the image hidden. Login and Register use the same Cormorant Garamond, Crimson Pro and Manrope foundation, controls, cards, notices and responsive behavior. No new image was introduced. The finalized compact footer is preserved; an auth-scoped narrow-screen wrapping rule prevents its links breaking mid-word under enlarged text.

The account routes and behavior controllers remain separate. Login keeps email/password validation, CSRF/session initialization, rate-limit and safe `next` handling, Google status gating and `/oauth2/authorization/google`; the provider mark is a same-origin local SVG. Registration keeps buyer-only validation, allowed-account handling and post-registration activation guidance. `account-email.html` retains the generic recovery response and its `mode=activation` buyer-email resend. `activate.html` continues to support buyer activation, agent/admin invitation setup, recovery/password establishment and managed-account token setup, with URL fragments removed from browser history and tokens kept in memory. API endpoints, token and expiry rules, server authorization, CSRF, sessions, OAuth and Brevo were not changed.

Warm Sand is already consistently `#F0EAE0` in the theme (`--ev-sand-100`) and this record; no token or visual change was needed. The complete frontend regression passes 149/149. Browser fixture verification covers 320, 390, 768, 991, 992, 1024, 1440 and 1920 CSS pixel viewports plus short landscape; it also covers form validation, Google mark/route, password visibility, login rejection/rate limit, safe same-origin redirect, recovery and resend responses, activation/invitation/recovery success and invalid token, keyboard focus, reduced motion and 200% text-size emulation. API responses were local fixtures; no credentials, real emails, OAuth provider calls or real account mutation were used. Production packaging evidence, final screenshot inventory and detailed limitations are in ignored `docs/validation/v3-redesign-d/report.md`. The owner formally approved and closed Section D when assigning E.1-E.5 on 16 December 2026. Stages 9 and 10 have not started.

### E.1-E.5 Buyer Workspace redesign

The owner formally approved and closed Section D when assigning E.1-E.5. This assignment redesigns the Buyer overview, saved properties, inquiries, visits and reports within the existing role-aware workspace. The shared shell applies a light Buyer rail, preserved EstateVista branding, clear active navigation, and a restrained warm page surface only when the authenticated Buyer shell is active; its lifecycle restores any prior role marker on disposal. The Buyer overview uses the existing dashboard, favorite, inquiry and visit endpoints and their actual count semantics. Saved-property cards continue using the shared approved property-card renderer. Inquiry history retains its Buyer service, filters, pagination and detail/contact actions. Visit and report history retain the existing workflow APIs, eligibility, actions and error states, with clearer schedule/status presentation. Agent and administrator styling and routes are unchanged. E.1-E.5 await owner visual/functional review; E.6-E.7, agent/admin workspace redesigns and later stages have not started.

The full frontend regression passed 152/152, including three Buyer-specific checks. Isolated Chromium fixtures exercised Buyer overview, Favorites, Inquiries, Visits and Reports; screenshots and viewport measurements cover 320, 390, 768, 992, 1440 and 1920 CSS pixels plus 200% root-font enlargement emulation at 390px. No horizontal overflow, console exceptions, failed local assets, API mutations or fixture CSP violations were observed. The fixtures used generated values and did not access the database. Live Spring Boot data was not used for these visual screenshots; backend regression and database state were not modified. The execution report and evidence are local in ignored `docs/validation/v3-redesign-e-i/`.

### E.6-E.7 Buyer messaging redesign

The owner approved and closed E.1-E.5 when assigning E-II. The confirmed E-I checkpoint is `4be9ba4864adfd459b2d6a0c29a8c3cbd7e4463a`. Buyer conversations now use a compact conversation collection and, on desktop, an integrated 265-300px conversation rail beside the active thread; narrower layouts use the existing collection route and visible back link. Existing APIs, route IDs, property privacy, read-state behavior, cursor history, scroll preservation, retry/idempotency, session guards and three user-scoped STOMP subscriptions are retained. Conversation responses expose property title/status, IDs, unread count and timestamps, but do not expose participant display names or listing image/price/location; the design uses no invented values or extra data requests. The full frontend suite passed 154/154. Controlled browser fixtures verified empty/loading/error/session states, responsive reflow, send acknowledgment/failure and explicit retry, duplicate event reconciliation, old-page scroll preservation, reduced motion and Agent route scope. No live backend messaging, cross-role delivery or database access was used. Screenshots and interaction JSON are under ignored `docs/validation/v3-redesign-e-ii/`. The owner formally approved and closed Section E when assigning Section F on 17 December 2026.

### Section F Agent Workspace redesign

Section F starts at `fb082397d59a4b1caf6dd675114be7bfc8a86c13` on `v3-stage-6-8-frontend-redesign`; the pre-existing untracked `debug.log` was preserved. F.1-F.9 refine all nine existing Agent workspace routes. The existing authenticated shell, assigned-property and inquiry contracts, property forms and map picker, image controls, visit transitions, public professional profile, and chat lifecycle remain authoritative. Agent pages adopt a light linen/white workspace shell aligned with the approved Buyer treatment; role-specific content and existing permissions remain intact. Existing Buyer inquiry and visit components are reused, with visit cards given a workspace presentation hook. The professional-profile editor groups its existing biography/experience, practice and business-contact fields while retaining the same PUT payload. Agent conversations adopt the E-II list/thread layout through shared role-scoped messaging selectors; Buyer wrapper classes and the previous auto-resizing behavior remain supported. No Administrator styling, backend, API, database, security, map-provider or dependency behavior changes are in scope.

The focused Agent My Properties refinement starts at `6fac66aca03206851bb0bcbb7a1f41a88292fc57`. It uses five columns, moves category/subtype/area into secondary property metadata, retains the exact title access and image fallback, and replaces persistent multi-button action rows with Edit plus a keyboard-operated body-portal menu. Menu status choices continue to derive from the existing transition matrix and role. The reusable `property-table.js` actions presentation is available for Section G adoption; Administrator markup and rendering remain on the existing presentation. Browser fixture review found the workspace header and content meet at the same 68px boundary without overlap. Frontend regression passed 162/162; fixture-only responsive and interaction evidence is in ignored `docs/validation/v3-redesign-f-property-table/`. Section F remains pending owner review and the existing Stage 9-10 integration obligations remain open.

The Agent overview uses existing assigned property and inquiry counts plus the visit collection's `meta.totalElements`; no revenue, sales or commission statistics are inferred. No unsupported Agent properties, identity values or conversation participant details are added. Focused tests verify all nine role-guarded routes, shared styling isolation, the existing profile fields, dashboard count source and unchanged API/message controls. Full frontend regression and isolated browser verification, responsive screenshot evidence, accessible interaction observations and all live integration limitations are recorded in ignored `docs/validation/v3-redesign-f-report.md` and `docs/validation/v3-redesign-f/`. This implementation is ready for owner visual and functional review; it is not formally approved or closed. Section G and Stages 9-10 remain not started. Deferred live backend/database, cross-role messaging/STOMP, persisted property/profile/image writes, Cloudinary, OpenFreeMap, packaging and hosted/cross-browser verification remain recorded for later integration verification.
