import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const html = readFileSync(new URL("../properties.html", import.meta.url), "utf8");
const css = readFileSync(new URL("../assets/css/discovery.css", import.meta.url), "utf8");
const cards = readFileSync(new URL("../assets/css/components.css", import.meta.url), "utf8");
const propertiesJS = readFileSync(new URL("../assets/js/properties.js", import.meta.url), "utf8");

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
  assert.match(css, /container:\s*discovery-list\s*\/\s*inline-size/);
  assert.match(css, /@container discovery-list \(min-width: 680px\)/);
  assert.match(css, /\.discovery-layout\[data-view="map"\] #propertyGrid\s*\{[^}]*grid-template-columns:\s*minmax\(0, 340px\)/);
  assert.match(css, /grid-template-columns:\s*repeat\(2,\s*minmax\(0,\s*330px\)\)/);
  assert.match(css, /grid-template-columns:\s*minmax\(0,\s*1\.08fr\) minmax\(0,\s*\.92fr\)/);
  assert.match(css, /top:\s*calc\(var\(--app-nav-height, 65px\) \+ 18px\)/);
  assert.match(css, /\.discovery \.discovery-grid\.row,\s*\.discovery-panel--contextual \[data-discovery-grid\]\.row \{ width: 100%; margin-inline: 0/);
});

test("catalogue reserves its first result rows with decorative skeleton cards", () => {
  assert.match(html, /<div id="loadingState">/);
  assert.equal((html.match(/class="ev-skeleton ev-skeleton--card"/g) ?? []).length, 6);
  assert.match(html, /id="listingSkeletons" aria-hidden="true"/);
  assert.match(html, /id="propertyGrid" hidden/);
});

test("Primary search panel has a deliberate wide row and responsive intermediate layouts", () => {
  assert.match(css, /\.property-search-toolbar\s*\{[\s\S]*?grid-template-columns:\s*minmax\(14rem,\s*1\.55fr\) minmax\(8\.5rem,\s*\.72fr\) minmax\(15rem,\s*1\.25fr\) max-content max-content/);
  assert.match(css, /\.property-search-toolbar :is\(\.form-control, \.form-select, \.btn\) \{ min-height: 50px; \}/);
  assert.match(css, /@media \(max-width: 1199\.98px\)/);
  assert.match(css, /@media \(max-width: 1199\.98px\) \{\s*\.property-search-toolbar \{ grid-template-columns: minmax\(0, 1\.45fr\) minmax\(8rem, \.75fr\) minmax\(0, 1\.35fr\)/);
  assert.match(css, /@media \(max-width: 991\.98px\)/);
  assert.match(css, /@media \(max-width: 575\.98px\)/);
  assert.match(css, /grid-template-columns:\s*minmax\(5rem,\s*1fr\) auto minmax\(5rem,\s*1fr\)/);
});

test("C.2 updates preserve the existing shared footer and public header variants", () => {
  assert.match(html, /data-public-header="standard"/);
  assert.match(html, /<footer class="site-footer ev-focus-on-dark" data-public-footer data-footer-reveal>/);
  assert.match(html, /data-current-year>2026<\/span> EstateVista/);
  assert.match(html, /Back to top <span aria-hidden="true">/);
});


test("catalogue eagerly loads only its first visible card row", async () => {
  assert.match(propertiesJS, /CARD\.buildCardFromApiSummary\(item, \{ columnClass: "col", lazy: rendered >= 3 \}\)/);
});
