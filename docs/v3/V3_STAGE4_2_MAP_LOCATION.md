# V3 Stage 4.2 — Map and Location Infrastructure

**Status:** Implemented and locally verified on `v3-stage-4-map-location`; **not formally owner-approved.**
**Scope:** Frontend mapping + explicit property-location selection on the approved Stage 4.1 coordinate contract. No Stage 5 feature, geocoding, reverse geocoding, address completion, nearby search, routing, user-location tracking, PostGIS, paid mapping provider, remote scripts, framework redesign, backend contract redesign, migration, or repository redesign.

## 1. Architecture

- **Renderer:** pinned `maplibre-gl@6.21.0`, BSD-3-Clause, published ESM. Same-origin vendoring; no `node_modules`, no build pipeline, no CDN. Entry `maplibregl.mjs` + `maplibregl.css`; worker `maplibregl-worker.mjs`; package artifacts and `LICENSE.txt` retained under `frontend/vendor/maplibre-gl/6.21.0/`.
- **Worker:** `setWorkerUrl("/vendor/maplibre-gl/6.21.0/maplibre-gl-worker.mjs")`, same origin. No remote worker or `blob:` worker permission. No service-worker tracking or map-data persistence.
- **Style/provider:** OpenFreeMap `https://tiles.openfreemap.org/styles/liberty`. Runtime resources are read from `https://tiles.openfreemap.org`; no API key, paid provider, credentials, query secrets, or custom tile server. Style source details are provider-owned; nothing hardcodes generated tile URLs.
- **Shared integration:** `frontend/assets/js/maps/property-map.js`. Pure coordinate/bounds helpers: `frontend/assets/js/maps/property-map-geo.js`. Controllers render markers, popups, attribution, viewport movement; lifecycle `destroy()`. MapLibre is loaded only on pages that include it; discovery map mode and location/detail maps create controllers only as needed. List view remains independently usable.
- **Discovery:** `frontend/properties.html`, `frontend/assets/js/properties.js`, `frontend/assets/js/public/property-public-api.js`, `frontend/assets/css/discovery.css`. Default **list**; **map** optional. Existing `GET /api/v1/properties`, filters, sort, validation, stale-request cancellation, `requestSequence`, server pagination remain server-side. Map mode page `0`, `size=100`, no clustering-away loss at source; `MAP_MAX=100`. `renderCount` + `mapResultNote` disclose `Showing the first N of M...`, missing coordinates, and `total > shownCount`. No uncontrolled `moveend` requests.
- **Viewport discovery:** explicit **Search this area** sends optional `minLatitude`, `maxLatitude`, `minLongitude`, `maxLongitude`; all four or none; finite/range/order validation; existing city/locality/category/subtype/listing/price/bedrooms/amenities/sort filters preserved. Bounds come from current rendered MapLibre `getBounds()`, rounded/clamped for transport; antimeridian/world cases follow backend validation rather than fabricated results. A user pan/zoom only updates pending bounds. Search resets page `0`. No auto-request on movement. No radius/PostGIS/nearby query.
- **Markers:** `groupByCoordinate`, key `roundedLatitude|roundedLongitude`, retain existing stored coordinates. Multiple properties at identical coordinates use one visual marker but a cluster popup lists individual properties; single markers link to `property-details.html?id=<id>`. Popup HTML escaped; image URLs validated; no XSS injection. No markers for missing/nonfinite/partial coordinates. No fabricated location or locality pin.
- **Detail:** `frontend/property-details.html`, `frontend/assets/js/property-details.js`, `frontend/assets/css/property-details.css`. `toViewModel` preserves `location`. Only stored `location.latitude/longitude` (or approved backend-compatible root fields, when present) render. Displayed coordinates are seven decimal places. Correct stored property, not approximate locality. Missing coordinates show explicit no-map-pin state; map provider failure never removes property facts/listings. No address reverse lookup.
- **Location picker:** `frontend/assets/js/management/property-location-picker.js`. Included in **admin create**, **admin edit**, **agent edit**; lazy map + manual lat/lng. Click place, drag pin, manual paired entry. Latitude `[-90,90]`, longitude `[-180,180]`, at most seven fractional digits, finite, `null`/blank pairs. Pin + manual sync. `formatCoord`, `normalizeCoordinatePair`, `roundCoord`. Clear removes pin + blanks both. **Use my location** explicit one-time request. No auto address modification; no changes to other location fields; no silent overwrite on failure. 7-dp backend contract uses `PATCH` omission preserve + both `null` clear; create allows no coordinates; unrelated edits preserve. Full `PUT`, when separately chosen, remains Stage 4.1 replacement semantics. Agent uses existing assigned-property authorization; admin uses existing admin rules; no client-only authorization.
- **Geolocation:** only **Use my location** on discovery and picker, or other explicit calls to `requestCurrentPosition`; never automatic. Browser `navigator.geolocation.getCurrentPosition`, no `watchPosition`, no `navigator.geolocation` storage, no location `localStorage`/`sessionStorage`, no persistence. HTTPS `isSecureContext`, `navigator` support checks, one attempt, timeout `10000`, `maximumAge`, `enableHighAccuracy=false`, in-memory coordinates only. `Permissions-Policy: geolocation=(self)`. Denied (`PERMISSION_DENIED`), unavailable (`POSITION_UNAVAILABLE`), timeout (`TIMEOUT`), unsupported, insecure context, invalid result, and generic failure return safe messages; existing property coordinates remain; no silent address changes; no auto-search in discovery. Browser permission must additionally allow site; `geolocation=(self)` does not grant permission. Reasonable accuracy only; no accuracy filtering. No tracking or location sharing.

## 2. Provider attribution and license

MapLibre BSD-3-Clause `LICENSE.txt`. OpenFreeMap style + rendered basemap includes provider attribution; visible MapLibre attribution contains **OpenFreeMap**, **OpenMapTiles**, **OpenStreetMap**; links `https://openfreemap.org`, `https://www.openmaptiles.org/`, `https://www.openstreetmap.org/copyright`. `customAttribution` supplies project attribution; provider attribution remains enabled; no `attributionControl:false` removing attribution. OSM/ODbL and OpenFreeMap/OpenMapTiles terms are provider obligations; no credentials. No printed/video output currently. Provider inaccuracy, availability, SLA, discontinuation, regional coverage, offline rendering, commercial terms for self-hosting are not guaranteed.

## 3. Failure handling

- Provider style/tile/glyph/sprite/CORS/network failure, provider `error`, missing `load`, `init()` rejection/timeout, `WebGL` unsupported, invalid container, or destroyed controller must not break discovery list, property details, admin/agent form, or manual coordinate entry. UI shows map unavailable / partial-resource notice + safe fallback. Nonfatal source errors don't clear property content.
- Geographic API failure follows existing discovery error + retry path; `syncMapFromResult` isn't called with fabricated results; previous content isn't replaced by fake pins; request sequence prevents stale responses. Retry does not bypass filters, rate limits, CSRF/Origin/session/authorization. Map has retry control; provider `retry` does not trigger location permission.
- No coordinates = no pin, not pin at city/state/country centroid. No silent approximate geocoding. No coordinates `null` pair persisted; partial pairs rejected. No remote OpenFreeMap fallback paid provider.

## 4. Exact final security-policy changes

Baseline preserved `default-src 'self'`, `base-uri 'self'`, `object-src 'none'`, `frame-ancestors 'none'`, `form-action 'self'`, `script-src 'self'`, `style-src 'self'`, Cloudinary `https://res.cloudinary.com`, CSRF, Origin, session, CORS, authorization, `Referrer-Policy`, `X-Content-Type-Options`, frame denial, HSTS, cache/auth rules. `camera=()`, `microphone=()`. **No** `unsafe-eval`, `unsafe-inline`, remote scripts, `script-src` remote, `style-src-attr`, `style-src 'unsafe-inline'`, `worker-src blob:`, `child-src blob:`, `connect-src *`, `img-src *`, `font-src *`, Cloudinary removal. CSP does not send credentials to OpenFreeMap.

**`Content-Security-Policy` (printed packaged header verified):**
```text
default-src 'self'; base-uri 'self'; object-src 'none'; script-src 'self'; style-src 'self'; worker-src 'self'; child-src 'self'; img-src 'self' data: blob: https://res.cloudinary.com https://tiles.openfreemap.org; connect-src 'self' https://tiles.openfreemap.org; font-src 'self' data: https://tiles.openfreemap.org; frame-ancestors 'none'; form-action 'self'
```
**Required additions:** `worker-src 'self'`, `child-src 'self'`, `img-src data: blob: https://tiles.openfreemap.org`, `connect-src https://tiles.openfreemap.org`, `font-src data: https://tiles.openfreemap.org`; style/script `'self'` explicitly retained; Cloudinary `img-src` retained. `child-src 'self'` + `worker-src 'self'` protect worker creation; `img-src data:` + `blob:` support renderer-generated/sprite/canvas images without provider uploads; `data:` fonts + OpenFreeMap glyphs render labels; `connect-src` permits public style/TileJSON/vector tile/sprite/glyph fetch. No source was added just speculatively.
**Permissions-Policy:** `camera=(), microphone=(), geolocation=(self)`.

**Narrow `style-src-attr` test:** packaged app check removed `style-src-attr 'unsafe-inline'`, rendered basemap/markers + generated styles, and observed no CSP violation in Microsoft Edge; final policy keeps `style-src` restricted to `'self'`, does **not** add `unsafe-inline`, and no `style-src-attr` permission is retained.

## 5. MapLibre vendoring update procedure

1. Confirm assignment permits a pinned upgrade; read official MapLibre changelog + BSD license + OpenFreeMap compatibility; do not use floating `latest`, CDN, `node_modules` in commits.
2. In a scratch directory `npm pack maplibre-gl@<EXACT_VERSION>`; verify package version/license + `dist`; compare registry integrity. No network map resource changes unless separately verified.
3. Backup current `frontend/vendor/maplibre-gl/<version>`; create `frontend/vendor/maplibre-gl/<version>/`; copy `dist/maplibre-gl.mjs`, `maplibre-gl-worker.mjs`, `maplibre-gl-shared.mjs`, `maplibre-gl.css`, `LICENSE.txt`, plus other actually required runtime artifacts (worker imports inspected), not maps/docs/source/tests unless needed. Keep `maplibre-gl-shared.mjs` if shipped (6.21.0 artifact is 0-byte).
4. Update `VERSION` references in HTML + module `import`, `setWorkerUrl`, CSS href; `WORKER_URL`; use relative ESM imports inside `property-map.js`. Keep worker/asset paths same-origin. Do not assume `default` export; 6.21.0 uses named `Map`, `Marker`, `Popup`, `setWorkerUrl`, etc.
5. Search for remote `maplibre` URLs, `unsafe-eval`, wildcard CSP, old version paths; test `node --check`, frontend tests, packaged `mvn package`, browser CSP/console, style + sprite + glyph + vector tile + rendering, worker `200`, keyboard + mobile. Preserve attribution. Run full verification; commit only source + approved vendor + tests/docs; remove scratch. No secrets. Rollback restores old vendor dir + references + policy verified.

## 6. Verification procedures + actual evidence

**Local run:**
```powershell
# backend disposable PostgreSQL full verification (existing workflow)
cd backend
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\postgres-test-cluster.ps1 -Action verify
# frontend
cd ..\frontend
node --test tests/*.test.mjs
# syntax
node --check assets/js/maps/property-map.js
node --check assets/js/management/property-location-picker.js
node --check assets/js/property-details.js
```
**Packaged:** `cd backend; mvn -DskipTests package`, run `target/estatevista-backend-0.1.0-SNAPSHOT.jar`, `spring.profiles.active=test`, disposable `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `SERVER_PORT`, explicit `APP_CORS_ALLOWED_ORIGINS`; verify `/`, `/properties.html`, `/property-details.html`, dashboard paths, `/vendor/maplibre-gl/6.21.0/maplibre-gl.mjs`, `.css`, `-worker.mjs`, `-shared.mjs`, `LICENSE.txt`, `Content-Security-Policy`, `Permissions-Policy`, same origin. No secrets in output.
**Stage 4.2 additions:** `frontend/tests/property-map-geo.test.mjs`; coordinate normalization, 7dp, bounds, antimeridian, grouping helper coverage where possible; security test `SecurityFilterChainTest.contentSecurityPolicyAllowsOnlyApprovedImageAndMapSources`, permissions test. Browser acceptance (Playwright, Microsoft Edge, real seeded disposable DB + packaged app) covers list/map, OpenFreeMap tiles + resources + attribution, stored markers, cluster individual links, correct detail, no-coord, `Search this area` + filters/sort + no auto-request + stale/no-loop, admin/agent create/edit, click/drag/manual/clear, `Use my location`, 7dp, persistence + reload, preserve + explicit null + unauthorized, keyboard, mobile, responsive; geolocation explicit + controlled denied/timeout/unavailable/unsupported/insecure + no auto + no persistence + no auto address; provider + map + API failure. **Actual evidence/screenshots:** `docs/validation/v3/stage-4/`, especially `screenshots/`, `evidence/`, `http/`, `stage-4-completion-report.md`. Failed scaffolding logs are retained but not counted; final passed runs are distinguished.
**Flyway checksum preflight (read-only):** no historical migration edit. Compare `git diff <approved-head> -- backend/src/main/resources/db/migration`. Owner disposable/production read-only preflight:
```sql
SELECT version, description, type, script, checksum, success, installed_on, installed_by
FROM flyway_schema_history
WHERE version = '25'
ORDER BY installed_rank DESC
LIMIT 1;
```
Confirm `success = true`, `version = '25'`, expected `script`/`checksum`, no `flyway_schema_history` changes, Flyway `Successfully validated 25 migrations`; preserve checksum. Do not run `flyway clean`, history rewriting, repair, `DROP`, `UPDATE`, `DELETE`, or baseline on an owner DB. Run `VALIDATE` only. Flyway history V1–V25 append-only; no V26 in Stage 4.2.
**Demo/Full:** run documented `seed-demo`, `seed-full` on verified `estatevista_test*`, disposable sentinel, correct confirmation + generated local seed passwords; preserve output. Note any test-added image/publication rows inserted only in disposable DB are not app functionality and not repo seeds.
**Direct HTTP + Newman:** `backend/scripts/verify-http.py` disposable; applicable collections `backend/scripts/postman/EstateVista-Stage2-Validation.postman_collection.json` folders **Stage 4.1 coordinate and geographic discovery**, **Stage 4.1 unauthorized and public visibility checks**; verify permissions header `geolocation=(self)`, CSP. No secrets in evidence.

## 7. Remaining limitations + production obligations

- OpenFreeMap public instance has no SLA/offline guarantee; provider rate/usage policy, commercial terms, discontinuation, attribution, production privacy/data residency, tile caching policy, availability monitoring, provider alternative need owner decision. No load testing. No offline basemap. No geocoding, address accuracy, route/navigation, amenity discovery, exact-address privacy review beyond existing listing data. Stored coordinates are listing location, not verified physical address; seeded coordinates are locality anchors.
- Production requires **HTTPS**, exact `APP_CORS_ALLOWED_ORIGINS`, `APP_WEBSOCKET_ALLOWED_ORIGINS`, `Referer-Policy`, CSP response on single origin, CSRF session secure + SameSite, `SESSION_COOKIE_SECURE=true`, correct `Origin`, Cloudinary URL restrictions, secrets from environment only, `BREVO`/Google/etc unchanged, rate limits, backups. No credentials committed. No `docs/validation` tracked. No merge/push/release tag/Stage 5.
- Browser checks in this local run are **not** a claim of all browsers/devices, screen-reader certification, production permission UX, external-provider uptime, production load, or formal owner approval. Browser geolocation accuracy is browser/device supplied; no automatic refresh. Some test scaffolding failed initially and was corrected; only actual final passed outputs are claimed. Disposable test-data changes don't affect repo seeds. Known failures, if any in `docs/validation`, remain honest.
- Screen readers + keyboard + responsive verified locally where executed; MapLibre map canvas has app controls + keyboard list/map + picker keyboard + marker native buttons + popup close + labels/status, but full assistive-technology certification is production follow-up. Non-map list/facts/address provide fallback; coordinate precision in UI display is separate from backend `numeric(10,7)` transport.
