import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const html = readFileSync(new URL("../properties.html", import.meta.url), "utf8");
const css = readFileSync(new URL("../assets/css/discovery.css", import.meta.url), "utf8");
const cards = readFileSync(new URL("../assets/css/components.css", import.meta.url), "utf8");

test("Properties page keeps its compact editorial discovery composition and supported search controls", () => {
  assert.match(html, /PROPERTY DISCOVERY[\s\S]*Find a place that fits your life\./);
  assert.match(html, /id="propertyFilters"/);
  for (const id of ["filterSearch", "filterListingType", "filterMinPrice", "filterMaxPrice", "filterToggle", "filterCategory", "filterSubtype", "filterCity", "filterLocality", "filterMinBedrooms", "filterMaxBedrooms", "filterAmenities", "filterSort"]) {
    assert.equal((html.match(new RegExp(`id="${id}"`, "g")) ?? []).length, 1, `${id} should appear once`);
  }
  assert.match(html, /value="newest"/);
  assert.match(html, /value="oldest"/);
  assert.match(html, /value="price_asc"/);
  assert.match(html, /value="price_desc"/);
});

test("Properties catalogue remains a responsive grid with the shared 4:3 card treatment and map controls", () => {
  assert.match(html, /id="propertyGrid"/);
  assert.match(html, /id="viewListBtn"/);
  assert.match(html, /id="viewMapBtn"/);
  assert.match(html, /id="discoveryMap"/);
  assert.match(html, /id="mapSearchAreaBtn"/);
  assert.match(css, /aspect-ratio:\s*4\s*\/\s*3/);
  assert.match(css, /--discovery-columns:\s*4/);
  assert.doesNotMatch(css, /animation\s*:/i);
  assert.match(cards, /--estate-photo-scale:\s*1\.06;\s*--estate-photo-tint:\s*\.22/);
});

test("C.2 updates preserve the existing shared footer and public header variants", () => {
  assert.match(html, /data-public-header="standard"/);
  assert.match(html, /<footer class="site-footer ev-focus-on-dark" data-public-footer>/);
  assert.match(html, /data-current-year>2026<\/span> EstateVista/);
  assert.match(html, /Back to top <span aria-hidden="true">/);
});
