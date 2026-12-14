import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const read = path => readFile(new URL(path, import.meta.url), "utf8");
const [styles, sharedStyles, page, entry, properties, profile, home, detail, favorites] = await Promise.all([
  read("../assets/css/compare-agent.css"), read("../assets/css/discovery-engagement.css"),
  read("../assets/js/discovery/compare-page.js"), read("../assets/js/discovery/compare-entry.js"),
  read("../properties.html"), read("../agent-profile.html"), read("../index.html"),
  read("../property-details.html"), read("../favorites.html")
]);

test("comparison matrix keeps semantic rows while removing the enclosing spreadsheet treatment", () => {
  assert.match(page, /scope: "row"/);
  assert.match(page, /scope: "colgroup"/);
  assert.match(page, /Property overview/);
  assert.match(page, /Residential details/);
  assert.match(styles, /\.compare-scroll\s*\{[^}]*max-height:\s*none[^}]*overflow-x:\s*auto[^}]*overflow-y:\s*visible/);
  assert.doesNotMatch(styles, /\.compare-scroll\s*\{[^}]*max-height:\s*\d/);
  assert.match(styles, /\.compare-table__corner\s*\{[^}]*background:\s*transparent/);
  assert.match(styles, /\.compare-table__group-row th\s*\{[^}]*background:\s*transparent/);
  assert.match(styles, /\.compare-property__photo\s*\{[^}]*aspect-ratio:\s*16\s*\/\s*10[^}]*max-height:\s*280px/);
  assert.match(styles, /\.compare-property__remove\s*\{[^}]*border:\s*0/);
});

test("horizontal guidance is conditional on real workspace overflow", () => {
  assert.match(page, /scroll\.scrollWidth > scroll\.clientWidth \+ 1/);
  assert.match(page, /hint\.hidden = !needed/);
  assert.match(page, /ResizeObserver\(updateHint\)/);
  assert.match(styles, /\.compare-scroll-hint\[hidden\]\s*\{\s*display:\s*none/);
});

test("one shared persistent tray serves every existing public comparison consumer", () => {
  assert.match(entry, /comparison\.read\(\)/);
  assert.match(entry, /comparison\.write\(\[\]\)/);
  assert.match(entry, /window\.addEventListener\("storage"/);
  assert.match(entry, /counter\.setAttribute\("aria-label"/);
  assert.match(entry, /\$\{ids\.length\}\/\$\{COMPARE_LIMIT\}/);
  assert.match(entry, /\[data-compare-feedback\]/);
  assert.match(entry, /dataset\.compareClear/);
  assert.match(entry, /COMPARE_LIMIT/);
  assert.match(entry, /aria-live/);
  assert.match(sharedStyles, /\.discovery-bar\s*\{[^}]*position:\s*fixed/);
  assert.match(sharedStyles, /prefers-reduced-motion/);
  for (const html of [properties, profile, home, detail, favorites]) {
    assert.match(html, /data-compare-bar/);
    assert.match(html, /compare-entry\.js/);
  }
  assert.match(profile, /data-agent-pagination/);
});

test("comparison actions use a temporary shared status message and preserve compatibility errors", () => {
  assert.match(entry, /toast\.setAttribute\("role", "status"\)/);
  assert.match(entry, /Choose properties with the same listing purpose and category/);
  assert.match(entry, /You can compare up to three properties/);
  assert.match(entry, /Property added to comparison/);
  assert.match(entry, /Property removed from comparison/);
  assert.match(entry, /toastTimer = window\.setTimeout/);
  assert.doesNotMatch(entry, /inlineFeedback/);
});
