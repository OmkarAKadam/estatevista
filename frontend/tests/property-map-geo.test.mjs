import test from "node:test";
import assert from "node:assert/strict";

import {
  DEFAULT_CENTER,
  MAX_MAP_SIZE,
  boundsToQueryFromObject,
  formatCoord,
  hasCoordinates,
  normalizeCoordinatePair,
  roundCoord,
  toNumber,
  validateBoundsParams,
} from "../assets/js/maps/property-map-geo.js";

test("normalizeCoordinatePair accepts valid paired coordinates and rounds to 7 decimals", () => {
  const out = normalizeCoordinatePair("12.97159873", "77.59456274");
  assert.deepEqual(out, { ok: true, latitude: 12.9715987, longitude: 77.5945627 });
});

test("normalizeCoordinatePair rejects missing, invalid, or out-of-range values", () => {
  assert.equal(normalizeCoordinatePair("", "77.5").ok, false);
  assert.equal(normalizeCoordinatePair("12", "").ok, false);
  assert.equal(normalizeCoordinatePair("abc", "77").ok, false);
  assert.equal(normalizeCoordinatePair("91", "77").reason, "range");
  assert.equal(normalizeCoordinatePair("12", "181").reason, "range");
});

test("hasCoordinates requires finite numeric lat/lng pair", () => {
  assert.equal(hasCoordinates({ latitude: 12.9, longitude: 77.6 }), true);
  assert.equal(hasCoordinates({ latitude: 12.9, longitude: null }), false);
  assert.equal(hasCoordinates({ location: { latitude: 12.9, longitude: 77.6 } }), false);
});

test("formatCoord trims trailing zeros without changing value meaning", () => {
  assert.equal(formatCoord(12.97), "12.97");
  assert.equal(formatCoord(12.9700000), "12.97");
  assert.equal(formatCoord(12), "12");
  assert.equal(formatCoord(77.5945627), "77.5945627");
});

test("boundsToQueryFromObject normalizes bounds and rejects antimeridian crossing", () => {
  const ok = boundsToQueryFromObject({ minLatitude: 12.9, maxLatitude: 13.1, minLongitude: 77.5, maxLongitude: 77.7 });
  assert.equal(ok.ok, true);
  assert.deepEqual(ok.params, { minLatitude: 12.9, maxLatitude: 13.1, minLongitude: 77.5, maxLongitude: 77.7 });

  const crossed = boundsToQueryFromObject({ minLatitude: 10, maxLatitude: 20, minLongitude: 170, maxLongitude: -170 });
  assert.equal(crossed.ok, false);
  assert.equal(crossed.reason, "antimeridian");
});

test("boundsToQueryFromObject treats full-world span as whole-world bounds", () => {
  const world = boundsToQueryFromObject({ minLatitude: -85, maxLatitude: 85, minLongitude: -200, maxLongitude: 200 });
  assert.equal(world.ok, true);
  assert.deepEqual(world.params, { minLatitude: -90, maxLatitude: 90, minLongitude: -180, maxLongitude: 180 });
});

test("validateBoundsParams enforces all-or-none and numeric range", () => {
  assert.deepEqual(validateBoundsParams({}), { ok: true, params: null });
  assert.deepEqual(validateBoundsParams({ minLatitude: 1, maxLatitude: 2, minLongitude: 3, maxLongitude: 4 }), {
    ok: true,
    params: { minLatitude: 1, maxLatitude: 2, minLongitude: 3, maxLongitude: 4 }
  });
  assert.equal(validateBoundsParams({ minLatitude: 1, maxLongitude: 2 }).ok, false);
  assert.equal(validateBoundsParams({ minLatitude: 91, maxLatitude: 92, minLongitude: 1, maxLongitude: 2 }).ok, false);
  assert.equal(validateBoundsParams({ minLatitude: 1, maxLatitude: 2, minLongitude: 5, maxLongitude: 4 }).ok, false);
});

test("boundsToQueryFromObject accepts valid geographic bounds", () => {
  const out = boundsToQueryFromObject({ minLatitude: 12.9, maxLatitude: 13.1, minLongitude: 77.5, maxLongitude: 77.7 });
  assert.equal(out.ok, true);
  assert.deepEqual(out.params, { minLatitude: 12.9, maxLatitude: 13.1, minLongitude: 77.5, maxLongitude: 77.7 });
});

test("boundsToQueryFromObject rejects partial geographic bounds", () => {
  assert.equal(validateBoundsParams({ minLatitude: 12.9, maxLongitude: 77.7 }).ok, false);
});

test("boundsToQueryFromObject rejects invalid geographic bounds ranges", () => {
  assert.equal(boundsToQueryFromObject({ minLatitude: 13.1, maxLatitude: 12.9, minLongitude: 77.5, maxLongitude: 77.7 }).ok, false);
});

test("map defaults remain stable for Stage 4.2", () => {
  assert.deepEqual(DEFAULT_CENTER, [78.9629, 22.5937]);
  assert.equal(MAX_MAP_SIZE, 100);
  assert.equal(roundCoord(12.34567894), 12.3456789);
  assert.equal(toNumber(" 77.10 "), 77.1);
  assert.equal(toNumber("not-a-number"), null);
});
