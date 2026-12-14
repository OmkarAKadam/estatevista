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

test("dark footer wordmark reuses the approved vector geometry with token colors", async () => {
  const original = await readFile(new URL("../assets/images/brand/estatevista-wordmark.svg", import.meta.url), "utf8");
  const footer = await readFile(new URL("../assets/images/brand/estatevista-wordmark-on-dark.svg", import.meta.url), "utf8");
  const paths = (svg) => [...svg.matchAll(/<path\b[^>]*\/>/g)].map(([path]) => path.replace(/fill="#[0-9A-Fa-f]{6}"/, 'fill="COLOR"'));
  assert.deepEqual(paths(footer), paths(original));
  assert.match(footer, /width="1063" height="266"/);
  assert.match(footer, /fill="#FAF8F5"/);
  assert.match(footer, /fill="#9DB5A5"/);
  assert.match(footer, /derived from the approved EstateVista wordmark/);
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
