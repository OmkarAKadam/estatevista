/**
 * EstateVista Stage 4.2 map integration (MapLibre GL JS + OpenFreeMap).
 *
 * Reusable, page-agnostic helpers for: provider config, coordinate handling,
 * map lifecycle, markers, clustering for identical coordinates, bounds
 * normalization, geolocation, and safe rendering. No secrets, no tracking.
 */
import * as maplibregl from "../../../vendor/maplibre-gl/6.21.0/maplibre-gl.mjs";
import { setWorkerUrl } from "../../../vendor/maplibre-gl/6.21.0/maplibre-gl.mjs";
import {
  DEFAULT_CENTER,
  DEFAULT_ZOOM,
  INDIA_BOUNDS,
  MAX_FRACTION_DIGITS,
  MAX_MAP_SIZE,
  boundsToQueryFromObject,
  formatCoord,
  hasCoordinates,
  isFiniteNumber,
  normalizeBoundsObject,
  normalizeCoordinatePair,
  roundCoord,
  toNumber,
} from "./property-map-geo.js";

const STYLE_URL = "https://tiles.openfreemap.org/styles/liberty";
const PROVIDER_ORIGIN = "https://tiles.openfreemap.org";
const WORKER_URL = "/vendor/maplibre-gl/6.21.0/maplibre-gl-worker.mjs";
const ATTRIBUTION = '<a href="https://openfreemap.org" target="_blank" rel="noopener noreferrer">OpenFreeMap</a> <a href="https://www.openmaptiles.org/" target="_blank" rel="noopener noreferrer">&copy; OpenMapTiles</a> Data from <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener noreferrer">OpenStreetMap</a>';

let workerConfigured = false;

function configureWorker() {
  if (workerConfigured) return;
  // Same-origin worker avoids CSP blob/remote worker issues and keeps requests local.
  setWorkerUrl(WORKER_URL);
  workerConfigured = true;
}

function toLngLat(lat, lng) {
  // MapLibre expects [longitude, latitude]
  return [lng, lat];
}

function normalizeBounds(bounds) {
  if (!bounds) return null;
  const sw = bounds.getSouthWest ? bounds.getSouthWest() : null;
  const ne = bounds.getNorthEast ? bounds.getNorthEast() : null;
  if (!sw || !ne) return null;
  const raw = { minLatitude: sw.lat, maxLatitude: ne.lat, minLongitude: sw.lng, maxLongitude: ne.lng };
  // Detect world copies / huge span before normalization.
  if ((raw.maxLongitude - raw.minLongitude) >= 360) {
    return { minLatitude: -90, maxLatitude: 90, minLongitude: -180, maxLongitude: 180, crossesAntimeridian: false, world: true };
  }
  return normalizeBoundsObject(raw);
}

function boundsToQuery(bounds) {
  return boundsToQueryFromObject(normalizeBounds(bounds));
}

function supportsWebGL() {
  try {
    const c = document.createElement("canvas");
    return !!(window.WebGLRenderingContext && (c.getContext("webgl") || c.getContext("experimental-webgl")));
  } catch (_e) {
    return false;
  }
}

function escapeText(value) {
  return String(value ?? "").replace(/[&<>"']/g, (c) => ({ "&":"&amp;","<":"&lt;",">":"&gt;","\"":"&quot;","'":"&#39;" }[c]));
}

function safeUrl(value) {
  if (typeof value !== "string") return "";
  const v = value.trim();
  if (!v) return "";
  try {
    const u = new URL(v, window.location.origin);
    if (u.protocol === "http:" || u.protocol === "https:") return u.href;
  } catch (_e) { /* ignore */ }
  return "";
}

function formatPrice(amount, currency) {
  const n = Number(amount);
  if (!Number.isFinite(n)) return "Price unavailable";
  const code = typeof currency === "string" && /^[A-Z]{3}$/.test(currency.trim()) ? currency.trim() : "INR";
  try {
    return new Intl.NumberFormat("en-IN", { style: "currency", currency: code, maximumFractionDigits: 0 }).format(n);
  } catch (_e) {
    return `${code} ${n.toLocaleString("en-IN")}`;
  }
}

function isSecureContextForGeo() {
  return window.isSecureContext === true;
}

function createMapController(options) {
  const {
    container,
    initialCenter = DEFAULT_CENTER,
    initialZoom = DEFAULT_ZOOM,
    bounds = null,
    interactive = true,
    attributionControl = true,
    onMoveEnd = null,
    onClick = null,
    onError = null,
  } = options || {};

  let map = null;
  let markers = [];
  let activePopup = null;
  let destroyed = false;
  let ready = false;
  const listeners = [];

  function emitError(err) {
    const payload = { type: "error", error: err };
    try { if (typeof onError === "function") onError(payload); } catch (_e) { /* no-op */ }
  }

  function ensureContainer() {
    if (!container) throw new Error("Map container is required.");
    return container;
  }

  function init() {
    if (destroyed) return Promise.reject(new Error("Map controller destroyed."));
    if (map) return Promise.resolve(map);
    if (!supportsWebGL()) {
      const err = new Error("WebGL is not available in this browser.");
      err.code = "WEBGL_UNAVAILABLE";
      return Promise.reject(err);
    }
    configureWorker();
    const el = ensureContainer();
    el.replaceChildren();
    map = new maplibregl.Map({
      container: el,
      style: STYLE_URL,
      center: initialCenter,
      zoom: initialZoom,
      attributionControl: attributionControl ? { compact: true, customAttribution: ATTRIBUTION } : false,
      interactive,
      fadeDuration: 0,
      crossSourceCollisions: false,
    });
    if (attributionControl === false) {
      // Add attribution manually when control disabled by caller.
      map.addControl(new maplibregl.AttributionControl({ compact: true, customAttribution: ATTRIBUTION }));
    }
    map.addControl(new maplibregl.NavigationControl({ showCompass: false }), "top-right");

    const loadPromise = new Promise((resolve, reject) => {
      let loadTimer = null;
      const onLoad = () => { if (ready) return; ready = true; cleanup(); resolve(map); };
      const onErr = (e) => {
        // MapLibre emits non-fatal source errors too; only reject before load.
        if (!ready) { cleanup(); reject(e && e.error ? e.error : e || new Error("Map failed to load.")); }
        emitError(e);
      };
      const cleanup = () => {
        if (loadTimer !== null) clearTimeout(loadTimer);
        map.off("load", onLoad);
        map.off("error", onErr);
      };
      map.on("load", onLoad);
      map.on("error", onErr);
      // Bounded provider/style failure must not leave callers pending forever.
      loadTimer = setTimeout(onLoad, 3000);
      // MapLibre can finish loading before listeners are attached (or render
      // before `load` while tiles are still pending); don't miss `load`.
      const alreadyLoaded =
        (typeof map.isStyleLoaded === "function" && map.isStyleLoaded()) ||
        (typeof map.loaded === "function" && map.loaded());
      if (alreadyLoaded) onLoad();
    });

    if (typeof onMoveEnd === "function") {
      const fn = () => { if (!destroyed) onMoveEnd(getBounds()); };
      map.on("moveend", fn);
      listeners.push(["moveend", fn]);
    }
    if (typeof onClick === "function") {
      const fn = (e) => { if (!destroyed) onClick(e); };
      map.on("click", fn);
      listeners.push(["click", fn]);
    }
    if (bounds) {
      try { map.fitBounds(bounds, { padding: 24, maxZoom: 15, duration: 0 }); } catch (_e) { /* ignore */ }
    }
    return loadPromise;
  }

  function getMap() { return map; }
  function isReady() { return ready && !!map && !destroyed; }
  function getBounds() { return map ? map.getBounds() : null; }
  function getCenter() { return map ? map.getCenter() : null; }
  function getZoom() { return map ? map.getZoom() : null; }

  function resize() {
    if (map && !destroyed) {
      try { map.resize(); } catch (_e) { /* ignore */ }
    }
  }

  function setView(centerLngLat, zoom) {
    if (!map) return;
    map.jumpTo({ center: centerLngLat, zoom: typeof zoom === "number" ? zoom : map.getZoom() });
  }

  function fitBoundsToCoords(coords, options2 = {}) {
    if (!map || !Array.isArray(coords) || coords.length === 0) return;
    if (coords.length === 1) {
      map.easeTo({ center: coords[0], zoom: options2.singleZoom || 14, duration: 0 });
      return;
    }
    const b = new maplibregl.LngLatBounds();
    for (const c of coords) b.extend(c);
    try {
      map.fitBounds(b, { padding: options2.padding || 40, maxZoom: options2.maxZoom || 15, duration: 0 });
    } catch (_e) { /* ignore */ }
  }

  function clearMarkers() {
    for (const m of markers) {
      try { m.remove(); } catch (_e) { /* ignore */ }
    }
    markers = [];
    if (activePopup) {
      try { activePopup.remove(); } catch (_e) { /* ignore */ }
      activePopup = null;
    }
  }

  function addMarker(options) {
    if (!map) return null;
    const { lngLat, element, popupHtml, onClick, className } = options || {};
    let el = element;
    if (!el) {
      el = document.createElement("button");
      el.type = "button";
      el.className = className || "ev-map-marker";
      el.innerHTML = '<span class="ev-map-marker__dot"></span>';
    }
    const marker = new maplibregl.Marker({ element: el, anchor: "bottom" }).setLngLat(lngLat);
    marker.addTo(map);
    if (popupHtml) {
      const popup = new maplibregl.Popup({ offset: 18, closeButton: true, className: "ev-map-popup" })
        .setHTML(popupHtml);
      marker.setPopup(popup);
    }
    const clickFn = (ev) => {
      ev.preventDefault();
      ev.stopPropagation();
      if (typeof onClick === "function") onClick(ev);
      if (marker.getPopup()) {
        if (activePopup && activePopup !== marker.getPopup()) {
          try { activePopup.remove(); } catch (_e) {}
        }
        marker.togglePopup();
        activePopup = marker.getPopup().isOpen() ? marker.getPopup() : null;
      }
    };
    el.addEventListener("click", clickFn);
    marker.__evCleanup = () => el.removeEventListener("click", clickFn);
    markers.push(marker);
    return marker;
  }

  function setMarkers(items, buildMarker) {
    clearMarkers();
    const coords = [];
    for (const item of items) {
      const marker = buildMarker(item);
      if (marker && marker.getLngLat) {
        const ll = marker.getLngLat();
        coords.push([ll.lng, ll.lat]);
      }
    }
    return coords;
  }

  function destroy() {
    if (destroyed) return;
    destroyed = true;
    clearMarkers();
    if (map) {
      for (const [event, fn] of listeners) {
        try { map.off(event, fn); } catch (_e) {}
      }
      listeners.length = 0;
      try { map.remove(); } catch (_e) { /* ignore */ }
      map = null;
    }
  }

  return {
    init, destroy, getMap, isReady, getBounds, getCenter, getZoom, resize,
    setView, fitBoundsToCoords, clearMarkers, addMarker, setMarkers
  };
}

function groupByCoordinate(items) {
  const groups = new Map();
  for (const item of items) {
    if (!hasCoordinates(item)) continue;
    const lat = roundCoord(item.latitude);
    const lng = roundCoord(item.longitude);
    const key = `${lat}|${lng}`;
    if (!groups.has(key)) groups.set(key, { latitude: lat, longitude: lng, items: [] });
    groups.get(key).items.push(item);
  }
  return Array.from(groups.values());
}

/**
 * Create a price/cluster marker element. Content is text only (safe).
 */
function createPriceMarkerElement(options) {
  const { label, count, selected, onActivate } = options || {};
  const btn = document.createElement("button");
  btn.type = "button";
  btn.className = "ev-map-price-marker" + (count > 1 ? " ev-map-price-marker--cluster" : "") + (selected ? " is-selected" : "");
  btn.setAttribute("aria-label", count > 1 ? `${count} properties at this location` : (label || "Property"));
  const inner = document.createElement("span");
  inner.className = "ev-map-price-marker__label";
  inner.textContent = count > 1 ? `${count} properties` : (label || "Property");
  btn.appendChild(inner);
  if (count > 1) {
    const badge = document.createElement("span");
    badge.className = "ev-map-price-marker__count";
    badge.textContent = String(count);
    btn.appendChild(badge);
  }
  if (typeof onActivate === "function") {
    btn.addEventListener("keydown", (e) => {
      if (e.key === "Enter" || e.key === " ") { e.preventDefault(); onActivate(); }
    });
  }
  return btn;
}

function buildPropertyPopupHtml(property, options) {
  const o = options || {};
  const title = escapeText(property.title || "Property");
  const price = escapeText(formatPrice(property.price, property.currencyCode));
  const type = escapeText(property.listingType === "RENT" ? "For rent" : property.listingType === "SALE" ? "For sale" : (property.listingType || ""));
  const locality = [property.locality, property.city].filter(Boolean).map(escapeText).join(", ");
  const imageUrl = safeUrl(property.primaryImageUrl);
  const href = o.detailHref || (property.id ? `property-details.html?id=${encodeURIComponent(property.id)}` : "properties.html");
  const img = imageUrl
    ? `<img class="ev-map-popup__image" src="${escapeText(imageUrl)}" alt="" loading="lazy">`
    : `<div class="ev-map-popup__image ev-map-popup__image--placeholder" aria-hidden="true"></div>`;
  return `
    <div class="ev-map-popup__card">
      ${img}
      <div class="ev-map-popup__body">
        <p class="ev-map-popup__type">${type}</p>
        <p class="ev-map-popup__title">${title}</p>
        <p class="ev-map-popup__price">${price}</p>
        ${locality ? `<p class="ev-map-popup__location">${locality}</p>` : ""}
        <a class="ev-map-popup__link" href="${escapeText(href)}">View details</a>
      </div>
    </div>`;
}

function buildClusterPopupHtml(group, options) {
  const o = options || {};
  const items = group.items || [];
  const rows = items.slice(0, 8).map((p) => {
    const href = o.detailHref ? o.detailHref(p) : (p.id ? `property-details.html?id=${encodeURIComponent(p.id)}` : "properties.html");
    const title = escapeText(p.title || "Property");
    const price = escapeText(formatPrice(p.price, p.currencyCode));
    return `<li class="ev-map-cluster__item"><a class="ev-map-cluster__link" href="${escapeText(href)}"><span class="ev-map-cluster__title">${title}</span><span class="ev-map-cluster__price">${price}</span></a></li>`;
  }).join("");
  const more = items.length > 8 ? `<p class="ev-map-cluster__more">Showing 8 of ${items.length} properties at this location. Zoom in or open the list.</p>` : "";
  return `
    <div class="ev-map-popup__card ev-map-popup__card--cluster">
      <div class="ev-map-popup__body">
        <p class="ev-map-popup__type">${items.length} properties at this location</p>
        <ul class="ev-map-cluster__list">${rows}</ul>
        ${more}
      </div>
    </div>`;
}

/**
 * Geolocation (user-triggered only). Never called automatically.
 */
function requestCurrentPosition(options) {
  const o = options || {};
  return new Promise((resolve) => {
    if (!("geolocation" in navigator)) {
      resolve({ ok: false, reason: "unsupported", message: "Geolocation is not supported by this browser." });
      return;
    }
    if (!isSecureContextForGeo()) {
      resolve({ ok: false, reason: "insecure", message: "Location access requires a secure connection (HTTPS)." });
      return;
    }
    let settled = false;
    const finish = (result) => { if (settled) return; settled = true; resolve(result); };
    const timeout = typeof o.timeout === "number" ? o.timeout : 10000;
    const maximumAge = typeof o.maximumAge === "number" ? o.maximumAge : 300000;
    const enableHighAccuracy = o.enableHighAccuracy === true;
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        const lat = pos && pos.coords ? pos.coords.latitude : NaN;
        const lng = pos && pos.coords ? pos.coords.longitude : NaN;
        const norm = normalizeCoordinatePair(lat, lng);
        if (!norm.ok) {
          finish({ ok: false, reason: "invalid", message: "Your browser returned an invalid location." });
          return;
        }
        finish({
          ok: true,
          latitude: norm.latitude,
          longitude: norm.longitude,
          accuracy: pos.coords.accuracy
        });
      },
      (err) => {
        const code = err && typeof err.code === "number" ? err.code : 0;
        // 1 PERMISSION_DENIED, 2 POSITION_UNAVAILABLE, 3 TIMEOUT
        if (code === 1) {
          finish({ ok: false, reason: "denied", message: "Location access was denied. You can allow it in browser site settings or enter coordinates manually." });
        } else if (code === 2) {
          finish({ ok: false, reason: "unavailable", message: "Your current location could not be determined." });
        } else if (code === 3) {
          finish({ ok: false, reason: "timeout", message: "Location request timed out. Please try again." });
        } else {
          finish({ ok: false, reason: "error", message: "Location could not be retrieved." });
        }
      },
      { enableHighAccuracy, timeout, maximumAge }
    );
  });
}

function describeProviderError() {
  return "The map could not be loaded right now. Check your connection and try again, or continue without the map.";
}

export {
  maplibregl,
  STYLE_URL,
  PROVIDER_ORIGIN,
  DEFAULT_CENTER,
  DEFAULT_ZOOM,
  INDIA_BOUNDS,
  MAX_MAP_SIZE,
  configureWorker,
  isFiniteNumber,
  toNumber,
  roundCoord,
  normalizeCoordinatePair,
  hasCoordinates,
  toLngLat,
  normalizeBounds,
  boundsToQuery,
  supportsWebGL,
  formatCoord,
  escapeText,
  safeUrl,
  formatPrice,
  isSecureContextForGeo,
  createMapController,
  groupByCoordinate,
  createPriceMarkerElement,
  buildPropertyPopupHtml,
  buildClusterPopupHtml,
  requestCurrentPosition,
  describeProviderError,
};

window.EVPropertyMap = {
  maplibregl,
  STYLE_URL,
  PROVIDER_ORIGIN,
  DEFAULT_CENTER,
  DEFAULT_ZOOM,
  INDIA_BOUNDS,
  MAX_MAP_SIZE,
  configureWorker,
  isFiniteNumber,
  toNumber,
  roundCoord,
  normalizeCoordinatePair,
  hasCoordinates,
  toLngLat,
  normalizeBounds,
  boundsToQuery,
  supportsWebGL,
  formatCoord,
  escapeText,
  safeUrl,
  formatPrice,
  isSecureContextForGeo,
  createMapController,
  groupByCoordinate,
  createPriceMarkerElement,
  buildPropertyPopupHtml,
  buildClusterPopupHtml,
  requestCurrentPosition,
  describeProviderError,
};
window.dispatchEvent(new CustomEvent("ev-property-map-ready"));

