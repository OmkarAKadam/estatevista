import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const read = path => readFile(new URL(path, import.meta.url), "utf8");
const [compareHtml, profileHtml, styles, comparison, agent, carousel] = await Promise.all([
  read("../compare.html"), read("../agent-profile.html"), read("../assets/css/compare-agent.css"),
  read("../assets/js/discovery/compare-page.js"), read("../assets/js/workflows/agent-profile.js"),
  read("../assets/js/property-carousel.js")
]);

test("C.4 comparison page uses the editorial decision workspace and keeps catalogue routes", () => {
  assert.match(compareHtml, /Your property shortlist/);
  assert.match(compareHtml, /Compare your options\./);
  assert.match(compareHtml, /data-comparison-count/);
  assert.match(compareHtml, /data-clear-comparison/);
  assert.match(compareHtml, /href="\/properties\.html"/);
  assert.match(comparison, /compatible\(item, result\.value\)/);
  assert.match(comparison, /COMPARE_LIMIT|up to 3/);
  assert.match(comparison, /data-comparison-status/);
});

test("Comparison rows remain semantic, category-specific and handle missing, false and zero values", () => {
  assert.match(comparison, /scope: "row"/);
  assert.match(comparison, /el\("caption", \{ className: "visually-hidden", text: "Comparison of selected properties"/);
  assert.match(comparison, /scope: "colgroup"/);
  assert.match(comparison, /aria-label.: "Side-by-side property comparison"/);
  assert.match(comparison, /property\.category === "RESIDENTIAL"/);
  assert.match(comparison, /property\.category === "COMMERCIAL"/);
  assert.match(comparison, /typeof value === "boolean"/);
  assert.match(comparison, /Number\.isFinite\(value\)/);
  assert.match(comparison, /Not provided/);
  assert.match(comparison, /item\?\.value == null \? missing/);
  assert.match(comparison, /property\.areaValue, property\.areaUnit/);
  assert.doesNotMatch(comparison, /mountPropertyCarousel/);
});

test("Comparison photography and horizontal scrolling have bounded responsive geometry", () => {
  assert.match(styles, /\.compare-property__photo\s*\{[^}]*aspect-ratio:\s*16\s*\/\s*10[^}]*max-height:\s*280px/);
  assert.match(styles, /\.compare-property__photo img\s*\{[^}]*width:\s*100%[^}]*height:\s*100%[^}]*object-fit:\s*cover/);
  assert.match(styles, /\.compare-scroll\s*\{[^}]*max-width:\s*100%[^}]*overflow-x:\s*auto/);
  assert.match(styles, /\.compare-table__attribute\s*\{[^}]*position:\s*sticky/);
  assert.match(styles, /\.compare-table--count-1\s*\{[^}]*min-width:\s*780px/);
  assert.match(styles, /\.compare-scroll:has\(\.compare-table--count-1\)\s*\{ width: fit-content; \}/);
  assert.match(styles, /@media \(max-width: 575\.98px\)/);
  assert.match(styles, /@media \(prefers-reduced-motion: reduce\)/);
});

test("C.5 agent profile uses actual public fields and the approved shared card carousel", () => {
  assert.match(profileHtml, /data-agent-profile/);
  assert.match(profileHtml, /data-agent-listings/);
  assert.match(profileHtml, /src="\/assets\/js\/property-carousel\.js"/);
  assert.match(agent, /data\.displayName/);
  assert.match(agent, /data\.biography/);
  assert.match(agent, /data\.agencyName/);
  assert.match(agent, /data\.serviceArea/);
  assert.match(agent, /data\.businessPhone/);
  assert.match(agent, /data\.businessEmail/);
  assert.match(agent, /EVPropertyCard\.buildCardFromApiSummary/);
  assert.match(agent, /syncCollection/);
  assert.match(agent, /data-agent-retry/);
  assert.match(carousel, /mountCollections/);
  assert.match(carousel, /3500/);
  assert.match(carousel, /aria-label/);
  assert.doesNotMatch(agent, /rating|testimonials|transactions|verified agent/i);
  assert.match(agent, /className: "agent-profile__detail-icon", attributes: \{ "aria-hidden": "true" \}/);
});

test("agent profile reserves its initial profile geometry until real data replaces the skeleton", () => {
  const loaderStart = agent.indexOf("async function load");
  const loader = agent.slice(loaderStart, agent.indexOf("initAuthNavigation();", loaderStart));
  assert.match(profileHtml, /class="agent-profile agent-profile--loading" aria-hidden="true"/);
  assert.doesNotMatch(loader, /status\.textContent = "Loading agent profile[^"]*";\s*profile\.replaceChildren\(\)/);
  assert.match(loader, /listings\.replaceChildren\(\.\.\.cards\)/);
});

test("Agent profile has a bounded portrait, responsive identity and shared property-card rail", () => {
  assert.match(styles, /grid-template-columns:\s*minmax\(260px, \.78fr\) minmax\(0, 1\.22fr\)/);
  assert.match(styles, /\.agent-profile__portrait img\s*\{[^}]*object-fit:\s*cover/);
  assert.match(styles, /\.agent-profile__monogram/);
  assert.match(styles, /\.agent-listings__track\s*\{[^}]*overflow-x:\s*auto/);
  assert.match(styles, /\.agent-listings__track > \.col\s*\{[^}]*flex:\s*0 0 clamp\(260px, 28vw, 350px\)/);
  assert.match(styles, /@media \(max-width: 575\.98px\)/);
});
