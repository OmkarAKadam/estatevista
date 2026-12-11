# EstateVista V3 Stage 4.1 → Stage 4.2 implementation handoff

**Scope boundary:** Stage 4.1 implements backend coordinate persistence, API
contracts, geographic filtering, seeder coordinates, security verification,
migration and evidence. Stage 4.2 implementation + local verification are
recorded in [V3_STAGE4_2_MAP_LOCATION.md](V3_STAGE4_2_MAP_LOCATION.md);
no Stage 5 feature is implemented. This document preserves what Stage 4.2
relied on; it does not claim formal owner approval.

## 1. Mapping-provider feasibility (verified 2026-12-10)

### Official sources read

- MapLibre GL JS documentation: <https://maplibre.org/maplibre-gl-js/docs/>
- OpenFreeMap home: <https://openfreemap.org/>
- OpenFreeMap quick start: <https://openfreemap.org/quick_start/>
- OpenFreeMap terms: <https://openfreemap.org/tos/> (last updated 2026-11-24)
- OpenFreeMap source/licensing references linked from official pages.

### Findings

- **MapLibre GL JS** is an open-source TypeScript WebGL map renderer. Current
  official docs describe **v6.21.0**, published **ESM** distribution
  (`maplibre-gl.mjs`, `maplibre-gl-worker.mjs`, `maplibre-gl-shared.mjs`,
  `maplibre-gl.css`); npm package name `maplibre-gl`; package version
  **6.21.0**; package license **BSD-3-Clause**. Rendering requires a browser
  with **WebGL**, normal DOM/CSS, and JavaScript modules + web workers; modern
  browsers are required. No API key or registration is needed for MapLibre
  itself. **HTTPS** is required in secure contexts for page delivery; browser
  geolocation is optional, permission-gated, HTTPS-only, and unrelated to
  rendering. Single-origin serving is supported. Failed style/tile/sprite/glyph
  requests degrade map content; `error` events must be handled; no provider
  uptime guarantee exists. Trusted Types, if enabled, needs explicit policy;
  EstateVista currently does not enable it. Right-to-left text plugins are not
  needed for the approved base map.
- **Recommendation:** in Stage 4.2, vendor the official pinned
  **`maplibre-gl@6.21.0`** release artifacts into `frontend/vendor/maplibre-gl/`
  (or install exactly `"maplibre-gl": "6.21.0"` if the project adopts a build
  step), serve JS/CSS/worker assets **same-origin**, call `setWorkerUrl(...)`
  to a same-origin worker URL, and do **not** use CDN, `@^`, `@~`, or unpinned
  `latest`. Keep version + license + attribution. With no build step, vendor
  `dist/maplibre-gl.mjs`, `dist/maplibre-gl-worker.mjs`,
  `dist/maplibre-gl-shared.mjs`, `dist/maplibre-gl.css`; copy required worker
  shared artifacts rather than relying on third-party URLs. No separate renderer
  or framework is needed.
- **OpenFreeMap public instance** has **no registration, no API keys, no
  cookies, no account**, no per-request/map-view limits, no paid service, and
  commercial use allowed. Public availability/change/discontinuation has **no
  SLA/contractual uptime**. Terms prohibit disruptive use, illegal activity,
  intellectual-property violations, scraping/offline bulk harvesting; normal
  interactive map rendering is the intended permitted use. Browser map traffic
  is served through OpenFreeMap/Cloudflare CDN infrastructure; requests and
  privacy are governed by OpenFreeMap privacy/terms; provider-side failures,
  latency, style/tile/glyph/sprite changes, service discontinuation, CORS or
  network blockage, WebGL unsupported/failed initialization, blocked worker,
  missing sprite/fonts/tiles, and offline use are possible.
- **Verified styles:** `https://tiles.openfreemap.org/styles/liberty` (chosen
  style), plus available `bright`, `positron`, `dark`, `fiord`. Choose
  **`https://tiles.openfreemap.org/styles/liberty`**.
- **Required attribution** (MapLibre normally adds it automatically; do not
  disable/replace it):

  > OpenFreeMap © OpenMapTiles Data from OpenStreetMap
  >
  > Links: <https://openfreemap.org>, <https://www.openmaptiles.org/>,
  > <https://www.openstreetmap.org/copyright>

  Exact provider-supplied attribution HTML (already sanitized by MapLibre):

  ```html
  <a href="https://openfreemap.org" target="_blank">OpenFreeMap</a>
  <a href="https://www.openmaptiles.org/" target="_blank">&copy; OpenMapTiles</a>
  Data from <a href="https://www.openstreetmap.org/copyright" target="_blank">OpenStreetMap</a>
  ```

  Printed/video output, if ever used, needs equivalent attribution. **OpenFreeMap
  MIT** applies to its software; **map data is OpenStreetMap** under
  **OpenStreetMap Foundation ODbL**, style components included projects listed
  in OpenFreeMap `LICENSE.md`; attribution must identify OpenStreetMap /
  contributors and link `https://www.openstreetmap.org/copyright`, which also
  names ODbL; provider-supplied OpenFreeMap attribution satisfies its published
  rendering attribution requirement; do not remove attribution. OSM license
  reference: <https://opendatacommons.org/licenses/odbl/1-0/>.
- **Licensing:** MapLibre BSD-3-Clause; OpenFreeMap project MIT + OpenStreetMap
  derived data; no proprietary Google/Mapbox/paid tiles. No new credentials.

### Lightweight real connectivity checks actually performed

No load testing. Single lightweight requests, all returned **HTTP 200** on
2026-12-10 unless noted:

1. `https://tiles.openfreemap.org/styles/liberty` — style JSON.
2. Style `openmaptiles` TileJSON `https://tiles.openfreemap.org/planet`;
   representative vector tile `.../planet/20261122_124456_pt/12/2877/1826.pbf`
   — `application/vnd.mapbox-vector-tile`, non-empty (generated tile URL read
   from current TileJSON, not assumed permanently).
3. Vector Natural Earth tile and raster tile listed by style; sprite `.png`
   `.json`; sprite PNG; Noto Sans glyph `0-255.pbf`; representative Noto Sans
   Italic/Bold/Regular fonts listed in style.
4. Checks `bright`, `positron`, `dark`, `fiord`, `liberty`; all returned 200.
   `3d` was checked and returned 404; **do not use `3d`.**
5. With request `Origin: http://localhost:5500`, style, sprite and glyph
   responses returned `Access-Control-Allow-Origin: *`; no credentials are
   needed. CSP still independently restricts which origins a page may contact.
6. Official docs pages above; package registry `npm view maplibre-gl version`
   = `6.21.0`, license `BSD-3-Clause`; official `npm pack
   maplibre-gl@6.21.0` artifact inspection. No provider load testing.

An initially incorrect `Open Sans Regular` glyph probe returned 404; actual
fontstacks in Liberty are **Noto Sans Regular / Bold / Italic**; corrected probe
passed. This does not affect required provider availability.

## 2. Required Stage 4.2 security-policy configuration (do not weaken Stage 3)

Current CSP (`SecurityConfig`) is:

```text
default-src 'self'; base-uri 'self'; object-src 'none';
img-src 'self' https://res.cloudinary.com;
frame-ancestors 'none'; form-action 'self'
```

No `connect-src`, `style-src`, `script-src`, `worker-src`, `font-src`, `media-src`
or `child-src` fallback expansion happens automatically. Current `img-src` would
not permit OpenFreeMap images; current `default-src 'self'` would block external
tiles, glyphs, sprites, workers/blobs unless explicitly allowed. **Stage 4.1
does not change CSP.** Stage 4.2 must make minimal verified additions, keeping
all existing directives and Cloudinary:

```text
script-src  'self'                                  # if currently unset, set explicitly, not add remote JS
style-src   'self' 'unsafe-inline'?                 # NOT requested; prefer shipped CSS; MapLibre may inject runtime styles
worker-src  'self' blob:                            # MapLibre requires worker-src 'self'; blob: may be required
child-src   'self' blob:                            # legacy fallback only if tested needed
img-src     'self' data: blob: https://res.cloudinary.com https://tiles.openfreemap.org
connect-src 'self' https://tiles.openfreemap.org    # styles/tiles/glyphs/sprites/TileJSON + API
font-src    'self' data:                            # only if tested MapLibre/OpenFreeMap assets require it
```

- Required MapLibre CSP baseline is **`worker-src 'self'`, `img-src data:
  blob: 'self'`**; add same-origin worker URL to avoid `worker-src blob:`.
  Worker + main thread need `connect-src` for tiles. Because all MapLibre assets
  are vendored same-origin, no remote script CDN is required. External
  OpenFreeMap resources need **`img-src https://tiles.openfreemap.org`** and
  **`connect-src https://tiles.openfreemap.org`**, plus `img-src data: blob:`
  for generated canvas/blobs; `worker-src 'self' blob:` only as tested. Verify
  actual required origins from the returned style rather than granting
  wildcards. `style-src` may require narrowly tested MapLibre runtime inline
  styles; **no unsafe script** is needed. `object-src` remains `'none'`;
  `frame-ancestors` remains `'none'`. `Referrer-Policy: no-referrer` remains;
  Origin/CSRF rules remain. Single-origin app/API assets need `connect-src
  'self'`; Cloudinary property images need no broader image source. **CORS** for
  OpenFreeMap is provider-managed; MapLibre requests tiles/JSON without app
  credentials; do not send cookies/auth tokens to provider. Same-origin worker
  avoids cross-origin worker restrictions. CSP `data:`/`blob:` image additions
  are not automatically granted now.
- **HTTPS:** production/public map pages must be served over HTTPS; localhost
  secure-context testing is permitted. HTTPS does not replace CSP/CORS checks.
- **Browser geolocation:** rendering a map and searching property coordinates do
  not require geolocation permission. If Stage 4.2 adds “use my location”, it
  must **not auto-request**; only invoke `navigator.geolocation` after explicit
  user interaction; check `window.isSecureContext`, `navigator.geolocation`
  availability, browser permission state where available, and ask browser
  permission only then. Handle `PERMISSION_DENIED`, `POSITION_UNAVAILABLE`,
  `TIMEOUT`, unsupported browser, insecure origin, no location result,
  user cancellation and provider-independent map rendering; timeout + maximum
  age policy explicit. **No persistent user-location tracking**; keep browser
  location in memory, do not send it to backend property search unless user
  explicitly requests a viewport/location query, do not log it. Browser
  geolocation is never property coordinate source-of-truth. Current
  `Permissions-Policy: geolocation=()` **disables browser geolocation**; Stage
  4.2 must change it, if approved for that feature, to `geolocation=(self)`
  (or narrowly permitted equivalent), not `geolocation=*`; retain
  `camera=(), microphone=()`. Stage 4.1 does not change Permissions-Policy.
  Existing Stage 3 `Permissions-Policy` checks would need conscious contract
  update in Stage 4.2; no security weakening merely to render maps.

## 3. Exact property API contracts

Base path `/api/v1`. Standard success envelope for single resources
`{ "success": true, "message": ..., "data": ... }`; search response is
`{ "success": true, "data": [...], "meta": ... }`. Actual create response
message is `"Property created"`. Error envelope fields are `success=false`,
`error.code`, `error.message`, `error.details[]` (`field`, `message`), `path`,
`timestamp`. No private account information is added.

### Fields and nullability

- Existing location object: `addressLine`, `locality`, `city`, `state`,
  `country`, `postalCode`, **`latitude`, `longitude`**. `city`, `state`,
  `country` required nonblank; other address fields optional; **`latitude` /
  `longitude` JSON number or `null`, paired**, `latitude [-90,90]`,
  `longitude [-180,180]`, at most 7 fractional digits, no malformed/nonfinite/
  numeric-string/numeric overflow. Both absent or both `null` = no verified
  location; both valid numbers = paired location. No silent rounding.
- Response `location.latitude`, `location.longitude`: number when recorded,
  `null` when not. Property list responses also expose top-level **`latitude`**,
  **`longitude`**, number or `null`, appended for backward compatibility.
  Property detail uses nested `location`. No extra coordinates or user location
  are returned. Unlocated properties are valid.
- **Create:** `POST /api/v1/properties`, `ADMIN`, session + CSRF + valid Origin.
  Required existing fields: `title`, `description`, `categoryId`, `subtypeId`,
  `listingType` `SALE|RENT`, `primaryAgentId`, positive `price`, `currencyCode`,
  `location`, matching `residentialDetails` or `commercialDetails`, optional
  `areaValue` + `areaUnit`, optional `amenityIds`. Coordinates in `location`
  optional + paired. Creation starts `DRAFT`.
- **Update:** `PATCH /api/v1/properties/{propertyId}` (partial) and `PUT
  /api/v1/properties/{propertyId}` (full replacement), assigned `AGENT` or
  `ADMIN`, session + CSRF + valid Origin. No ownership/category/status/audit
  fields. `PATCH` omitted fields preserve; `PUT` existing replacement rules
  apply. **Coordinates:** omitted `latitude`/`longitude`, including omission of
  nested `location`, preserve stored pair; supply both to set/replace; supply
  both `null` to clear; one value/`null` rejected if resulting merged pair is
  incomplete; unrelated edits preserve. On `PUT`, omitted coordinates preserve
  (to avoid accidental location loss); explicit both `null` clears. A single
  member never erases the other. Invalid values reject rather than erase.
- Other existing reads `GET /api/v1/properties`, `GET
  /api/v1/properties/{propertyId}`, `GET /api/v1/agents/me/properties`, `GET
  /api/v1/admin/properties`, `PATCH /status`, `DELETE`, `PATCH
  /api/v1/admin/properties/{propertyId}/assignment` are unchanged; administrator
  / assigned-agent visibility remains. `recent`, `related`, `favorites` reuse
  `PropertySummaryResponse` and gain nullable `latitude`/`longitude`. Public
  reads only return `PUBLISHED`; `DRAFT`, `UNAVAILABLE`, `SOLD`, `RENTED`,
  `ARCHIVED` and unauthorized/missing property remain hidden. **No coordinates
  bypass lifecycle/authorization.**

### Request / response examples

```json
POST /api/v1/properties
{
  "title": "Satellite family home",
  "description": "...",
  "categoryId": "uuid", "subtypeId": "uuid", "listingType": "SALE",
  "primaryAgentId": "uuid", "price": 5000000, "currencyCode": "INR",
  "location": {
    "addressLine": "...", "locality": "Satellite", "city": "Ahmedabad",
    "state": "Gujarat", "country": "India", "postalCode": "380015",
    "latitude": 23.0275, "longitude": 72.51
  },
  "residentialDetails": {"bedrooms": 3, "bathrooms": 2}
}
```

```json
PATCH /api/v1/properties/uuid
{ "location": { "latitude": 23.0275, "longitude": 72.51 } }
```

```json
{ "location": { "latitude": null, "longitude": null } }
```
Clearing both. `{}` and `{ "location": {} }` preserve. `{ "latitude": ... }`
is not a top-level property field; coordinates are nested in `location`.

Response (abridged):

```json
{
  "id": "uuid", "title": "Satellite family home", "slug": "...",
  "category": "RESIDENTIAL", "subtype": "Apartment", "listingType": "SALE",
  "price": 5000000, "currencyCode": "INR", "city": "Ahmedabad",
  "locality": "Satellite", "latitude": 23.0275, "longitude": 72.51,
  "status": "DRAFT",
  "location": { "latitude": 23.0275, "longitude": 72.51, "city": "Ahmedabad" }
}
```

In actual property detail, `category`/`subtype` are names; `location` contains
all address fields; no `city` top-level property is added. Public list response
`city`, `locality`, `latitude`, `longitude`, `price`, `currencyCode`,
`listingType`, `category`, `subtype`, `title`, `id`, `slug`, `status`, etc. are
available as listed in [docs/API_SPECIFICATION.md §7.2](../API_SPECIFICATION.md#72-property-list-response).

## 4. Geographic discovery contract

**`GET /api/v1/properties`**, public + existing visibility/rate limits. Query
names: **`minLatitude`, `maxLatitude`, `minLongitude`, `maxLongitude`**.
Add any subset? No—supply **all four or none**. Values are finite in-range
decimals; complete inclusive bounding box; `minLatitude <= maxLatitude`;
`minLongitude <= maxLongitude`. `minLatitude=-90&maxLatitude=90&minLongitude=-180&maxLongitude=180`
is world viewport. Longitude bounds at ±180 are valid; latitude ±90 valid;
point/strip `min=max` valid. Blank, malformed, NaN, infinity, out-of-range,
partial, inverted, unsupported values return 400. Blank/malformed number syntax
= `BAD_REQUEST`; validation=`VALIDATION_ERROR`. `Content-Type` is not relevant
for GET. No query param named `bounds`, `south`, `west`, `north`, `east`,
`center`, `radius`, `proximity`, `near`, `distance`, or `userLocation`.

**Semantics:** `latitude BETWEEN minLatitude AND maxLatitude`, `longitude
BETWEEN minLongitude AND maxLongitude`, inclusive; `status=PUBLISHED`; both
coordinates non-null. Unlocated properties excluded only when a viewport is
supplied; ordinary queries (no four bounds) still include unlocated. No
antimeridian crossing: **reject `minLongitude > maxLongitude`**; caller splits
at 180/-180 into two viewport requests. No proximity ranking, radius, routing,
nearby amenities. No unrelated private filters.

**Compatibility:** viewport composes with `keyword`, `categoryId`, `subtypeId`,
`listingType`, `minPrice`, `maxPrice`, `city`, `locality`, `minBedrooms`,
`maxBedrooms`, `amenityIds`, `sort`, `page`, `size`. Existing semantics and
combinations preserved. `sort=newest|oldest|price_asc|price_desc`, default
`newest`, id tiebreaker; ordering independent of distance. `keyword` matches
title/description/city/locality (max 100); `city`/`locality` case-insensitive
exact locality; `amenityIds` max 20; all existing numeric checks apply.
Category IDs: `GET /api/v1/property-categories`, `GET
/api/v1/property-subtypes?categoryId=uuid`, `GET /api/v1/amenities`.

**Limits/truncation:** reuse pagination. `page=0`, `size=12`; `size` maximum
100; `size=1`, `page=n`; `page * size` offset bound; no unlimited response.
`meta={page,size,totalElements,totalPages,hasNext,hasPrevious}`. A map response
may show incomplete results: `hasNext`, `totalPages`, `totalElements`, `page`,
`size`; `hasNext=true` or `totalElements > (page + 1) * size` means incomplete;
display e.g. “showing first N matching properties”; fetch next page or narrow
viewport/filters. `hasNext=false` + `page=0` + `totalElements <= size` means
complete. Never silently claim all matching markers. No separate map endpoint
or truncated flag. Frontend can batch viewport queries only within documented
pagination; no proximity recommendations.

**Typical MapLibre query** reads `p.latitude`, `p.longitude`, `p.id`, `p.title`,
`p.price`, `p.currencyCode`, `p.listingType`, `p.category`, `p.subtype`,
`p.primaryImageUrl`, `p.locality`, `p.city`; `[longitude, latitude]` is
MapLibre `LngLat`, not `[latitude, longitude]`. Send `minLatitude`/`maxLatitude`
from viewport south/north and `minLongitude`/`maxLongitude` west/east after
checking no antimeridian crossing. Split wrapped viewports. No private property
or user location fields are needed.

## 5. Seed datasets available for Stage 4.2 testing

`seed-demo`: 40 (25 residential / 15 commercial; 35 published / 5 draft).
`seed-full`: 100 (65 / 35; 90 / 10). Details + disposable commands in
[docs/DATA_SEEDING_GUIDE.md](../DATA_SEEDING_GUIDE.md). All seeded properties have deterministic paired
locality-appropriate coordinates; published seeded properties support viewport
queries; drafts remain hidden. Existing curated Indian localities/cities incl.
Powai/Mumbai `[72.9060, 19.1176]`, Satellite/Ahmedabad `[72.5100, 23.0275]`,
Velachery/Chennai, Bengaluru, Pune, Hyderabad, Gurugram, Jaipur, Gandhinagar;
fictional, not verified real addresses. Same locality can contain multiple
markers at its anchor; no external geocoding. Reused existing rows are not
force-refreshed. Image mode/publication requirements are unchanged. No real
owner database seeding.

## 6. Unresolved implementation decisions / limitations

- No Stage 4.2 frontend choice between markers + paginated list vs clustering;
  clustering is not backend requirement. Antimeridian splitting, marker
  declustering, incomplete-result wording, basemap fallback UI, mobile UX and
  any `Permissions-Policy` change are Stage 4.2 decisions; CSP exact syntax
  must be tested minimally without weakening existing policy. The optional
  `style-src` `'unsafe-inline'?` above is **not approved**, not required output.
- Public provider availability/privacy/terms are external; no SLA; no paid
  fallback. Provider data can change; pinned renderer does not pin remote tile
  dataset snapshot. Self-hosting remains possible upstream but outside approved
  zero-recurring-cost Stage 4.1.
- No index was added; measured small-screen verification on this disposable
  dataset does not establish production scale. No PostGIS/radius/proximity.
- No forward/reverse geocoding/address autocomplete; property creators must
  supply verified paired coordinates. No verified coordinates invented for
  existing properties. V25 requires operator remediation if a half-set
  historical row exists; it stops rather than silently fixing data.
- Stage 4.2 must implement actual frontend; complete application Postman and
  production verification remain later obligations. Stage 4.1 Postman cases
  added; execution status is recorded in local `docs/validation/v3/stage-4`.
