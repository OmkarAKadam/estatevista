import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const source = (path) => readFile(new URL("../" + path, import.meta.url), "utf8");

test("workspace account disclosure uses its visible user label and adds hidden menu context", async () => {
  const js = await source("assets/js/dashboard/workspace-navigation.js");
  assert.match(js, /className: "workspace-topbar__name", text: name/);
  assert.match(js, /className: "visually-hidden", text: "account menu"/);
  assert.doesNotMatch(js, /summary\.setAttribute\("aria-label"/);
});

test("property edit keeps its stable subtitle instead of inserting the loaded title", async () => {
  const js = await source("assets/js/management/property-form-page.js");
  assert.doesNotMatch(js, /refs\.subtitle\.textContent\s*=/);
});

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
  assert.match(js, /listingBody\.replaceChildren\(\);\s*pages\.replaceChildren\(\);/);
  assert.doesNotMatch(js, /listing\.replaceChildren\(\)/);
  assert.match(css, /\.workspace-admin-table-wrap:focus-visible/);
  assert.match(css, /@media \(max-width: 767\.98px\)[\s\S]*workspace-admin-table/);
});

test("Admin account refinement keeps all six columns, full timestamps and account actions", async () => {
  const js = await source("assets/js/dashboard/owner-page.js");
  const css = await source("assets/css/workspace.css");
  const html = await source("dashboard/admin/users.html");
  assert.match(js, /workspace-admin-table__col--\$\{name\}/);
  assert.match(js, /datetime: date\.toISOString\(\)/);
  assert.match(js, /title: new Intl\.DateTimeFormat\(undefined, \{ dateStyle: "full", timeStyle: "long" \}\)\.format\(date\)/);
  assert.match(js, /Owner capability/);
  assert.match(js, /workspace-admin-heading-actions/);
  assert.match(js, /size: 20/); // Existing paginated API request remains unchanged.
  assert.match(css, /workspace-admin-table \{ width: 100%; min-width: 1040px; table-layout: fixed/);
  assert.match(css, /workspace-admin-account-role,[\s\S]*workspace-admin-account-role-name \{ white-space: nowrap/);
  assert.match(css, /workspace-admin-account-email \{[^{]*text-overflow: ellipsis/);
  assert.match(css, /workspace-admin-account-actions \.btn:is\(:hover, :focus-visible\)/);
  assert.match(html, /workspace-heading workspace-admin-heading/);
});

test("Admin assignments keep complete property names, area units, status and the existing action workflow", async () => {
  const js = await source("assets/js/management/property-assignments-page.js");
  const css = await source("assets/css/workspace.css");
  assert.match(js, /formatArea\(row\.areaValue, row\.areaUnit\)/);
  assert.match(js, /"aria-label": title/);
  assert.match(js, /attributes: \{\s*href:[\s\S]*?title,\s*"aria-label": title/);
  assert.match(js, /statusBadge\(row\.status\)/);
  assert.match(js, /await getProperty\(propertyId\)/);
  assert.match(js, /await assignProperty\(propertyId, agentId\)/);
  assert.match(js, /Current primary agent:/);
  assert.match(js, /openAssignmentDialog\(property, returnFocus\)/);
  assert.match(js, /value === null && "disabled" in previousFocus/);
  assert.match(js, /btn-outline-secondary property-assignment-manage/);
  assert.doesNotMatch(js, /row\.primaryAgent\?\.id/);
  assert.match(css, /data-management-mode="assignments"\] \.mgmt-table \{ min-width: 900px; table-layout: fixed/);
  assert.match(css, /property-assignment-location \{ overflow-wrap: normal; word-break: normal/);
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
