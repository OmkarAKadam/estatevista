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
  }
});

test("workspace entry points retain the application header and omit public footers", async () => {
  for (const page of ["favorites", "dashboard/buyer/index", "dashboard/agent/index", "dashboard/admin/index"]) {
    const html = await readPage(page);
    assert.match(html, /class="site-header app-header" data-site-header/);
    assert.doesNotMatch(html, /data-public-header|data-public-footer/);
  }
});
