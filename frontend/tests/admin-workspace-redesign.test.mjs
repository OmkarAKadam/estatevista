import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const source = (path) => readFile(new URL("../" + path, import.meta.url), "utf8");

test("Admin overview uses only existing paginated report and visit totals", async () => {
  const js = await source("assets/js/dashboard/dashboard-page.js");
  assert.match(js, /request\("\/admin\/reports\?status=PENDING&size=1"\)/);
  assert.match(js, /request\("\/visits\?size=1&status=PENDING"\)/);
  assert.match(js, /pendingReports\?\.meta\?\.totalElements/);
  assert.match(js, /adminPendingVisits\?\.meta\?\.totalElements/);
  assert.match(js, /data\.accounts\.byRole\.BUYER/);
  assert.match(js, /data\.accounts\.byRole\.AGENT/);
  assert.doesNotMatch(js, /assignments\.total|revenue|commission/i);
});

test("Admin account directory uses a responsive semantic table and retains existing actions", async () => {
  const js = await source("assets/js/dashboard/owner-page.js");
  const css = await source("assets/css/workspace.css");
  for (const heading of ["Account", "Role", "Status", "Created", "Last sign-in", "Actions"]) {
    assert.ok(js.includes(`"${heading}"`), heading);
  }
  assert.match(js, /className: "workspace-admin-table"/);
  assert.match(js, /accountActions\(data, context\.user\.id\)/);
  assert.match(js, /data-label/);
  assert.match(js, /ACCOUNT_STATUS_CLASS = \{ ACTIVE: "ev-badge--success", INACTIVE: "ev-badge--neutral", SUSPENDED: "ev-badge--danger" \}/);
  assert.match(js, /className: "workspace-admin-table-wrap"/);
  assert.match(css, /\.workspace-admin-table-wrap:focus-visible/);
  assert.match(css, /@media \(max-width: 767\.98px\)[\s\S]*workspace-admin-table/);
});

test("Admin property list adopts the reusable property action menu and compact five-column layout", async () => {
  const js = await source("assets/js/management/property-list-page.js");
  const html = await source("dashboard/admin/properties.html");
  const menu = await source("assets/js/management/property-table.js");
  assert.match(js, /createPropertyTableActions\(row, \{\s*role: state\.role/);
  assert.match(html, /property-management-table/);
  assert.match(html, /<th scope="col">Property<\/th>[\s\S]*<th scope="col">Actions<\/th>/);
  assert.match(menu, /role === "ADMIN" && row\.status !== "ARCHIVED"/);
  assert.doesNotMatch(js, /row\.slug/);
});

test("Admin workflow pages receive scoped presentation hooks without changing endpoints or writes", async () => {
  const js = await source("assets/js/dashboard/workflow-page.js");
  const css = await source("assets/css/workspace.css");
  assert.match(js, /path = "\/visits"/);
  assert.match(js, /"\/admin\/audit-history"/);
  assert.match(js, /admin \? "\/admin\/reports" : "\/reports"/);
  assert.match(js, /workspace-admin-visit-card/);
  assert.match(js, /workspace-admin-report-card/);
  assert.match(js, /workspace-admin-audit-card/);
  assert.match(js, /method: "PATCH"/);
  assert.match(css, /\.mgmt-shell\[data-workspace-role="ADMIN"\] \.workspace-admin-workflow-list/);
});

test("Agent and Admin property Edit hover states retain readable contrast and focus treatment", async () => {
  const css = await source("assets/css/workspace.css");
  assert.match(css, /property-table-edit\.btn-outline-primary:is\(:hover, :focus-visible\)[^{]*\{[^}]*color: #203b2d;[^}]*background: #e9eee6/);
  assert.match(css, /property-table-edit\.btn-outline-primary:focus-visible[^}]*outline: 3px solid #31513e/);
  assert.match(css, /property-table-edit\.btn-outline-primary:disabled[^}]*color: #667166/);
});
