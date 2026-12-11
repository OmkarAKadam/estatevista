import { formatCoord, normalizeCoordinatePair, requestCurrentPosition, supportsWebGL } from "../maps/property-map.js";

function byId(id) { return document.getElementById(id); }

function setStatus(message) {
  const node = byId("location-map-status");
  if (node) node.textContent = message || "";
}

function showOverlay(title, message) {
  const overlay = byId("locationMapOverlay");
  const t = byId("locationMapOverlayTitle");
  const m = byId("locationMapOverlayMessage");
  if (t) t.textContent = title || "Map unavailable";
  if (m) m.textContent = message || "You can still enter latitude and longitude manually.";
  if (overlay) overlay.hidden = false;
}
function hideOverlay() {
  const overlay = byId("locationMapOverlay");
  if (overlay) overlay.hidden = true;
}

function readField(name) {
  const input = document.getElementById(name);
  if (!input) return "";
  return input.value;
}
function writeField(name, value) {
  const input = document.getElementById(name);
  if (!input) return;
  input.value = value === null || value === undefined ? "" : String(value);
}

function readPair() {
  const latRaw = readField("location.latitude");
  const lngRaw = readField("location.longitude");
  if (latRaw === "" && lngRaw === "") return { ok: true, empty: true };
  const norm = normalizeCoordinatePair(latRaw, lngRaw);
  if (!norm.ok) return { ok: false, reason: norm.reason };
  return { ok: true, empty: false, latitude: norm.latitude, longitude: norm.longitude };
}

function formatPair(lat, lng) {
  return formatCoord(lat) + ", " + formatCoord(lng);
}

export function createPropertyLocationPicker() {
  const container = byId("locationPickerMap");
  const useBtn = document.querySelector("[data-location-use-current]");
  const clearBtn = document.querySelector("[data-location-clear]");
  const latInput = byId("location.latitude");
  const lngInput = byId("location.longitude");
  if (!container || !latInput || !lngInput) {
    return { destroy() {}, refresh() {} };
  }

  let controller = null;
  let marker = null;
  let ready = false;
  let destroyed = false;

  function getMapApi() { return window.EVPropertyMap || null; }
  function waitForMapApi(timeoutMs) {
    const existing = getMapApi();
    if (existing) return Promise.resolve(existing);
    return new Promise((resolve) => {
      let done = false;
      const timer = setTimeout(() => { if (done) return; done = true; window.removeEventListener("ev-property-map-ready", onReady); resolve(getMapApi()); }, timeoutMs || 4000);
      function onReady() { if (done) return; done = true; clearTimeout(timer); window.removeEventListener("ev-property-map-ready", onReady); resolve(getMapApi()); }
      window.addEventListener("ev-property-map-ready", onReady);
    });
  }

  function clearMarker() {
    if (marker) { try { marker.remove(); } catch (_e) {} marker = null; }
  }

  function placeMarker(lat, lng, options) {
    const opts = options || {};
    const mapApi = getMapApi();
    if (!controller || !mapApi) return;
    clearMarker();
    const el = mapApi.createPriceMarkerElement({ label: "Property location", count: 1, selected: true });
    marker = new mapApi.maplibregl.Marker({ element: el, draggable: true, anchor: "bottom" })
      .setLngLat([lng, lat])
      .addTo(controller.getMap());
    marker.on("dragend", () => {
      const ll = marker.getLngLat();
      const norm = normalizeCoordinatePair(ll.lat, ll.lng);
      if (!norm.ok) return;
      writeField("location.latitude", formatCoord(norm.latitude));
      writeField("location.longitude", formatCoord(norm.longitude));
      setStatus("Pin set at " + formatPair(norm.latitude, norm.longitude) + ". Save the form to keep this location.");
    });
    if (opts.center) {
      controller.setView([lng, lat], opts.zoom || 14);
    }
  }

  function syncFromInputs(options) {
    const opts = options || {};
    const pair = readPair();
    if (pair.empty) {
      clearMarker();
      setStatus("No map location set. Click the map or enter coordinates.");
      return;
    }
    if (!pair.ok) {
      setStatus("Latitude and longitude must be valid numbers in range, and both must be set together.");
      return;
    }
    // normalize displayed values to stable formatting (no-op for same numeric value)
    if (opts.normalizeFields) {
      writeField("location.latitude", formatCoord(pair.latitude));
      writeField("location.longitude", formatCoord(pair.longitude));
    }
    if (controller) {
      placeMarker(pair.latitude, pair.longitude, { center: opts.center !== false, zoom: opts.zoom || 14 });
      setStatus("Location set to " + formatPair(pair.latitude, pair.longitude) + ".");
    } else {
      setStatus("Location coordinates set to " + formatPair(pair.latitude, pair.longitude) + ". Map will sync when available.");
    }
  }

  function onMapClick(e) {
    if (!e || !e.lngLat) return;
    const norm = normalizeCoordinatePair(e.lngLat.lat, e.lngLat.lng);
    if (!norm.ok) return;
    writeField("location.latitude", formatCoord(norm.latitude));
    writeField("location.longitude", formatCoord(norm.longitude));
    placeMarker(norm.latitude, norm.longitude, { center: false });
    setStatus("Pin set at " + formatPair(norm.latitude, norm.longitude) + ". Save the form to keep this location.");
  }

  async function init() {
    const mapApi = await waitForMapApi(4000);
    if (destroyed) return;
    if (!mapApi) {
      showOverlay("Map unavailable", "The map component could not be loaded. You can still enter latitude and longitude manually.");
      setStatus("Map unavailable. Enter latitude and longitude manually if needed.");
      return;
    }
    if (!mapApi.supportsWebGL()) {
      showOverlay("Map unavailable", "This browser does not support the map view. You can still enter latitude and longitude manually.");
      setStatus("Map unavailable in this browser. Enter latitude and longitude manually if needed.");
      return;
    }
    controller = mapApi.createMapController({ container, interactive: true, onClick: onMapClick });
    try {
      await controller.init();
      if (destroyed) return;
      ready = true;
      hideOverlay();
      syncFromInputs({ center: true, normalizeFields: false });
      if (readPair().empty) {
        controller.setView(mapApi.DEFAULT_CENTER, mapApi.DEFAULT_ZOOM);
        setStatus("No map location set. Click the map or enter coordinates.");
      }
    } catch (_e) {
      ready = false;
      if (controller) { try { controller.destroy(); } catch (_err) {} controller = null; }
      showOverlay("Map unavailable", "The map could not be loaded. You can still enter latitude and longitude manually.");
      setStatus("Map unavailable. Enter latitude and longitude manually if needed.");
    }
  }

  function onInputChange() {
    const latRaw = readField("location.latitude");
    const lngRaw = readField("location.longitude");
    if (latRaw === "" && lngRaw === "") {
      clearMarker();
      setStatus("No map location set.");
      return;
    }
    if (latRaw === "" || lngRaw === "") {
      // partial: wait for both
      setStatus("Enter both latitude and longitude, or clear both fields.");
      return;
    }
    syncFromInputs({ center: true, normalizeFields: true });
  }

  function clearLocation() {
    writeField("location.latitude", "");
    writeField("location.longitude", "");
    clearMarker();
    setStatus("Location cleared. Save the form to remove the saved coordinates.");
  }

  async function useCurrent() {
    setStatus("Requesting your location...");
    if (useBtn) useBtn.disabled = true;
    const result = await requestCurrentPosition({ timeout: 10000, maximumAge: 300000, enableHighAccuracy: false });
    if (useBtn) useBtn.disabled = false;
    if (!result.ok) {
      setStatus(result.message || "Location could not be used.");
      return;
    }
    writeField("location.latitude", formatCoord(result.latitude));
    writeField("location.longitude", formatCoord(result.longitude));
    if (controller) {
      placeMarker(result.latitude, result.longitude, { center: true, zoom: 15 });
    }
    setStatus("Location set from your device to " + formatPair(result.latitude, result.longitude) + ". Save the form to keep this location.");
  }

  latInput.addEventListener("change", onInputChange);
  lngInput.addEventListener("change", onInputChange);
  if (clearBtn) clearBtn.addEventListener("click", clearLocation);
  if (useBtn) useBtn.addEventListener("click", () => { void useCurrent(); });

  void init();

  return {
    refresh() { syncFromInputs({ center: true, normalizeFields: false }); },
    destroy() {
      destroyed = true;
      clearMarker();
      if (controller) { try { controller.destroy(); } catch (_e) {} controller = null; }
    }
  };
}
