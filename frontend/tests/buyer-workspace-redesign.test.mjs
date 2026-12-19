import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const source = (path) => readFile(new URL("../" + path, import.meta.url), "utf8");

test("Buyer overview uses existing totals and scoped presentation without changing data routes", async () => {
  const js = await source("assets/js/dashboard/dashboard-page.js");
  const css = await source("assets/css/workspace.css");
  assert.match(js, /request\("\/dashboard\/" \+ role\.toLowerCase\(\)\)/);
  assert.match(js, /\/favorites\?page=0&size=3&sort=newest/);
  assert.match(js, /\/inquiries\/me\?page=0&size=3&sort=newest/);
  assert.match(js, /String\(pending\.meta\.totalElements\)/);
  assert.match(js, /String\(confirmed\.meta\.totalElements\)/);
  assert.match(css, /\.mgmt-shell\[data-workspace-role="BUYER"\] \.workspace-kpis/);
  assert.match(css, /\.mgmt-shell:is\(\[data-workspace-role="AGENT"\], \[data-workspace-role="ADMIN"\]\) \.workspace-kpis/);
  assert.match(css, /\.mgmt-shell:is\(\[data-workspace-role="AGENT"\], \[data-workspace-role="ADMIN"\]\) \.workspace-profile__group/);
  assert.match(css, /\.mgmt-shell\[data-workspace-role="BUYER"\]/);
});

test("Buyer overview action links meet the 44px touch target baseline", async () => {
  const css = await source("assets/css/workspace.css");
  assert.match(css, /\.mgmt-shell\s*\{[^}]*--workspace-rail:\s*258px/);
  assert.match(css, /workspace-overview-grid a:not\(\.workspace-saved a\)\s*\{[^}]*min-height:\s*44px/);
  assert.match(css, /\.mgmt-shell\[data-workspace-role="BUYER"\] \.workspace-eyebrow\s*\{[^}]*color:\s*#79623e/);
});

test("Buyer shell role marker is removed or restored on lifecycle disposal", async () => {
  const shell = await source("assets/js/management/management-shell.js");
  assert.match(shell, /const previousWorkspaceRole = document\.body\.getAttribute\("data-workspace-role"\)/);
  assert.match(shell, /document\.body\.setAttribute\("data-workspace-role", role\)/);
  assert.match(shell, /if \(previousWorkspaceRole === null\) document\.body\.removeAttribute\("data-workspace-role"\)/);
  assert.match(shell, /else document\.body\.setAttribute\("data-workspace-role", previousWorkspaceRole\)/);
});

test("Buyer visit and report cards are presentation-only and retain workflow APIs", async () => {
  const js = await source("assets/js/dashboard/workflow-page.js");
  const css = await source("assets/css/workspace.css");
  assert.match(js, /const schedule = item\.scheduledAt \|\| item\.proposedAt \|\| item\.requestedAt/);
  assert.match(js, /card\.classList\.add\("buyer-visit-card"\)/);
  assert.match(js, /card\.classList\.add\("buyer-report-card"\)/);
  assert.match(js, /method: "PATCH"/);
  assert.match(css, /\.buyer-visit-card \.buyer-visit-date/);
});
