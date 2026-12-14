import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const html = await readFile(new URL("../property-details.html", import.meta.url), "utf8");
const css = await readFile(new URL("../assets/css/property-details.css", import.meta.url), "utf8");
const controller = await readFile(new URL("../assets/js/property-details.js", import.meta.url), "utf8");
const gallery = await readFile(new URL("../assets/js/discovery/gallery.js", import.meta.url), "utf8");
const presentation = await readFile(new URL("../assets/js/discovery/property-detail-presentation.js", import.meta.url), "utf8");
const carousel = await readFile(new URL("../assets/js/property-carousel.js", import.meta.url), "utf8");

test("Property Details uses the editorial gallery, identity and contact composition", () => {
  assert.match(html, /property-detail__identity/);
  assert.match(html, /property-gallery__main/);
  assert.match(html, /data-gallery-open/);
  assert.match(html, /property-detail__body/);
  assert.match(html, /property-agent-panel/);
  assert.match(html, /id="inquirySection"/);
  assert.match(css, /\.property-detail__identity\s*\{/);
  assert.match(css, /\.property-detail__body\s*\{[^}]*grid-template-columns/);
  assert.match(css, /\.property-detail__aside\.is-sticky-eligible\s*\{[^}]*position:\s*sticky/);
  assert.match(presentation, /contactColumn\.getBoundingClientRect\(\)\.height <= available/);
  assert.match(css, /@media \(max-width: 575\.98px\)/);
  assert.match(presentation, /window\.innerHeight - navHeight - 36/);
});

test("Detail presentation uses existing property contracts and omits empty optional sections", () => {
  assert.match(controller, /detail\.residentialDetails/);
  assert.match(controller, /detail\.commercialDetails/);
  assert.match(controller, /detail\.primaryAgent/);
  assert.match(controller, /section\.hidden = !text\(property\.description\)/);
  assert.match(controller, /section\.hidden = amenities\.length === 0/);
  assert.match(controller, /getPublishedDetail\(id/);
  assert.match(controller, /listPublishedImages\(id/);
  assert.match(controller, /getRelatedProperties\(id/);
});

test("Property gallery and related rail reuse the existing accessible controllers", () => {
  assert.match(gallery, /dialog\.showModal\(\)/);
  assert.match(gallery, /dialog\.addEventListener\("close"/);
  assert.match(gallery, /event\.key !== "ArrowLeft"/);
  assert.match(gallery, /pointerType === "touch"/);
  assert.match(html, /src="\/assets\/js\/property-carousel\.js"/);
  assert.match(html, /class="property-track" data-property-track id="relatedGrid"/);
  assert.match(carousel, /mountPropertyCarousel/);
});
