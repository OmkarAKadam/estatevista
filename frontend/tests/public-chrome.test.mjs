import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { publicPages, publicHeader, publicFooter } from "../dev/sync-public-chrome.mjs";

const readPage = (page) => readFile(new URL("../" + page + ".html", import.meta.url), "utf8");
const compactPages = ["login", "register", "account-email", "activate", "404"];

test("public and account entry pages ship synchronized navigation and accessible skip links", async () => {
  for (const page of publicPages) {
    const html = (await readPage(page)).replaceAll("\r\n", "\n");
    assert.ok(html.includes(publicHeader(page)), page + " header is out of sync");
    assert.match(html, /<a class="ev-skip-link" href="#main">/);
    assert.match(html, /<main\b[^>]*id="main"[^>]*tabindex="-1"/);
    assert.match(html, /<body\b[^>]*id="page-top"/);
    assert.match(html, /src="\/?assets\/js\/auth\/auth-init.js"/);
  }
  assert.match(publicHeader("property-details"), /href="\/properties.html" aria-current="page"/);
});

test("stable scrollbar gutters prevent viewport-width shifts when workspace content loads", async () => {
  const css = await readFile(new URL("../assets/css/theme.css", import.meta.url), "utf8");
  assert.match(css, /html\s*\{[^}]*scrollbar-gutter:\s*stable/);
});

test("full and compact footers ship as static links with valid destinations", async () => {
  for (const page of publicPages) {
    const footer = publicFooter(page);
    assert.ok((await readPage(page)).replaceAll("\r\n", "\n").includes(footer), page + " footer is out of sync");
    assert.equal(footer.includes("site-footer--compact"), compactPages.includes(page));
    assert.equal(footer.includes("data-footer-account"), !compactPages.includes(page));
    for (const [, target] of footer.matchAll(/href="\/([^"]+)\.html"/g)) {
      await readPage(target);
    }
    assert.doesNotMatch(footer, /<script|<style|\s(?:style|on\w+)=|javascript:/i);
    assert.match((await readPage(page)).replaceAll("\r\n", "\n"), /src="\/assets\/js\/public-footer\.js"/);
  }
});

test("full footer uses the approved wordmark, compact editorial layout, and working fallback links", async () => {
  for (const page of ["index", "properties", "property-details", "compare", "agent-profile", "about", "contact"]) {
    const footer = publicFooter(page);
    assert.match(footer, /data-footer-reveal/);
    assert.match(footer, /Good places\.<br><em>Better beginnings\.<\/em>/);
    assert.match(footer, /src="\/assets\/images\/brand\/estatevista-wordmark-on-dark\.svg" alt="EstateVista" width="1063" height="266"/);
    assert.match(footer, /aria-label="Footer navigation"/);
    assert.match(footer, /Explore[\s\S]*Company[\s\S]*Account/);
    assert.match(footer, /href="#page-top" data-footer-top/);
  }
  for (const page of compactPages) {
    const footer = publicFooter(page);
    assert.doesNotMatch(footer, /data-footer-reveal|site-footer__signature/);
    assert.match(footer, /site-footer--compact/);
  }
});

test("compact authentication and error footers use the light horizontal variant", async () => {
  const css = await readFile(new URL("../assets/css/public-chrome.css", import.meta.url), "utf8");
  for (const page of compactPages) {
    const footer = publicFooter(page);
    assert.match(footer, /<footer class="site-footer site-footer--compact" data-public-footer>/);
    assert.match(footer, /src="\/assets\/images\/brand\/estatevista-wordmark\.svg" alt="EstateVista"/);
    assert.doesNotMatch(footer, /estatevista-wordmark-on-dark|ev-focus-on-dark/);
    assert.match(footer, /data-current-year/);
    assert.match(footer, /Browse properties/);
  }
  assert.match(css, /\.site-footer--compact\s*\{[^}]*border-block-start: 1px solid var\(--ev-hairline\);[^}]*background: var\(--ev-ivory-50\);[^}]*color: var\(--ev-forest-900\)/);
  assert.match(css, /grid-template-columns: minmax\(140px, 1fr\) auto minmax\(220px, 1fr\)/);
  assert.match(css, /\.site-footer--compact :is\(a, button\):focus-visible \{ outline-color: var\(--ev-color-focus\); \}/);
  assert.match(css, /\.site-footer--compact \.site-footer__compact-row \{\s*grid-template-columns: minmax\(110px, 1fr\) auto/);
  assert.match(css, /\.site-footer--compact \.site-footer__compact-row \{ grid-template-columns: 1fr; gap: 0; \}/);
});

test("footer motion stays progressive and Back to top respects reduced motion and keyboard focus", async () => {
  const module = await readFile(new URL("../assets/js/public-footer.js", import.meta.url), "utf8");
  const css = await readFile(new URL("../assets/css/public-chrome.css", import.meta.url), "utf8");
  assert.match(module, /IntersectionObserver/);
  assert.match(module, /prefers-reduced-motion: reduce/);
  assert.match(module, /behavior: "smooth"/);
  assert.match(module, /if \(reduceMotion\.matches\) window\.scrollTo\(0, 0\)/);
  assert.match(module, /querySelector\("\[data-public-header\] \.site-brand"\)\?\.focus\(\{ preventScroll: true \}\)/);
  assert.match(css, /\.site-footer\[data-footer-revealed\] \.site-footer__signature \.site-footer__wordmark/);
  assert.match(css, /@media \(prefers-reduced-motion: reduce\)/);
  assert.doesNotMatch(css, /\.site-footer__wordmark\s*\{[^}]*opacity:\s*0/);
});

test("dark footer wordmark reuses approved geometry with accessible Linen and Bronze colors", async () => {
  const original = await readFile(new URL("../assets/images/brand/estatevista-wordmark.svg", import.meta.url), "utf8");
  const footer = await readFile(new URL("../assets/images/brand/estatevista-wordmark-on-dark.svg", import.meta.url), "utf8");
  const paths = (svg) => [...svg.matchAll(/<path\b[^>]*\/>/g)].map(([path]) => path.replace(/fill="#[0-9A-Fa-f]{6}"/, 'fill="COLOR"'));
  assert.deepEqual(paths(footer), paths(original));
  assert.match(footer, /width="1063" height="266"/);
  assert.match(footer, /fill="#FAF8F5"/);
  assert.match(footer, /fill="#C4AB7C"/);
  assert.doesNotMatch(footer, /fill="#9DB5A5"/);
  assert.match(footer, /derived from the approved EstateVista wordmark/);

  const luminance = (hex) => {
    const rgb = hex.match(/[A-Fa-f0-9]{2}/g).map((part) => parseInt(part, 16) / 255);
    const linear = rgb.map((channel) => channel <= .04045 ? channel / 12.92 : ((channel + .055) / 1.055) ** 2.4);
    return .2126 * linear[0] + .7152 * linear[1] + .0722 * linear[2];
  };
  const contrast = (foreground, background) => {
    const a = luminance(foreground), b = luminance(background);
    return (Math.max(a, b) + .05) / (Math.min(a, b) + .05);
  };
  assert.ok(contrast("C4AB7C", "1E3A2E") >= 4.5, "Vista bronze has AA contrast on Deep Forest");
  assert.ok(contrast("FAF8F5", "1E3A2E") >= 4.5, "Estate Linen has AA contrast on Deep Forest");
});

test("footer account links preserve guest and role-aware account destinations", async () => {
  const controller = await readFile(new URL("../assets/js/auth/public-navigation.js", import.meta.url), "utf8");
  assert.match(controller, /footer\?\.replaceChildren\(\.\.\.guestFooter\)/);
  assert.match(controller, /footer\?\.replaceChildren\(item\(link\("Dashboard", overview\)\), item\(link\("Profile", profile\)\)/);
  assert.match(controller, /favorites \? \[item\(link\("Favorites", "\/favorites\.html"\)\)\]/);
  assert.match(controller, /if \(user\.role === "ADMIN"\)/);
  assert.match(controller, /link\("Account management", "\/dashboard\/admin\/users\.html", "users"\)/);
});

test("workspace entry points retain the application header and omit public footers", async () => {
  for (const page of ["favorites", "dashboard/buyer/index", "dashboard/agent/index", "dashboard/admin/index"]) {
    const html = await readPage(page);
    assert.match(html, /class="site-header app-header" data-site-header/);
    assert.doesNotMatch(html, /data-public-header|data-public-footer/);
  }
});


test("decorative 404 numerals retain hidden semantics and readable contrast", async () => {
  const css = await readFile(new URL("../assets/css/public-chrome.css", import.meta.url), "utf8");
  const html = await readFile(new URL("../404.html", import.meta.url), "utf8");
  assert.match(html, /class="ev-not-found__number" aria-hidden="true"/);
  assert.match(css, /\.ev-not-found__number \{[^}]*color: #958c7f/);
  assert.doesNotMatch(css.match(/\.ev-not-found__number \{[^}]*\}/)?.[0] ?? "", /opacity:/);
});
