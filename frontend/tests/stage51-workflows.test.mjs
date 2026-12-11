import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { notificationLink } from "../assets/js/dashboard/notifications.js";
import { roleLinks } from "../assets/js/dashboard/navigation.js";
import { categories, formatIst, workflowError } from "../assets/js/workflows/common.js";

test("visit timestamps use IST and absent dates render empty", () => {
  assert.match(formatIst("2026-12-11T03:30:00Z"), /9:00.*IST/);
  assert.equal(formatIst(null), "");
  assert.equal(formatIst("invalid"), "");
});

test("workflow navigation is scoped and links to the functional entry points", () => {
  const links = (role) => new Map(roleLinks(role).map(([key, , href]) => [key, href]));
  assert.equal(links("BUYER").get("visits"), "/dashboard/buyer/visits.html");
  assert.equal(links("AGENT").get("professional"), "/dashboard/agent/professional-profile.html");
  assert.equal(links("AGENT").has("reports"), false);
  assert.equal(links("BUYER").has("audit"), false);
  assert.equal(links("ADMIN").get("audit"), "/dashboard/admin/audit-history.html");
  assert.equal(notificationLink("AGENT", { resourceType: "PROPERTY_REPORT" }), null);
  assert.equal(notificationLink("ADMIN", { resourceType: "PROPERTY_REPORT" }), "/dashboard/admin/reports.html");
});

test("report category keys and workflow feedback retain approved values", () => {
  assert.equal(categories.length, 7);
  assert.equal(categories.at(-1)[0], "OTHER");
  assert.equal(workflowError({ status: 409, code: "CONFLICT", message: "The proposed time changed." }),
    "The proposed time changed.");
  assert.match(workflowError({ status: 401 }), /sign in/i);
});

test("property actions and public profiles load same-origin modules without inline handlers", async () => {
  const pages = ["property-details.html", "agent-profile.html", "dashboard/admin/audit-history.html"];
  const html = await Promise.all(pages.map((path) => readFile(new URL("../" + path, import.meta.url), "utf8")));
  assert.match(html[0], /type="module" src="assets\/js\/workflows\/property-actions\.js"/);
  assert.match(html[1], /type="module" src="\/assets\/js\/workflows\/agent-profile\.js"/);
  assert.match(html[2], /data-stage-page="audit" data-stage-role="ADMIN"/);
  for (const page of html) assert.doesNotMatch(page, /\son(?:click|submit|change)\s*=/i);
});
