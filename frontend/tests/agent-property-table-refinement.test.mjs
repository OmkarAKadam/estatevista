import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const root = new URL("../", import.meta.url);
const [html, adminHtml, controller, component, styles] = await Promise.all([
  readFile(new URL("dashboard/agent/properties.html", root), "utf8"),
  readFile(new URL("dashboard/admin/properties.html", root), "utf8"),
  readFile(new URL("assets/js/management/property-list-page.js", root), "utf8"),
  readFile(new URL("assets/js/management/property-table.js", root), "utf8"),
  readFile(new URL("assets/css/property-management.css", root), "utf8")
]);

test("Agent and Admin properties use the shared compact five-column table", () => {
  const header = html.match(/<thead>[\s\S]*?<\/thead>/)?.[0] ?? "";
  assert.deepEqual([...header.matchAll(/<th scope="col">([^<]+)<\/th>/g)].map((match) => match[1]), [
    "Property", "Location", "Price", "Status", "Actions"
  ]);
  assert.match(html, /data-property-table-variant="compact"/);
  const adminHeader = adminHtml.match(/<thead>[\s\S]*?<\/thead>/)?.[0] ?? "";
  assert.deepEqual([...adminHeader.matchAll(/<th scope="col">([^<]+)<\/th>/g)].map((match) => match[1]), [
    "Property", "Location", "Price", "Status", "Actions"
  ]);
  assert.match(adminHtml, /data-property-table-variant="compact"/);
  assert.match(controller, /createPropertyTableActions\(row, \{\s*role: state\.role/);
  assert.doesNotMatch(controller, /row\.slug/);
});

test("Property metadata, title, location and price retain useful accessible content without slug clutter", () => {
  assert.match(controller, /metadata\.join\(/);
  assert.match(controller, /formatArea\(row\.areaValue, row\.areaUnit\)/);
  assert.match(controller, /attributes: \{ href: editHref, title, "aria-label": title \}/);
  assert.match(controller, /listingTypeLabel\(row\.listingType\)/);
  assert.match(controller, /row\.category \? labelKey\(row\.category\) : ""[\s\S]*row\.subtype/);
  assert.doesNotMatch(controller, /metadata = \[[^\]]*row\.slug/);
  assert.match(styles, /-webkit-line-clamp:\s*2/);
  assert.match(styles, /overflow-wrap:\s*break-word/);
  assert.match(styles, /property-table-location__city/);
});

test("Reusable action menu keeps existing status eligibility and keyboard dismissal behavior", () => {
  assert.match(component, /permittedTransitions\(row, role\)/);
  assert.match(component, /property-images/);
  assert.match(component, /role: "menuitem"/);
  assert.match(component, /event\.key === "Escape"/);
  assert.match(component, /event\.key === "ArrowDown"/);
  assert.match(component, /event\.key === "Home"/);
  assert.match(component, /event\.key === "End"/);
  assert.match(component, /pointerdown/);
  assert.match(component, /document\.body\.append\(menu\)/);
  assert.match(component, /trigger\.focus\(\)/);
  assert.match(component, /role === "ADMIN"[\s\S]*row\.status !== "ARCHIVED"/);
});

test("table columns and overflow menu use responsive, unclipped sizing", () => {
  assert.match(styles, /\.property-management-table\s*\{[^}]*min-width:\s*880px[^}]*table-layout:\s*fixed/s);
  assert.match(styles, /\.property-table-menu\s*\{[^}]*position:\s*fixed/s);
  assert.match(styles, /\.property-management-table \.mgmt-property-cell img\s*\{[^}]*width:\s*72px[^}]*height:\s*54px/s);
  assert.match(styles, /\.property-management-table tbody tr\s*\{[^}]*min-height:\s*76px/s);
});
