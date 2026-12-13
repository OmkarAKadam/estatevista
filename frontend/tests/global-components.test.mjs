import assert from "node:assert/strict";
import test from "node:test";
import { readFile, readdir } from "node:fs/promises";
import { labelKey } from "../assets/js/dashboard/ui.js";
import { formatArea, formatPrice } from "../assets/js/management/dom.js";

test("workspace routes include the shared shell and standalone chats use the role-aware entry point", async () => {
  const root = new URL("../dashboard/", import.meta.url);
  const paths = await readdir(root, { recursive: true });
  const pages = paths.filter((path) => path.endsWith(".html"));
  assert.equal(pages.length, 28);
  for (const path of pages) {
    const html = await readFile(new URL(path.replaceAll("\\", "/"), root), "utf8");
    assert.match(html, /<header[^>]*data-site-header[^>]*><\/header>/);
    assert.equal((html.match(/data-dash-sidebar/g) || []).length, 1, path);
    assert.doesNotMatch(html, /data-public-(?:header|footer)/);
    if (html.includes("data-chat-role")) {
      assert.match(html, /data-workspace-role="(?:AGENT|BUYER)" data-workspace-active="conversations"/);
      assert.match(html, /dashboard\/workspace-page\.js/);
    }
  }
});

test("optional labels never produce visible null or object strings", () => {
  for (const value of [null, undefined, {}, "", " "]) assert.equal(labelKey(value), "—");
  assert.equal(labelKey("IN_PROGRESS"), "In progress");
  assert.equal(formatArea(null, "SQ_FT"), "—");
  assert.equal(formatPrice(null), "Price on request");
  assert.equal(formatArea(30, "SQ_M"), "30 m²");
});

test("comparison and public agent profiles connect their existing cards to Favorites", async () => {
  for (const path of ["../compare.html", "../agent-profile.html"]) {
    const html = await readFile(new URL(path, import.meta.url), "utf8");
    assert.match(html, /assets\/js\/property-card\.js/);
    assert.match(html, /assets\/js\/favorites\/favorites-bridge\.js/);
  }
});
