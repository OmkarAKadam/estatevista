/**
 * EstateVista - server-side property listing behaviour (Stages 5.3 and 5.6).
 *
 * All discovery work is performed by GET /api/v1/properties. This page only:
 * validates and serialises criteria, synchronises shareable URL state, renders
 * the approved PagedResponse cards, and manages request lifecycle/UI states.
 * It never fetches all properties, filters, sorts, or counts locally.
 */
(function () {
  "use strict";

  /* The card renderer is shared with property-details.html (related listings). */
  var CARD = window.EVPropertyCard;
  var SKELETONS = window.EVSkeletons;

  if (!CARD) {
    return;
  }

  /* Same canonical UUID shape accepted by the public API bridge and backend.
     Kept local so URL validation also works before the module bridge loads. */
  var UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

  var PAGE_SIZE = 12;
  var MAX_KEYWORD_LENGTH = 100;
  var MAX_AMENITY_IDS = 20;
  var MAX_BEDROOMS = 32767;
  var MAX_PAGE = 10000;
  var KEYWORD_DEBOUNCE_MS = 350;
  var API_READY_TIMEOUT_MS = 5000;

  var SORTS = ["newest", "oldest", "price_asc", "price_desc"];
  var SORT_LABELS = {
    newest: "Newest first",
    oldest: "Oldest first",
    price_asc: "Price: low to high",
    price_desc: "Price: high to low"
  };
  var LEGACY_SORTS = {
    "": "newest",
    "price-asc": "price_asc",
    "price-desc": "price_desc"
  };
  var LEGACY_TYPE_SYNONYMS = {
    apartment: "apartment",
    villa: "villa",
    rowhouse: "rowhouse",
    "row house": "rowhouse"
  };

  var elements = {};
  var api = null;
  var references = {
    categories: [],
    subtypes: [],
    amenities: [],
    status: { categories: "idle", subtypes: "idle", amenities: "idle" },
    loaded: false,
    failed: false,
    promise: null
  };
  var REFERENCE_CATALOGUES = [
    { key: "categories", label: "category", loader: "listPropertyCategories" },
    { key: "subtypes", label: "subtype", loader: "listPropertySubtypes" },
    { key: "amenities", label: "amenity", loader: "listAmenities" }
  ];
  var state = defaultState();
  var lastMeta = null;
  var referenceGeneration = 0;
  var activeController = null;
  var favoritesController = null;
  var requestSequence = 0;
  var keywordTimer = null;
  var pendingWarning = "";
  var cooldown = null;
  var cooldownSource = "";
  var lastErrorWasRateLimit = false;
  var lastErrorWasOffline = false;

  // Stage 4.2 map state
  var mapMode = "list"; // list | map
  var mapController = null;
  var mapReady = false;
  var mapLoading = false;
  var mapLastItems = [];
  var mapViewportDirty = false;
  var mapHasSearchedArea = false;
  var mapPendingBounds = null;
  var mapActiveBoundsQuery = null;
  var mapInitError = "";
  var mapRenderPending = false;
  var mapSelectedId = null;
  var MAP_MAX = 100;

  /* ---------------------------------------------------------------- helpers */

  function el(tag, className, content) {
    var node = document.createElement(tag);
    if (className) {
      node.className = className;
    }
    if (content !== undefined && content !== null) {
      node.textContent = content;
    }
    return node;
  }

  function getMapApi() { return window.EVPropertyMap || null; }
  function isMapMode() { return mapMode === "map"; }
  function setMapStatus(message) { if (elements && elements.mapStatus) elements.mapStatus.textContent = message || ""; }
  function showMapOverlay(title, message, showRetry) {
    if (!elements) return;
    if (elements.mapOverlayTitle) elements.mapOverlayTitle.textContent = title || "Map unavailable";
    if (elements.mapOverlayMessage) elements.mapOverlayMessage.textContent = message || "";
    if (elements.mapRetryBtn) elements.mapRetryBtn.hidden = showRetry === false;
    if (elements.mapOverlay) elements.mapOverlay.hidden = false;
  }
  function hideMapOverlay() { if (elements && elements.mapOverlay) elements.mapOverlay.hidden = true; }
  function setMapNote(message) {
    if (!elements || !elements.mapResultNote) return;
    if (message) { elements.mapResultNote.textContent = message; elements.mapResultNote.hidden = false; }
    else { elements.mapResultNote.textContent = ""; elements.mapResultNote.hidden = true; }
  }
  function updateSearchAreaButton() {
    if (!elements || !elements.mapSearchAreaBtn) return;
    elements.mapSearchAreaBtn.hidden = !(isMapMode() && mapController && mapViewportDirty && !!mapPendingBounds);
  }
  function clearMapMarkers() { if (mapController) { try { mapController.clearMarkers(); } catch (_e) {} } }
  function buildDetailHref(property) { return property && property.id ? ("property-details.html?id=" + encodeURIComponent(property.id)) : "property-details.html"; }
  function markerLabel(property) {
    var mapApi = getMapApi();
    if (mapApi && typeof mapApi.formatPrice === "function") return mapApi.formatPrice(property.price, property.currencyCode);
    return property && property.title ? String(property.title) : "Property";
  }
  function renderMapMarkers(items) {
    if (!mapController) { mapRenderPending = true; return; }
    clearMapMarkers();
    var mapApi = getMapApi();
    if (!mapApi) return;
    var groups = mapApi.groupByCoordinate(Array.isArray(items) ? items : []);
    var coords = [];
    groups.forEach(function (group) {
      var first = group.items[0];
      var isCluster = group.items.length > 1;
      var label = isCluster ? (group.items.length + " properties") : markerLabel(first);
      var selected = !isCluster && mapSelectedId && first && first.id === mapSelectedId;
      var el = mapApi.createPriceMarkerElement({ label: label, count: group.items.length, selected: selected });
      var popupHtml = isCluster ? mapApi.buildClusterPopupHtml(group, { detailHref: buildDetailHref }) : mapApi.buildPropertyPopupHtml(first, { detailHref: buildDetailHref(first) });
      mapController.addMarker({ lngLat: [group.longitude, group.latitude], element: el, popupHtml: popupHtml });
      coords.push([group.longitude, group.latitude]);
    });
    mapRenderPending = false;
    if (!mapHasSearchedArea && coords.length > 0) {
      markProgrammaticMove(); mapController.fitBoundsToCoords(coords, { maxZoom: 14, padding: 40, singleZoom: 13 });
    }
  }
  function syncMapFromResult(items, meta) {
    mapLastItems = Array.isArray(items) ? items.slice() : [];
    if (!isMapMode()) return;
    var total = meta && Number.isInteger(meta.totalElements) ? meta.totalElements : mapLastItems.length;
    var shownCount = mapLastItems.length;
    var mapApi = getMapApi();
    var mappable = mapLastItems.filter(function (p) { return mapApi ? mapApi.hasCoordinates(p) : (typeof p.latitude === "number" && typeof p.longitude === "number"); }).length;
    if (total > shownCount) setMapNote("Showing the first " + shownCount + " of " + total + " matching properties on the map. Zoom in or narrow filters to see a smaller area.");
    else if (total > 0 && mappable === 0) setMapNote("None of the properties in this result have map coordinates yet. The list is still accurate.");
    else if (total > 0 && mappable < shownCount) setMapNote("Some properties in this result do not have map coordinates yet and are shown only in the list.");
    else setMapNote("");
    renderMapMarkers(mapLastItems);
  }
  // Programmatic moves may update pending bounds but never issue a request.
  // No moveend suppression: a no-op fitBounds need not emit an event.
  function markProgrammaticMove() { /* no-op; search is always user-triggered */ }
  function onMapViewportChanged() {
    if (!mapController) return;
    var bounds = mapController.getBounds();
    var mapApi = getMapApi();
    if (!bounds || !mapApi) return;
    var q = mapApi.boundsToQuery(bounds);
    if (!q.ok) {
      mapPendingBounds = null; mapViewportDirty = false; updateSearchAreaButton();
      if (q.reason === "antimeridian") setMapStatus("This map area crosses the date line and cannot be used for search. Zoom back to a supported area.");
      return;
    }
    var next = q.params;
    var sameAsActive = mapActiveBoundsQuery && mapActiveBoundsQuery.minLatitude === next.minLatitude && mapActiveBoundsQuery.maxLatitude === next.maxLatitude && mapActiveBoundsQuery.minLongitude === next.minLongitude && mapActiveBoundsQuery.maxLongitude === next.maxLongitude;
    mapPendingBounds = next;
    mapViewportDirty = !sameAsActive;
    updateSearchAreaButton();
    if (mapViewportDirty) {
      setMapStatus("Map moved. Select \"Search this area\" to update results for the visible map.");
    } else if (mapActiveBoundsQuery) {
      setMapStatus("Showing properties in the selected map area.");
    }
  }
  function waitForMapApi(timeoutMs) {
    var existing = getMapApi();
    if (existing) return Promise.resolve(existing);
    return new Promise(function (resolve) {
      var done = false;
      var timer = setTimeout(function () { if (done) return; done = true; window.removeEventListener("ev-property-map-ready", onReady); resolve(getMapApi()); }, timeoutMs || 4000);
      function onReady() { if (done) return; done = true; clearTimeout(timer); window.removeEventListener("ev-property-map-ready", onReady); resolve(getMapApi()); }
      window.addEventListener("ev-property-map-ready", onReady);
    });
  }

  function ensureMap() {
    if (mapController || mapLoading) return Promise.resolve();
    return waitForMapApi(4000).then(function (mapApi) {
    if (!mapApi) { showMapOverlay("Map unavailable", "The map component could not be loaded. The property list is still available.", false); return; }
    if (!mapApi.supportsWebGL()) { showMapOverlay("Map unavailable", "This browser does not support the map view. You can still browse properties in the list.", false); return Promise.resolve(); }
    mapLoading = true; setMapStatus("Loading map...");
    mapController = mapApi.createMapController({ container: elements.mapCanvas, onMoveEnd: onMapViewportChanged, onError: function () { if (mapReady) setMapStatus("Some map tiles could not be loaded. You can continue browsing results."); } });
    return mapController.init().then(function () {
      mapReady = true; mapLoading = false; mapInitError = ""; hideMapOverlay();
      setMapStatus("Map ready. Move the map and choose \"Search this area\" to update results.");
      renderMapMarkers(mapLastItems);
      var b = mapController.getBounds(); if (b) { var q = mapApi.boundsToQuery(b); if (q.ok) mapPendingBounds = q.params; }
      updateSearchAreaButton();
    }).catch(function () {
      mapLoading = false; mapReady = false;
      if (mapController) { try { mapController.destroy(); } catch (_e) {} }
      mapController = null;
      var mapApi2 = getMapApi();
      showMapOverlay("Map unavailable", (mapApi2 && mapApi2.describeProviderError ? mapApi2.describeProviderError() : "The map could not be loaded right now. The property list is still available."), true);
      setMapStatus("Map unavailable. The property list is still available.");
    });
    });
  }
  function setViewMode(nextMode, options) {
    options = options || {};
    var next = nextMode === "map" ? "map" : "list";
    if (mapMode === next && !options.force) { if (next === "map" && mapController) mapController.resize(); return; }
    mapMode = next;
    if (elements.layout) elements.layout.dataset.view = mapMode;
    if (elements.listPanel) elements.listPanel.hidden = false;
    if (elements.mapPanel) elements.mapPanel.hidden = mapMode !== "map";
    if (elements.viewListBtn) { elements.viewListBtn.classList.toggle("is-active", mapMode === "list"); elements.viewListBtn.setAttribute("aria-pressed", String(mapMode === "list")); }
    if (elements.viewMapBtn) { elements.viewMapBtn.classList.toggle("is-active", mapMode === "map"); elements.viewMapBtn.setAttribute("aria-pressed", String(mapMode === "map")); }
    if (mapMode === "map") {
      ensureMap().then(function () { if (mapController) { mapController.resize(); if (mapRenderPending || mapLastItems.length) renderMapMarkers(mapLastItems); } });
      if (state.page !== 0) state.page = 0;
      if (options.reload !== false) load({ historyMode: options.historyMode || "replaceState" });
    } else {
      setMapNote("");
      clearMapAreaSearch();
      if (options.reload !== false) load({ historyMode: options.historyMode || "replaceState" });
    }
  }
  function searchThisArea() {
    if (!isMapMode() || !mapPendingBounds) return;
    mapActiveBoundsQuery = { minLatitude: mapPendingBounds.minLatitude, maxLatitude: mapPendingBounds.maxLatitude, minLongitude: mapPendingBounds.minLongitude, maxLongitude: mapPendingBounds.maxLongitude };
    mapHasSearchedArea = true; mapViewportDirty = false; updateSearchAreaButton(); state.page = 0;
    setMapStatus("Searching this map area...");
    load({ historyMode: "replaceState" });
  }
  function clearMapAreaSearch() { mapActiveBoundsQuery = null; mapHasSearchedArea = false; mapViewportDirty = false; updateSearchAreaButton(); }
  function useMyLocation() {
    var mapApi = getMapApi();
    if (!mapApi) return;
    setMapStatus("Requesting your location...");
    if (elements.mapUseLocationBtn) elements.mapUseLocationBtn.disabled = true;
    mapApi.requestCurrentPosition({ timeout: 10000, maximumAge: 300000, enableHighAccuracy: false }).then(function (result) {
      if (elements.mapUseLocationBtn) elements.mapUseLocationBtn.disabled = false;
      if (!result.ok) { setMapStatus(result.message || "Location could not be used."); return; }
      if (!isMapMode()) setViewMode("map", { reload: false });
      ensureMap().then(function () {
        if (!mapController) return;
        markProgrammaticMove(); mapController.setView([result.longitude, result.latitude], 13);
        // Read bounds after the move settles; do not auto-fetch.
        setTimeout(function () {
          if (!mapController) return;
          var bounds = mapController.getBounds();
          var mapApi2 = getMapApi();
          if (!bounds || !mapApi2) return;
          var q = mapApi2.boundsToQuery(bounds);
          if (q.ok) {
            mapPendingBounds = q.params;
            mapViewportDirty = true;
            updateSearchAreaButton();
            setMapStatus("Centered on your location. Select \"Search this area\" to show properties nearby.");
          }
        }, 0);
      });
    }).catch(function () { if (elements.mapUseLocationBtn) elements.mapUseLocationBtn.disabled = false; setMapStatus("Location could not be retrieved."); });
  }
  function defaultState() {
    return {
      keyword: "",
      categoryId: "",
      subtypeId: "",
      _legacyType: "",
      _legacyUnknown: false,
      listingType: "",
      minPrice: null,
      maxPrice: null,
      city: "",
      locality: "",
      minBedrooms: null,
      maxBedrooms: null,
      amenityIds: [],
      sort: "newest",
      page: 0
    };
  }

  function clean(value, maximum) {
    if (typeof value !== "string") {
      return "";
    }
    var text = value
      .replace(/[\u0000-\u001f\u007f]+/g, " ")
      .replace(/\s+/g, " ")
      .trim();
    return typeof maximum === "number" ? text.slice(0, maximum) : text;
  }

  function isValidUuid(value) {
    return typeof value === "string" && UUID_PATTERN.test(value.trim());
  }

  function addWarning(message) {
    if (!message) {
      return;
    }
    pendingWarning = pendingWarning ? pendingWarning + " " + message : message;
  }

  function renderFilterNotice() {
    if (!elements.filterNotice) {
      return;
    }
    elements.filterNotice.textContent = pendingWarning;
    elements.filterNotice.hidden = pendingWarning === "";
  }

  function isRateLimit(error) {
    return Boolean(error && (error.reason === "rate_limit" || error.status === 429));
  }

  function describe(error) {
    if (api && typeof api.describeApiFailure === "function") {
      return api.describeApiFailure(error);
    }
    return error && error.code === "NETWORK_ERROR"
      ? "The property service could not be reached. Please retry."
      : "Property listings could not be loaded. Please try again.";
  }

  function isCancelled(error) {
    if (api && typeof api.isCancellation === "function") {
      return api.isCancellation(error);
    }
    return Boolean(error && error.name === "AbortError");
  }

  function setRetryState(active, message) {
    [elements.retry, elements.referenceRetry].forEach(function (button) {
      if (!button) {
        return;
      }
      button.disabled = active;
      if (active) {
        button.setAttribute("aria-disabled", "true");
      } else {
        button.removeAttribute("aria-disabled");
      }
      if (message) {
        button.setAttribute("title", message);
      } else {
        button.removeAttribute("title");
      }
    });
    if (elements.retry) {
      elements.retry.textContent = active ? "Retry after cooldown" : "Try again";
    }
    if (elements.referenceRetry) {
      elements.referenceRetry.textContent = active
        ? "Waiting for request limit"
        : "Retry unavailable lists";
    }
  }

  function renderReferenceRetryState() {
    if (!elements.referenceRetry) {
      return;
    }
    var failed = failedCatalogues();
    elements.referenceRetry.hidden = failed.length === 0;
    elements.referenceRetry.disabled = Boolean(cooldown && cooldown.active());
    elements.referenceRetry.textContent = elements.referenceRetry.disabled
      ? "Waiting for request limit"
      : "Retry " + failed.map(function (item) { return item.label; }).join(" and ") + " list" +
        (failed.length === 1 ? "" : "s");
  }

  function ensureCooldown() {
    if (cooldown || !api) {
      return;
    }

    var listener = function (active) {
      if (active) {
        setRetryState(true, "Waiting for the request limit to reset");
        renderReferenceRetryState();
        return;
      }

      lastErrorWasRateLimit = false;
      setRetryState(false, "");
      renderReferenceRetryState();
      if (cooldownSource === "listing" && elements.error && !elements.error.hidden) {
        elements.errorMessage.textContent = "The request limit has reset. You can try again now.";
      }
      if (cooldownSource === "reference") {
        addWarning("The request limit has reset. Unavailable lists can be retried now.");
        renderFilterNotice();
      }
      cooldownSource = "";
    };

    if (typeof api.getPublicReadCooldown === "function") {
      cooldown = api.getPublicReadCooldown();
      if (typeof cooldown.subscribe === "function") {
        cooldown.subscribe(listener);
      }
    } else if (typeof api.createRateLimitCooldown === "function") {
      cooldown = api.createRateLimitCooldown(listener);
    }
  }

  function beginCooldown(error, source) {
    ensureCooldown();
    if (!cooldown) {
      return;
    }
    lastErrorWasRateLimit = true;
    cooldownSource = source || "listing";
    cooldown.start(error && Number.isFinite(error.retryAfterMs) ? error.retryAfterMs : undefined);
    setRetryState(true, "Waiting for the request limit to reset");
    renderReferenceRetryState();
  }

  function clearListingSkeleton() {
    if (SKELETONS && typeof SKELETONS.clear === "function") {
      SKELETONS.clear(elements.skeletons);
    } else if (elements.skeletons) {
      elements.skeletons.replaceChildren();
    }
  }

  function clearFieldValidation() {
    [
      [elements.minPrice, elements.priceError],
      [elements.maxPrice, elements.priceError],
      [elements.minBedrooms, elements.bedroomsError],
      [elements.maxBedrooms, elements.bedroomsError]
    ].forEach(function (pair) {
      if (pair[0]) {
        pair[0].removeAttribute("aria-invalid");
      }
    });
    [elements.priceError, elements.bedroomsError].forEach(function (node) {
      if (node) {
        node.textContent = "";
        node.hidden = true;
      }
    });
  }

  function setRangeValidation(left, right, node, leftResult, rightResult, rangeError) {
    var messages = [];
    var leftInvalid = false;
    var rightInvalid = false;

    if (leftResult.error) {
      messages.push(leftResult.error);
      leftInvalid = true;
    }
    if (rightResult.error) {
      messages.push(rightResult.error);
      rightInvalid = true;
    }
    if (rangeError) {
      messages.push(rangeError);
      leftInvalid = true;
      rightInvalid = true;
    }

    if (node) {
      node.textContent = messages.join(" ");
      node.hidden = messages.length === 0;
    }
    [left, right].forEach(function (field, index) {
      if (!field) {
        return;
      }
      var invalid = index === 0 ? leftInvalid : rightInvalid;
      if (invalid) {
        field.setAttribute("aria-invalid", "true");
      } else {
        field.removeAttribute("aria-invalid");
      }
    });
  }

  function waitForFavoritesApi() {
    return new Promise(function (resolve, reject) {
      if (window.EVFavorites) {
        resolve(window.EVFavorites);
        return;
      }

      var settled = false;
      var timer = window.setTimeout(function () {
        if (settled) {
          return;
        }
        settled = true;
        reject(new Error("Favorites service unavailable"));
      }, API_READY_TIMEOUT_MS);

      window.addEventListener("ev-favorites-ready", function onReady() {
        if (settled) {
          return;
        }
        settled = true;
        window.clearTimeout(timer);
        resolve(window.EVFavorites);
      }, { once: true });
    });
  }

  /** One bounded batch for the currently rendered result collection. */
  function refreshFavoriteStatuses(items) {
    var ids = (Array.isArray(items) ? items : [])
      .map(function (item) { return item && item.id; })
      .filter(function (id) { return typeof id === "string" && id.length > 0; });

    if (ids.length === 0) {
      return;
    }
    if (favoritesController) {
      favoritesController.abort();
    }
    favoritesController = new AbortController();
    var signal = favoritesController.signal;

    waitForFavoritesApi()
      .then(function (client) {
        return client.syncCollection(ids, { signal: signal });
      })
      .catch(function () {
        /* Discovery results stay usable when private status cannot load. */
      });
  }

  function waitForPublicApi() {
    return new Promise(function (resolve, reject) {
      if (window.EVPublicPropertyApi) {
        resolve(window.EVPublicPropertyApi);
        return;
      }

      var settled = false;
      var timer = window.setTimeout(function () {
        if (settled) {
          return;
        }
        settled = true;
        reject(new Error("Property API unavailable"));
      }, API_READY_TIMEOUT_MS);

      window.addEventListener(
        "ev-public-property-api-ready",
        function onReady() {
          if (settled) {
            return;
          }
          settled = true;
          window.clearTimeout(timer);
          resolve(window.EVPublicPropertyApi);
        },
        { once: true }
      );
    });
  }

  /* ------------------------------------------------------------- URL state */

  function readTextParam(params, name, maximum, warnings) {
    var raw = params.get(name);
    if (raw === null) {
      return "";
    }
    var text = clean(raw, maximum);
    if (clean(raw).length > text.length) {
      warnings.push(name + " was shortened to the approved limit.");
    }
    return text;
  }

  function readDecimalParam(params, name, warnings) {
    var raw = params.get(name);
    if (raw === null) {
      return null;
    }
    var value = clean(raw, 40);
    if (!value) {
      warnings.push(name + " was ignored because it was blank.");
      return null;
    }
    var number = Number(value);
    if (!isFinite(number) || number < 0) {
      warnings.push(name + " was ignored because it was invalid.");
      return null;
    }
    return number;
  }

  function readIntegerParam(params, name, maximum, warnings) {
    var raw = params.get(name);
    if (raw === null) {
      return null;
    }
    var value = clean(raw, 20);
    if (!value) {
      warnings.push(name + " was ignored because it was blank.");
      return null;
    }
    var number = Number(value);
    if (!Number.isInteger(number) || number < 0 || (maximum && number > maximum)) {
      warnings.push(name + " was ignored because it was invalid.");
      return null;
    }
    return number;
  }

  function readUrlState() {
    var params = new URLSearchParams(window.location.search);
    var warnings = [];
    var next = defaultState();

    next.keyword = readTextParam(params, "keyword", MAX_KEYWORD_LENGTH, warnings);
    if (!next.keyword) {
      next.keyword = readTextParam(params, "q", MAX_KEYWORD_LENGTH, warnings);
    }

    next.categoryId = clean(params.get("categoryId"), 50);
    next.subtypeId = clean(params.get("subtypeId"), 50);
    if (next.categoryId && !isValidUuid(next.categoryId)) {
      warnings.push("categoryId was ignored because it was not a valid identifier.");
      next.categoryId = "";
    }
    if (next.subtypeId && !isValidUuid(next.subtypeId)) {
      warnings.push("subtypeId was ignored because it was not a valid identifier.");
      next.subtypeId = "";
    }

    var listingType = clean(params.get("listingType"), 20).toUpperCase();
    if (listingType === "SALE" || listingType === "RENT") {
      next.listingType = listingType;
    } else if (listingType) {
      warnings.push("listingType was ignored because it was not SALE or RENT.");
    }

    next.minPrice = readDecimalParam(params, "minPrice", warnings);
    next.maxPrice = readDecimalParam(params, "maxPrice", warnings);
    if (next.minPrice !== null && next.maxPrice !== null && next.minPrice > next.maxPrice) {
      warnings.push("The saved price range was invalid and was removed.");
      next.minPrice = null;
      next.maxPrice = null;
    }

    next.city = readTextParam(params, "city", 100, warnings);
    next.locality = readTextParam(params, "locality", 120, warnings);

    next.minBedrooms = readIntegerParam(params, "minBedrooms", MAX_BEDROOMS, warnings);
    next.maxBedrooms = readIntegerParam(params, "maxBedrooms", MAX_BEDROOMS, warnings);
    if (
      next.minBedrooms !== null &&
      next.maxBedrooms !== null &&
      next.minBedrooms > next.maxBedrooms
    ) {
      warnings.push("The saved bedroom range was invalid and was removed.");
      next.minBedrooms = null;
      next.maxBedrooms = null;
    }

    var candidates = [];
    params.getAll("amenityIds").forEach(function (raw) {
      clean(raw, 50)
        .split(",")
        .forEach(function (candidate) {
          if (candidate) {
            candidates.push(candidate);
          }
        });
    });
    var seen = {};
    candidates.forEach(function (candidate) {
      if (
        next.amenityIds.length < MAX_AMENITY_IDS &&
        isValidUuid(candidate) &&
        !seen[candidate]
      ) {
        seen[candidate] = true;
        next.amenityIds.push(candidate);
      }
    });
    if (candidates.length > MAX_AMENITY_IDS) {
      warnings.push("Only the first 20 saved amenities were kept.");
    } else if (candidates.length > next.amenityIds.length) {
      warnings.push("Some saved amenity identifiers were invalid and were removed.");
    }

    var rawSort = clean(params.get("sort"), 20);
    if (SORT_LABELS[rawSort]) {
      next.sort = rawSort;
    } else if (LEGACY_SORTS[rawSort]) {
      next.sort = LEGACY_SORTS[rawSort];
    } else if (rawSort) {
      warnings.push("The saved sort order was invalid and was reset to newest.");
    }

    var page = readIntegerParam(params, "page", undefined, warnings);
    if (page !== null) {
      if (page > MAX_PAGE) {
        warnings.push("The saved page number was too large and was reset.");
        next.page = 0;
      } else {
        next.page = page;
      }
    }

    /* V1-compatible links from the homepage and footer. */
    next._legacyType = clean(params.get("type"), 40).toLowerCase();

    warnings.forEach(addWarning);
    return next;
  }

  function canonicalParams() {
    var params = new URLSearchParams();
    if (state.keyword) {
      params.set("keyword", state.keyword);
    }
    /* An unresolved legacy subtype stays in the URL until it is resolved
       against authoritative reference data or explicitly cleared. */
    if (state._legacyType) {
      params.set("type", state._legacyType);
    }
    if (state.categoryId) {
      params.set("categoryId", state.categoryId);
    }
    if (state.subtypeId) {
      params.set("subtypeId", state.subtypeId);
    }
    if (state.listingType) {
      params.set("listingType", state.listingType);
    }
    if (state.minPrice !== null) {
      params.set("minPrice", String(state.minPrice));
    }
    if (state.maxPrice !== null) {
      params.set("maxPrice", String(state.maxPrice));
    }
    if (state.city) {
      params.set("city", state.city);
    }
    if (state.locality) {
      params.set("locality", state.locality);
    }
    if (state.minBedrooms !== null) {
      params.set("minBedrooms", String(state.minBedrooms));
    }
    if (state.maxBedrooms !== null) {
      params.set("maxBedrooms", String(state.maxBedrooms));
    }
    state.amenityIds.forEach(function (id) {
      params.append("amenityIds", id);
    });
    params.set("sort", state.sort);
    params.set("page", String(state.page));
    return params;
  }

  function writeUrl(mode) {
    var query = canonicalParams().toString();
    var url = window.location.pathname + (query ? "?" + query : "") + window.location.hash;
    window.history[mode](null, "", url);
  }

  /* ---------------------------------------------------------- reference data */

  function normalizeReferences(items) {
    if (!Array.isArray(items)) {
      return [];
    }
    return items
      .filter(function (item) {
        return (
          item &&
          typeof item === "object" &&
          isValidUuid(item.id) &&
          typeof item.name === "string" &&
          clean(item.name, 120)
        );
      })
      .map(function (item) {
        return {
          id: item.id.trim(),
          name: clean(item.name, 120),
          categoryId: isValidUuid(item.categoryId) ? item.categoryId.trim() : ""
        };
      });
  }

  function activeCatalogues(keys) {
    if (Array.isArray(keys) && keys.length > 0) {
      return REFERENCE_CATALOGUES.filter(function (entry) {
        return keys.indexOf(entry.key) !== -1;
      });
    }
    return REFERENCE_CATALOGUES;
  }

  function failedCatalogues() {
    return REFERENCE_CATALOGUES.filter(function (entry) {
      var status = references.status[entry.key];
      return status === "failed" || status === "stale";
    });
  }

  function catalogUnavailable(key) {
    return (
      (references.status[key] === "failed" || references.status[key] === "stale") &&
      Array.isArray(references[key]) &&
      references[key].length === 0
    );
  }

  /**
   * Each catalogue settles independently. A failed request never erases data
   * already held in memory, so unrelated filters and a later targeted retry
   * keep working.
   */
  function loadReferences(options) {
    options = options || {};
    if (references.promise) {
      return references.promise;
    }

    var generation = ++referenceGeneration;
    var catalogues = activeCatalogues(options.keys);
    catalogues.forEach(function (entry) {
      references.status[entry.key] = "loading";
    });
    renderReferenceRetryState();

    var tasks = catalogues.map(function (entry) {
      return api[entry.loader]().then(
        function (items) { return { ok: true, key: entry.key, items: items }; },
        function (error) { return { ok: false, key: entry.key, error: error }; }
      );
    });

    var ownPromise = Promise.allSettled(tasks).then(function (results) {
      /* A superseded catalogue generation must never overwrite reference data
         or user state established by a newer request. */
      if (generation !== referenceGeneration) {
        return false;
      }

      var unavailable = [];
      var rateLimited = false;
      var rateLimitError = null;

      results.forEach(function (result, index) {
        var outcome = result.status === "fulfilled" ? result.value : {
          ok: false,
          key: catalogues[index].key,
          error: result.reason
        };

        if (!outcome) {
          return;
        }
        if (outcome.ok) {
          references[outcome.key] = normalizeReferences(outcome.items);
          references.status[outcome.key] = "ready";
          return;
        }

        if (isRateLimit(outcome.error)) {
          rateLimited = true;
          if (!rateLimitError) {
            rateLimitError = outcome.error;
          }
        }
        if (Array.isArray(references[outcome.key]) && references[outcome.key].length > 0) {
          references.status[outcome.key] = "stale";
          unavailable.push(outcome.key + " (retained)");
        } else {
          references.status[outcome.key] = "failed";
          unavailable.push(outcome.key);
        }
      });

      references.loaded = true;
      references.failed = failedCatalogues().length > 0;

      if (unavailable.length > 0) {
        addWarning(
          "Some reference lists are unavailable (" + unavailable.join(", ") +
          "). Other filters still work; use the retry action when available."
        );
      }
      if (rateLimited) {
        addWarning("The request limit was reached while loading filter lists.");
      }

      if (rateLimited) {
        beginCooldown(rateLimitError, "reference");
      }
      renderReferenceRetryState();
      if (references.promise === ownPromise) {
        references.promise = null;
      }
      return rateLimited;
    });

    references.promise = ownPromise;
    return references.promise;
  }

  function findReference(list, id) {
    if (!id) {
      return null;
    }
    for (var index = 0; index < list.length; index += 1) {
      if (list[index].id === id) {
        return list[index];
      }
    }
    return null;
  }

  function normalizedName(value) {
    return clean(value, 120).toLowerCase().replace(/[^a-z0-9]/g, "");
  }

  function applyReferencesToState() {
    if (!references.loaded) {
      return;
    }

    var legacyType = state._legacyType;
    if (legacyType) {
      /* Only authoritative, successfully loaded subtype data may resolve a
         legacy criterion. A stale retained list is not authoritative. */
      if (references.status.subtypes !== "ready" || catalogUnavailable("subtypes")) {
        state._legacyUnknown = false;
        addWarning(
          "The saved property type '" + legacyType +
          "' cannot be resolved because the subtype list is unavailable. No search was run."
        );
        return;
      }
    }

    if (catalogUnavailable("categories")) {
      if (state.categoryId) {
        addWarning("The saved category was kept and will be checked when the category list is available.");
      }
    } else if (state.categoryId && !findReference(references.categories, state.categoryId)) {
      addWarning("The saved category was not recognised and was removed.");
      state.categoryId = "";
    }

    if (catalogUnavailable("subtypes")) {
      if (state.subtypeId) {
        addWarning("The saved subtype was kept and will be checked when the subtype list is available.");
      }
    } else if (state.subtypeId) {
      var subtype = findReference(references.subtypes, state.subtypeId);
      if (!subtype) {
        addWarning("The saved subtype was not recognised and was removed.");
        state.subtypeId = "";
      } else if (state.categoryId && subtype.categoryId !== state.categoryId) {
        addWarning("The saved subtype does not belong to the saved category and was removed.");
        state.subtypeId = "";
      }
    }

    if (catalogUnavailable("amenities")) {
      if (state.amenityIds.length > 0) {
        addWarning("Saved amenities were kept and will be checked when the amenity list is available.");
      }
    } else {
      var before = state.amenityIds.length;
      state.amenityIds = state.amenityIds.filter(function (id) {
        return Boolean(findReference(references.amenities, id));
      });
      if (state.amenityIds.length < before) {
        addWarning("Saved amenities that are no longer available were removed.");
      }
    }

    if (legacyType) {
      /* An explicit canonical subtype selected by the user wins over the
         legacy alias; never let a late catalogue response undo that choice. */
      if (state.subtypeId) {
        addWarning("The saved property type was replaced by the selected subtype.");
        delete state._legacyType;
        state._legacyUnknown = false;
        legacyType = "";
      }
    }

    if (legacyType) {
      var wanted = LEGACY_TYPE_SYNONYMS[legacyType] || legacyType;
      var match = null;
      for (var index = 0; index < references.subtypes.length; index += 1) {
        var candidate = references.subtypes[index];
        if (normalizedName(candidate.name) === normalizedName(wanted)) {
          match = candidate;
          break;
        }
      }
      if (!match) {
        state._legacyUnknown = true;
        addWarning(
          "The saved property type '" + legacyType +
          "' is not recognised. Clear it or choose a subtype to continue."
        );
        return;
      }
      if (state.categoryId && match.categoryId !== state.categoryId) {
        state._legacyUnknown = true;
        addWarning(
          "The saved property type '" + legacyType +
          "' does not belong to the saved category. Clear it or choose a subtype to continue."
        );
        return;
      }
      state.subtypeId = match.id;
      if (!state.categoryId && match.categoryId) {
        state.categoryId = match.categoryId;
      }
      delete state._legacyType;
      state._legacyUnknown = false;
    }
    if (isCommercial(state.categoryId, state.subtypeId) &&
        (state.minBedrooms !== null || state.maxBedrooms !== null)) {
      state.minBedrooms = null;
      state.maxBedrooms = null;
      addWarning("Bedroom filters were cleared because they apply to residential properties.");
    }
  }

  /* ---------------------------------------------------------- form controls */

  function appendOption(select, text, value) {
    var option = new Option(text, value);
    select.appendChild(option);
    return option;
  }

  function unavailableOption(select, label) {
    var option = appendOption(select, label, "");
    option.disabled = true;
    select.value = "";
  }

  function renderCategories() {
    var select = elements.category;
    select.replaceChildren();
    appendOption(select, "All categories", "");

    if (references.status.categories === "loading") {
      unavailableOption(select, "Loading categories…");
    } else if (catalogUnavailable("categories")) {
      unavailableOption(select, "Categories unavailable");
    } else {
      references.categories.forEach(function (item) {
        appendOption(select, item.name, item.id);
      });
    }

    select.value = findReference(references.categories, state.categoryId) ? state.categoryId : "";
  }

  function renderSubtypes(categoryId) {
    var select = elements.subtype;
    var selectedCategory = categoryId === undefined ? state.categoryId : categoryId;
    select.replaceChildren();
    appendOption(select, "All subtypes", "");

    if (references.status.subtypes === "loading") {
      unavailableOption(select, "Loading subtypes…");
    } else if (catalogUnavailable("subtypes")) {
      unavailableOption(select, "Subtypes unavailable");
    } else {
      references.subtypes
        .filter(function (item) {
          return !selectedCategory || item.categoryId === selectedCategory;
        })
        .forEach(function (item) {
          appendOption(select, item.name, item.id);
        });
    }

    var wanted = state.subtypeId;
    select.value = wanted && Array.from(select.options).some(function (option) {
      return option.value === wanted;
    }) ? wanted : "";
    updateBedroomFields();
  }

  function isCommercial(categoryId, subtypeId) {
    var subtype = findReference(references.subtypes, subtypeId);
    var category = findReference(references.categories, categoryId || (subtype && subtype.categoryId));
    return Boolean(category && normalizedName(category.name) === "commercial");
  }

  function updateBedroomFields() {
    var commercial = isCommercial(elements.category.value, elements.subtype.value);
    elements.bedroomFields.forEach(function (field) { field.hidden = commercial; });
    [elements.minBedrooms, elements.maxBedrooms].forEach(function (field) {
      field.disabled = commercial;
      if (commercial) field.value = "";
    });
  }

  function enforceAmenityCap() {
    if (!elements.amenities) {
      return;
    }
    var inputs = Array.from(
      elements.amenities.querySelectorAll('input[name="amenityIds"]')
    );
    var atCap = inputs.filter(function (input) {
      return input.checked;
    }).length >= MAX_AMENITY_IDS;
    inputs.forEach(function (input) {
      if (!input.checked) {
        input.disabled = atCap;
      }
    });
  }

  function updateAmenityCount() {
    if (!elements.amenityCount || !elements.amenities) {
      return;
    }
    var count = elements.amenities.querySelectorAll('input[name="amenityIds"]:checked').length;
    elements.amenityCount.textContent = "(" + count + " selected)";
  }

  function renderAmenities() {
    var container = elements.amenities;
    container.replaceChildren();

    if (references.status.amenities === "loading") {
      container.appendChild(el("span", "text-muted small", "Loading amenities…"));
      updateAmenityCount();
      return;
    }
    if (catalogUnavailable("amenities")) {
      container.appendChild(el("span", "text-muted small", "Amenities unavailable."));
      updateAmenityCount();
      return;
    }
    if (references.amenities.length === 0) {
      container.appendChild(el("span", "text-muted small", "No amenities are available."));
      updateAmenityCount();
      return;
    }

    references.amenities.forEach(function (item) {
      var label = el("label", "ev-amenity-filter__option");
      var checkbox = document.createElement("input");
      checkbox.type = "checkbox";
      checkbox.name = "amenityIds";
      checkbox.value = item.id;
      checkbox.checked = state.amenityIds.indexOf(item.id) !== -1;
      checkbox.addEventListener("change", function () {
        if (checkbox.checked) {
          var checked = Array.from(
            container.querySelectorAll('input[name="amenityIds"]:checked')
          );
          if (checked.length > MAX_AMENITY_IDS) {
            checkbox.checked = false;
            pendingWarning = "Select no more than 20 amenities.";
            renderFilterNotice();
          }
        }
        enforceAmenityCap();
        updateAmenityCount();
        applyFormChanges();
      });
      label.appendChild(checkbox);
      label.appendChild(el("span", null, item.name));
      container.appendChild(label);
    });

    enforceAmenityCap();
    updateAmenityCount();
  }

  function setField(id, value) {
    if (elements[id]) {
      elements[id].value = value === null || value === undefined ? "" : String(value);
    }
  }

  function populateForm() {
    renderCategories();
    renderSubtypes(state.categoryId);
    renderAmenities();

    setField("keyword", state.keyword);
    setField("listingType", state.listingType);
    setField("sort", SORTS.indexOf(state.sort) === -1 ? "newest" : state.sort);
    setField("minPrice", state.minPrice);
    setField("maxPrice", state.maxPrice);
    setField("city", state.city);
    setField("locality", state.locality);
    setField("minBedrooms", elements.minBedrooms.disabled ? null : state.minBedrooms);
    setField("maxBedrooms", elements.maxBedrooms.disabled ? null : state.maxBedrooms);
  }

  function activeFilterItems() {
    var items = [];

    function add(key, label, value) {
      if (value !== null && value !== undefined && String(value) !== "") {
        items.push({ key: key, label: label, value: String(value) });
      }
    }

    add("keyword", "Keyword", state.keyword);
    if (state._legacyType) {
      add(
        "legacyType",
        state._legacyUnknown ? "Unrecognised property type" : "Property type (pending)",
        state._legacyType
      );
    }
    var category = findReference(references.categories, state.categoryId);
    add("categoryId", "Category", category ? category.name : "");
    var subtype = findReference(references.subtypes, state.subtypeId);
    add("subtypeId", "Subtype", subtype ? subtype.name : "");
    add("listingType", "Listing", state.listingType ? CARD.listingTypeLabel(state.listingType) : "");

    if (state.minPrice !== null || state.maxPrice !== null) {
      var price = [
        state.minPrice !== null ? "min " + CARD.formatPrice(state.minPrice) : "",
        state.maxPrice !== null ? "max " + CARD.formatPrice(state.maxPrice) : ""
      ].filter(Boolean).join(" / ");
      add("price", "Price", price);
    }
    add("city", "City", state.city);
    add("locality", "Locality", state.locality);

    if (state.minBedrooms !== null || state.maxBedrooms !== null) {
      var bedrooms = [
        state.minBedrooms !== null ? "min " + state.minBedrooms : "",
        state.maxBedrooms !== null ? "max " + state.maxBedrooms : ""
      ].filter(Boolean).join(" / ");
      add("bedrooms", "Bedrooms", bedrooms);
    }

    state.amenityIds.forEach(function (id) {
      var amenity = findReference(references.amenities, id);
      add("amenityId:" + id, "Amenity", amenity ? amenity.name : "Unavailable amenity");
    });

    if (state.sort !== "newest") {
      add("sort", "Sort", SORT_LABELS[state.sort]);
    }
    return items;
  }

  function removeFilterChip(key) {
    cancelKeywordTimer();
    if (key.indexOf("amenityId:") === 0) {
      var id = key.slice("amenityId:".length);
      state.amenityIds = state.amenityIds.filter(function (item) { return item !== id; });
    } else if (key === "price") {
      state.minPrice = null;
      state.maxPrice = null;
    } else if (key === "bedrooms") {
      state.minBedrooms = null;
      state.maxBedrooms = null;
    } else if (key === "categoryId") {
      state.categoryId = "";
      state.subtypeId = "";
    } else if (key === "sort") {
      state.sort = "newest";
    } else if (key === "legacyType") {
      delete state._legacyType;
      state._legacyUnknown = false;
    } else if (Object.prototype.hasOwnProperty.call(state, key)) {
      state[key] = "";
    }

    state.page = 0;
    pendingWarning = "";
    renderFilterNotice();
    clearFieldValidation();
    populateForm();
    renderActiveFilters();
    load({ historyMode: "pushState" });
  }

  function renderActiveFilters() {
    if (!elements.activeFilters) {
      return;
    }
    var items = activeFilterItems();
    var advancedCount = items.filter(function (item) {
      return item.key !== "keyword" && item.key !== "sort";
    }).length;
    elements.advancedCount.textContent = String(advancedCount);
    elements.advancedCount.hidden = !advancedCount;
    elements.activeGroup.hidden = !items.length;
    elements.activeFilters.replaceChildren();

    items.forEach(function (item) {
      var chip = el("li", "ev-active-filter", item.label + ": " + item.value);
      var remove = el("button", null, "\u00D7");
      remove.type = "button";
      remove.setAttribute("aria-label", "Remove " + item.label + " filter: " + item.value);
      remove.addEventListener("click", function () {
        var index = Array.from(elements.activeFilters.children).indexOf(chip);
        removeFilterChip(item.key);
        var remaining = elements.activeFilters.querySelectorAll("button");
        (remaining[Math.min(index, remaining.length - 1)] || elements.filterToggle).focus();
      });
      chip.appendChild(remove);
      elements.activeFilters.appendChild(chip);
    });
  }

  function readNumberField(field, label, integer, maximum) {
    var raw = clean(field && !field.disabled ? field.value : "", 40);
    if (!raw) {
      return { value: null, error: "" };
    }
    var number = Number(raw);
    if (
      !isFinite(number) ||
      number < 0 ||
      (integer && !Number.isInteger(number)) ||
      (maximum && number > maximum)
    ) {
      return { value: null, error: label + " must be a valid non-negative number." };
    }
    return { value: number, error: "" };
  }

  function valuesFromForm() {
    var errors = [];
    var warnings = [];

    var keyword = clean(elements.keyword.value, MAX_KEYWORD_LENGTH);
    if (clean(elements.keyword.value).length > keyword.length) {
      warnings.push("Keyword was shortened to 100 characters.");
    }

    var minPrice = readNumberField(elements.minPrice, "Minimum price", false);
    var maxPrice = readNumberField(elements.maxPrice, "Maximum price", false);
    var minBedrooms = readNumberField(elements.minBedrooms, "Minimum bedrooms", true, MAX_BEDROOMS);
    var maxBedrooms = readNumberField(elements.maxBedrooms, "Maximum bedrooms", true, MAX_BEDROOMS);

    [minPrice, maxPrice, minBedrooms, maxBedrooms].forEach(function (result) {
      if (result.error) {
        errors.push(result.error);
      }
    });

    var priceRangeError = "";
    var bedroomRangeError = "";
    if (
      minPrice.value !== null &&
      maxPrice.value !== null &&
      minPrice.value > maxPrice.value
    ) {
      priceRangeError = "Minimum price must not exceed maximum price.";
      errors.push(priceRangeError);
    }
    if (
      minBedrooms.value !== null &&
      maxBedrooms.value !== null &&
      minBedrooms.value > maxBedrooms.value
    ) {
      bedroomRangeError = "Minimum bedrooms must not exceed maximum bedrooms.";
      errors.push(bedroomRangeError);
    }

    setRangeValidation(
      elements.minPrice,
      elements.maxPrice,
      elements.priceError,
      minPrice,
      maxPrice,
      priceRangeError
    );
    setRangeValidation(
      elements.minBedrooms,
      elements.maxBedrooms,
      elements.bedroomsError,
      minBedrooms,
      maxBedrooms,
      bedroomRangeError
    );

    var city = clean(elements.city.value, 100);
    var locality = clean(elements.locality.value, 120);
    var listingType = clean(elements.listingType.value, 20).toUpperCase();
    var sort = clean(elements.sort.value, 20);
    if (SORTS.indexOf(sort) === -1) {
      sort = "newest";
    }

    var amenityIds = Array.from(
      elements.amenities.querySelectorAll('input[name="amenityIds"]:checked')
    ).map(function (input) {
      return input.value;
    });

    if (errors.length) {
      return { errors: errors, warnings: warnings, values: null };
    }
    return {
      errors: [],
      warnings: warnings,
      values: {
        keyword: keyword,
        categoryId: clean(elements.category.value, 50),
        subtypeId: clean(elements.subtype.value, 50),
        listingType: listingType === "SALE" || listingType === "RENT" ? listingType : "",
        minPrice: minPrice.value,
        maxPrice: maxPrice.value,
        city: city,
        locality: locality,
        minBedrooms: minBedrooms.value,
        maxBedrooms: maxBedrooms.value,
        amenityIds: amenityIds.slice(0, MAX_AMENITY_IDS),
        sort: sort
      }
    };
  }

  function cancelKeywordTimer() {
    if (keywordTimer !== null) {
      window.clearTimeout(keywordTimer);
      keywordTimer = null;
    }
  }

  function applyFormChanges() {
    cancelKeywordTimer();
    var parsed = valuesFromForm();
    pendingWarning = parsed.warnings.concat(parsed.errors).join(" ");
    renderFilterNotice();
    if (!parsed.values) {
      return;
    }

    var next = defaultState();
    Object.keys(parsed.values).forEach(function (key) {
      next[key] = parsed.values[key];
    });
    /* Other filter changes during a catalogue outage must not silently drop
       the legacy criterion. An explicit canonical subtype selection does. */
    if (state._legacyType && !next.subtypeId) {
      next._legacyType = state._legacyType;
      next._legacyUnknown = state._legacyUnknown;
    }
    next.page = 0;
    state = next;
    // Criteria changed by user: leave map mode but clear area-bound search so
    // the new criteria are applied globally until the user searches an area.
    if (isMapMode()) {
      clearMapAreaSearch();
    }
    renderActiveFilters();
    load({ historyMode: "pushState" });
  }

  /* ---------------------------------------------------------- request/render */

  function setLoading() {
    elements.loading.hidden = false;
    elements.error.hidden = true;
    elements.empty.hidden = true;
    elements.grid.hidden = true;
    elements.grid.setAttribute("aria-busy", "true");
    elements.pagination.hidden = true;
    elements.count.textContent = "Loading published properties…";
    lastErrorWasRateLimit = false;
    lastErrorWasOffline = false;
    setRetryState(false, "");
    if (elements.clearLegacyType) {
      elements.clearLegacyType.hidden = true;
    }
    if (SKELETONS && typeof SKELETONS.cards === "function") {
      SKELETONS.cards(elements.skeletons, PAGE_SIZE, "col");
    }
    renderReferenceRetryState();
  }

  function showError(message) {
    clearListingSkeleton();
    elements.loading.hidden = true;
    elements.error.hidden = false;
    elements.empty.hidden = true;
    elements.grid.hidden = true;
    elements.grid.setAttribute("aria-busy", "false");
    elements.pagination.hidden = true;
    elements.errorMessage.textContent = message;
    elements.count.textContent = "Property listings unavailable";
    if (elements.clearLegacyType) {
      elements.clearLegacyType.hidden = true;
    }
    renderReferenceRetryState();
  }

  /**
   * A legacy subtype is preserved in URL and state while it is unresolved.
   * No property search is issued in this state: an unrestricted result list
   * would misrepresent the user's request.
   */
  function showLegacyPendingState() {
    var type = state._legacyType;
    var message = state._legacyUnknown
      ? "The saved property type '" + type + "' is not recognised. Clear it or choose a subtype to continue."
      : "The saved property type '" + type + "' cannot be applied because the subtype list is unavailable. No search was run; retry the list or clear this criterion.";

    clearListingSkeleton();
    elements.loading.hidden = true;
    elements.error.hidden = false;
    elements.empty.hidden = true;
    elements.grid.hidden = true;
    elements.pagination.hidden = true;
    elements.grid.setAttribute("aria-busy", "false");
    elements.errorMessage.textContent = message;
    elements.count.textContent = "Property type awaiting reference data";
    if (elements.clearLegacyType) {
      elements.clearLegacyType.hidden = false;
    }
    renderActiveFilters();
    renderReferenceRetryState();
  }

  function renderCount(meta, visible) {
    var total = meta.totalElements;
    if (total === 0 || visible === 0) {
      elements.count.textContent = "No published properties found";
      return;
    }
    var first = meta.page * meta.size + 1;
    var last = Math.min(first + visible - 1, total);
    elements.count.textContent =
      "Showing " +
      first +
      "\u2013" +
      last +
      " of " +
      total +
      (total === 1 ? " published property" : " published properties");
  }

  function renderCards(items) {
    var fragment = document.createDocumentFragment();
    var rendered = 0;

    items.forEach(function (item) {
      var card = CARD.buildCardFromApiSummary(item, { columnClass: "col", lazy: rendered >= 3 });
      if (card) {
        fragment.appendChild(card);
        rendered += 1;
      }
    });

    elements.grid.replaceChildren(fragment);
    refreshFavoriteStatuses(items);
    return rendered;
  }

  function addPageButton(list, label, target, options) {
    var item = el("li", "page-item" + (options.current ? " active" : options.direction ? " ev-pagination__" + options.direction : ""));
    var button = el("button", "page-link", label);
    button.type = "button";

    if (options.ariaLabel) {
      button.setAttribute("aria-label", options.ariaLabel);
    }
    if (options.current) {
      button.setAttribute("aria-current", "page");
    }
    if (options.disabled) {
      item.classList.add("disabled");
      button.disabled = true;
    } else if (!options.current) {
      button.addEventListener("click", function () {
        goToPage(target);
      });
    }
    item.appendChild(button);
    list.appendChild(item);
  }

  function addEllipsis(list) {
    var item = el("li", "page-item disabled");
    var span = el("span", "page-link text-muted", "\u2026");
    span.setAttribute("aria-hidden", "true");
    item.appendChild(span);
    list.appendChild(item);
  }

  function renderPagination(meta) {
    var list = elements.paginationList;
    list.replaceChildren();

    if (meta.totalPages <= 1) {
      elements.pagination.hidden = true;
      return;
    }
    elements.pagination.hidden = false;

    var current = meta.page;
    addPageButton(list, "Previous", current - 1, {
      disabled: !meta.hasPrevious || current <= 0,
      ariaLabel: "Previous page",
      direction: "previous"
    });

    var seen = {};
    var pages = [];
    function addPage(page) {
      if (page >= 0 && page < meta.totalPages && !seen[page]) {
        seen[page] = true;
        pages.push(page);
      }
    }
    addPage(0);
    addPage(meta.totalPages - 1);
    for (var offset = -1; offset <= 1; offset += 1) {
      addPage(current + offset);
    }
    pages.sort(function (a, b) {
      return a - b;
    });

    pages.forEach(function (page, index) {
      if (index > 0 && page - pages[index - 1] > 1) {
        addEllipsis(list);
      }
      addPageButton(list, String(page + 1), page, {
        current: page === current,
        ariaLabel: "Go to page " + (page + 1)
      });
    });

    addPageButton(list, "Next", current + 1, {
      disabled: !meta.hasNext || current >= meta.totalPages - 1,
      ariaLabel: "Next page",
      direction: "next"
    });
  }

  function goToPage(page) {
    if (
      !Number.isInteger(page) ||
      page < 0 ||
      (lastMeta && page >= lastMeta.totalPages)
    ) {
      return;
    }
    state.page = page;
    elements.resultsHeading.focus({ preventScroll: true });
    elements.count.scrollIntoView({ block: "start" });
    load({ historyMode: "pushState" });
  }

  function handleResult(result, sequence) {
    if (sequence !== requestSequence) {
      return;
    }

    var meta = result && result.meta;
    if (!meta || !Number.isInteger(meta.totalElements) || !Number.isInteger(meta.totalPages)) {
      showError("The property API returned an unexpected response. Please try again.");
      return;
    }
    lastMeta = meta;

    if (mapMode !== "map") {
      if (meta.totalElements > 0 && meta.totalPages > 0 && state.page >= meta.totalPages) {
        state.page = meta.totalPages - 1;
        writeUrl("replaceState");
        load();
        return;
      }
      if (meta.totalElements === 0 && state.page !== 0) {
        state.page = 0;
        writeUrl("replaceState");
        load();
        return;
      }
    }

    var items = Array.isArray(result.items) ? result.items : [];
    var visible = renderCards(items);
    clearListingSkeleton();
    elements.grid.setAttribute("aria-busy", "false");
    elements.loading.hidden = true;
    elements.error.hidden = true;

    if (meta.totalElements === 0) {
      elements.grid.hidden = true;
      elements.empty.hidden = false;
      elements.pagination.hidden = true;
      renderCount(meta, 0);
      syncMapFromResult(items, meta);
      return;
    }
    if (visible === 0) {
      showError("Results were returned but could not be displayed. Please try again.");
      return;
    }

    elements.grid.hidden = false;
    elements.empty.hidden = true;
    renderCount(meta, visible);
    renderPagination(meta);
    if (isMapMode() && mapActiveBoundsQuery) {
      setMapStatus("Showing properties in the selected map area.");
    } else if (isMapMode()) {
      setMapStatus("Showing properties for the current filters. Move the map and choose \"Search this area\" to narrow by location.");
    }
    syncMapFromResult(items, meta);
  }

  function load(options) {
    options = options || {};
    /* URL state is written before the guards so a criterion change made
       during a cooldown or a pending legacy resolution is still shareable and
       survives refresh/back-forward while no request is issued. */
    if (options.historyMode) {
      writeUrl(options.historyMode);
    }
    if (state._legacyType) {
      showLegacyPendingState();
      return;
    }
    if (cooldown && cooldown.active()) {
      setRetryState(true, "Waiting for the request limit to reset");
      renderReferenceRetryState();
      return;
    }

    var sequence = ++requestSequence;
    if (activeController) {
      activeController.abort();
    }
    if (favoritesController) {
      favoritesController.abort();
    }
    var controller = new AbortController();
    activeController = controller;
    setLoading();

    if (!api) {
      showError("Property services are unavailable. Please try again.");
      return;
    }

    var criteria = {
      keyword: state.keyword,
      categoryId: state.categoryId,
      subtypeId: state.subtypeId,
      listingType: state.listingType,
      minPrice: state.minPrice,
      maxPrice: state.maxPrice,
      city: state.city,
      locality: state.locality,
      minBedrooms: state.minBedrooms,
      maxBedrooms: state.maxBedrooms,
      amenityIds: state.amenityIds.slice(),
      sort: state.sort,
      page: isMapMode() ? 0 : state.page,
      size: isMapMode() ? MAP_MAX : PAGE_SIZE
    };
    if (isMapMode() && mapActiveBoundsQuery) {
      criteria.minLatitude = mapActiveBoundsQuery.minLatitude;
      criteria.maxLatitude = mapActiveBoundsQuery.maxLatitude;
      criteria.minLongitude = mapActiveBoundsQuery.minLongitude;
      criteria.maxLongitude = mapActiveBoundsQuery.maxLongitude;
    }

    api.listPublishedProperties(criteria, { signal: controller.signal })
      .then(function (result) {
        handleResult(result, sequence);
      })
      .catch(function (error) {
        if (!error || isCancelled(error) || sequence !== requestSequence) {
          return;
        }
        if (isRateLimit(error)) {
          beginCooldown(error, "listing");
        }
        lastErrorWasOffline = Boolean(
          api && typeof api.isOfflineHint === "function" && api.isOfflineHint()
        );
        showError(describe(error));
      });
  }

  /* -------------------------------------------------------------- lifecycle */

  function resetAll() {
    cancelKeywordTimer();
    pendingWarning = "";
    renderFilterNotice();
    state = defaultState();
    lastMeta = null;
    clearFieldValidation();
    if (isMapMode()) {
      clearMapAreaSearch();
    }
    populateForm();
    renderActiveFilters();
    load({ historyMode: "pushState" });
  }

  function prepareAndLoad(options) {
    options = options || {};
    return loadReferences({ keys: options.keys })
      .then(function () {
        applyReferencesToState();
        renderFilterNotice();
        populateForm();
        renderActiveFilters();
        writeUrl("replaceState");
        renderReferenceRetryState();
        load();
      });
  }

  function start() {
    waitForPublicApi()
      .then(function (client) {
        api = client;
        ensureCooldown();
        return prepareAndLoad();
      })
      .catch(function () {
        showError("Property services are unavailable. Please try again.");
      });
  }

  function retryReferences() {
    var failed = failedCatalogues();
    if (!api || failed.length === 0) {
      return;
    }
    if (cooldown && cooldown.active()) {
      renderReferenceRetryState();
      return;
    }

    references.promise = null;
    references.loaded = false;
    references.failed = false;
    failed.forEach(function (entry) {
      references.status[entry.key] = "loading";
    });
    renderReferenceRetryState();
    prepareAndLoad({ keys: failed.map(function (entry) { return entry.key; }) });
  }

  function retry() {
    if (!api) {
      start();
      return;
    }
    if (cooldown && cooldown.active()) {
      renderReferenceRetryState();
      return;
    }
    if (failedCatalogues().length > 0) {
      retryReferences();
      return;
    }
    load();
  }

  function wireForm() {
    elements.filterToggle.addEventListener("click", function () {
      var open = elements.filterToggle.getAttribute("aria-expanded") === "false";
      elements.filterToggle.setAttribute("aria-expanded", String(open));
      elements.advancedFilters.inert = !open;
    });

    elements.advancedFilters.addEventListener("keydown", function (event) {
      if (event.key === "Escape" && !event.defaultPrevented) {
        elements.filterToggle.click();
        elements.filterToggle.focus();
      }
    });

    elements.form.addEventListener("submit", function (event) {
      event.preventDefault();
      applyFormChanges();
      if (!elements.advancedFilters.inert &&
          !elements.form.querySelector("[aria-invalid=true]")) {
        elements.filterToggle.click();
        elements.filterToggle.focus();
      }
    });

    elements.keyword.addEventListener("input", function () {
      cancelKeywordTimer();
      keywordTimer = window.setTimeout(applyFormChanges, KEYWORD_DEBOUNCE_MS);
    });

    [
      elements.listingType,
      elements.sort,
      elements.minPrice,
      elements.maxPrice,
      elements.city,
      elements.locality,
      elements.minBedrooms,
      elements.maxBedrooms
    ].forEach(function (field) {
      if (field) {
        field.addEventListener("change", applyFormChanges);
      }
    });

    elements.category.addEventListener("change", function () {
      renderSubtypes(clean(elements.category.value, 50));
      applyFormChanges();
    });
    elements.subtype.addEventListener("change", function () {
      updateBedroomFields();
      applyFormChanges();
    });

    [elements.clear, elements.clearSummary, elements.resetEmpty].forEach(function (button) {
      if (button) {
        button.addEventListener("click", function () {
          resetAll();
          if (button === elements.clearSummary || button === elements.resetEmpty) {
            elements.filterToggle.focus();
          }
        });
      }
    });

    elements.retry.addEventListener("click", retry);
    if (elements.referenceRetry) {
      elements.referenceRetry.addEventListener("click", retryReferences);
    }
    if (elements.clearLegacyType) {
      elements.clearLegacyType.addEventListener("click", function () {
        delete state._legacyType;
        state._legacyUnknown = false;
        pendingWarning = "";
        renderFilterNotice();
        renderActiveFilters();
        load({ historyMode: "pushState" });
      });
    }

    if (elements.viewListBtn) {
      elements.viewListBtn.addEventListener("click", function () { setViewMode("list"); });
    }
    if (elements.viewMapBtn) {
      elements.viewMapBtn.addEventListener("click", function () { setViewMode("map"); });
    }
    if (elements.mapSearchAreaBtn) {
      elements.mapSearchAreaBtn.addEventListener("click", function () { searchThisArea(); });
    }
    if (elements.mapRetryBtn) {
      elements.mapRetryBtn.addEventListener("click", function () {
        if (mapController) { try { mapController.destroy(); } catch (_e) {} mapController = null; mapReady = false; }
        hideMapOverlay();
        ensureMap();
      });
    }
    if (elements.mapUseLocationBtn) {
      elements.mapUseLocationBtn.addEventListener("click", function () { useMyLocation(); });
    }

    window.addEventListener("offline", function () {
      lastErrorWasOffline = true;
      requestSequence += 1;
      if (activeController) {
        activeController.abort();
        activeController = null;
      }
      showError(
        api && typeof api.describeApiFailure === "function"
          ? api.describeApiFailure({ code: "OFFLINE" }, { offlineHint: true })
          : "You appear to be offline. Your search criteria are preserved; reconnect and try again."
      );
    });

    window.addEventListener("online", function () {
      if (!lastErrorWasOffline) {
        return;
      }
      lastErrorWasOffline = false;
      if (elements.error && !elements.error.hidden) {
        retry();
      }
    });

    window.addEventListener("popstate", function () {
      cancelKeywordTimer();
      pendingWarning = "";
      state = readUrlState();
      clearFieldValidation();
      if (!references.loaded) {
        start();
        return;
      }
      applyReferencesToState();
      renderFilterNotice();
      populateForm();
      renderActiveFilters();
      load();
    });
  }

  function init() {
    elements = {
      form: document.getElementById("propertyFilters"),
      keyword: document.getElementById("filterSearch"),
      category: document.getElementById("filterCategory"),
      subtype: document.getElementById("filterSubtype"),
      listingType: document.getElementById("filterListingType"),
      sort: document.getElementById("filterSort"),
      minPrice: document.getElementById("filterMinPrice"),
      maxPrice: document.getElementById("filterMaxPrice"),
      city: document.getElementById("filterCity"),
      locality: document.getElementById("filterLocality"),
      minBedrooms: document.getElementById("filterMinBedrooms"),
      maxBedrooms: document.getElementById("filterMaxBedrooms"),
      amenities: document.getElementById("filterAmenities"),
      amenityCount: document.getElementById("amenityCount"),
      priceError: document.getElementById("filterPriceError"),
      bedroomsError: document.getElementById("filterBedroomsError"),
      filterNotice: document.getElementById("filterNotice"),
      referenceRetry: document.getElementById("retryReferences"),
      activeFilters: document.getElementById("activeFilterChips"),
      clear: document.getElementById("clearFilters"),
      clearSummary: document.getElementById("clearSummaryFilters"),
      resetEmpty: document.getElementById("resetEmptyFilters"),
      activeGroup: document.getElementById("discoveryActive"),
      advancedCount: document.getElementById("advancedFilterCount"),
      advancedFilters: document.getElementById("advancedFilters"),
      filterToggle: document.getElementById("filterToggle"),
      resultsHeading: document.getElementById("propertyResultsHeading"),
      bedroomFields: document.querySelectorAll("[data-bedroom-filter]"),
      count: document.getElementById("resultsCount"),
      loading: document.getElementById("loadingState"),
      skeletons: document.getElementById("listingSkeletons"),
      error: document.getElementById("errorState"),
      errorMessage: document.getElementById("errorMessage"),
      retry: document.getElementById("retryLoad"),
      clearLegacyType: document.getElementById("clearLegacyType"),
      grid: document.getElementById("propertyGrid"),
      empty: document.getElementById("emptyResults"),
      pagination: document.getElementById("propertyPagination"),
      paginationList: document.getElementById("paginationList"),
      layout: document.getElementById("discoveryLayout"),
      listPanel: document.getElementById("discoveryListPanel"),
      mapPanel: document.getElementById("discoveryMapPanel"),
      mapCanvas: document.getElementById("discoveryMap"),
      mapStatus: document.getElementById("mapStatus"),
      mapSearchAreaBtn: document.getElementById("mapSearchAreaBtn"),
      mapUseLocationBtn: document.getElementById("mapUseLocationBtn"),
      mapOverlay: document.getElementById("mapOverlay"),
      mapOverlayTitle: document.getElementById("mapOverlayTitle"),
      mapOverlayMessage: document.getElementById("mapOverlayMessage"),
      mapRetryBtn: document.getElementById("mapRetryBtn"),
      mapResultNote: document.getElementById("mapResultNote"),
      viewListBtn: document.getElementById("viewListBtn"),
      viewMapBtn: document.getElementById("viewMapBtn")
    };

    if (!elements.form || !elements.grid || !elements.keyword) {
      return;
    }

    pendingWarning = "";
    state = readUrlState();
    renderFilterNotice();
    populateForm();
    renderActiveFilters();
    wireForm();
    renderReferenceRetryState();
    // Map view is opt-in. Keep list default on load/refresh; do not auto-run geolocation.
    setViewMode("list", { reload: false, force: true });
    start();
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init);
  } else {
    init();
  }
})();
