import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const source = await readFile(new URL("../assets/js/maps/property-map.js", import.meta.url), "utf8");

test("map attribution uses the provider style attribution once", () => {
  assert.match(source, /attributionControl: attributionControl \? \{ compact: true \} : false/);
  assert.match(source, /new maplibregl\.AttributionControl\(\{ compact: true \}\)/);
  assert.doesNotMatch(source, /customAttribution|const ATTRIBUTION/);
});
