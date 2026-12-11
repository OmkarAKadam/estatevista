/**
 * Pure coordinate/bounds helpers for Stage 4.2 map features.
 * No browser-map dependency so it can be unit-tested in Node.
 */
export const MAX_FRACTION_DIGITS = 7;
export const MAX_MAP_SIZE = 100;
export const DEFAULT_CENTER = [78.9629, 22.5937]; // [lng,lat]
export const DEFAULT_ZOOM = 4.2;
export const INDIA_BOUNDS = [[68.0, 6.0], [97.5, 36.2]];

export function isFiniteNumber(value) {
  return typeof value === "number" && Number.isFinite(value);
}

export function toNumber(value) {
  if (value === null || value === undefined || value === "") return null;
  if (typeof value === "number") return Number.isFinite(value) ? value : null;
  const text = String(value).trim();
  if (!text || !/^-?\d+(\.\d+)?$/.test(text)) return null;
  const n = Number(text);
  return Number.isFinite(n) ? n : null;
}

export function roundCoord(value) {
  const factor = 10 ** MAX_FRACTION_DIGITS;
  return Math.round(value * factor) / factor;
}

export function normalizeCoordinatePair(latRaw, lngRaw) {
  const latitude = toNumber(latRaw);
  const longitude = toNumber(lngRaw);
  if (latitude === null || longitude === null) return { ok: false, reason: "invalid" };
  if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
    return { ok: false, reason: "range" };
  }
  const lat = roundCoord(latitude);
  const lng = roundCoord(longitude);
  return { ok: true, latitude: lat === 0 ? 0 : lat, longitude: lng === 0 ? 0 : lng };
}

export function hasCoordinates(obj) {
  if (!obj || typeof obj !== "object") return false;
  return isFiniteNumber(obj.latitude) && isFiniteNumber(obj.longitude);
}

export function formatCoord(value) {
  if (!isFiniteNumber(value)) return "";
  const fixed = value.toFixed(MAX_FRACTION_DIGITS);
  if (!fixed.includes(".")) return fixed;
  return fixed.replace(/(\.\d*?[1-9])0+$/, "$1").replace(/\.0+$/, "");
}

export function normalizeBoundsObject(raw) {
  // raw: {minLatitude,maxLatitude,minLongitude,maxLongitude,crossesAntimeridian,world}
  if (!raw) return null;
  let minLat = Number(raw.minLatitude);
  let maxLat = Number(raw.maxLatitude);
  let minLng = Number(raw.minLongitude);
  let maxLng = Number(raw.maxLongitude);
  if (![minLat,maxLat,minLng,maxLng].every(Number.isFinite)) return null;
  minLat = Math.max(-90, Math.min(90, minLat));
  maxLat = Math.max(-90, Math.min(90, maxLat));
  const normLng = (v) => {
    let x = v;
    while (x > 180) x -= 360;
    while (x < -180) x += 360;
    return x;
  };
  if ((maxLng - minLng) >= 360) {
    return { minLatitude: -90, maxLatitude: 90, minLongitude: -180, maxLongitude: 180, crossesAntimeridian: false, world: true };
  }
  const west = normLng(minLng);
  const east = normLng(maxLng);
  const crosses = west > east;
  return {
    minLatitude: roundCoord(minLat),
    maxLatitude: roundCoord(maxLat),
    minLongitude: roundCoord(west),
    maxLongitude: roundCoord(east),
    crossesAntimeridian: crosses,
    world: false
  };
}

export function boundsToQueryFromObject(raw) {
  const n = normalizeBoundsObject(raw);
  if (!n) return { ok: false, reason: "invalid" };
  if (n.world) {
    return { ok: true, params: { minLatitude: -90, maxLatitude: 90, minLongitude: -180, maxLongitude: 180 }, normalized: n };
  }
  if (n.crossesAntimeridian) {
    return { ok: false, reason: "antimeridian", normalized: n };
  }
  if (n.minLatitude > n.maxLatitude || n.minLongitude > n.maxLongitude) {
    return { ok: false, reason: "inverted", normalized: n };
  }
  return {
    ok: true,
    params: {
      minLatitude: n.minLatitude,
      maxLatitude: n.maxLatitude,
      minLongitude: n.minLongitude,
      maxLongitude: n.maxLongitude
    },
    normalized: n
  };
}

export function validateBoundsParams(params) {
  if (!params || typeof params !== "object") return { ok: true, params: null };
  const keys = ["minLatitude","maxLatitude","minLongitude","maxLongitude"];
  const present = keys.filter((k) => params[k] !== undefined && params[k] !== null && params[k] !== "");
  if (present.length === 0) return { ok: true, params: null };
  if (present.length !== keys.length) return { ok: false, reason: "partial" };
  const out = {};
  for (const k of keys) {
    const n = toNumber(params[k]);
    if (n === null) return { ok: false, reason: "invalid" };
    out[k] = n;
  }
  if (out.minLatitude < -90 || out.maxLatitude > 90 || out.minLatitude > out.maxLatitude) return { ok: false, reason: "latitude" };
  if (out.minLongitude < -180 || out.maxLongitude > 180 || out.minLongitude > out.maxLongitude) return { ok: false, reason: "longitude" };
  return { ok: true, params: out };
}
