import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const root = new URL("../", import.meta.url);
const pages = ["index", "properties", "property-edit", "property-images", "inquiries", "visits", "professional-profile", "conversations", "conversation"];
const html = await Promise.all(pages.map((page) => readFile(new URL(`dashboard/agent/${page}.html`, root), "utf8")));
const [css, workflow, dashboard, propertyApi, chatThread] = await Promise.all([
  readFile(new URL("assets/css/workspace.css", root), "utf8"),
  readFile(new URL("assets/js/dashboard/workflow-page.js", root), "utf8"),
  readFile(new URL("assets/js/dashboard/dashboard-page.js", root), "utf8"),
  readFile(new URL("assets/js/management/property-api.js", root), "utf8"),
  readFile(new URL("assets/js/chat/chat-thread-page.js", root), "utf8")
]);

test("all nine Agent workspace routes retain their existing role guards and page controllers", () => {
  for (const [index, source] of html.entries()) {
    assert.match(source, /data-management-role="AGENT"|data-stage-role="AGENT"|data-inquiry-role="AGENT"|data-chat-role="AGENT"/, pages[index]);
    assert.match(source, /workspace\.css/, pages[index]);
  }
  assert.match(html[1], /property-list-page\.js/);
  assert.match(html[2], /property-form-page\.js/);
  assert.match(html[3], /property-images-page\.js/);
  assert.match(html[4], /inquiry-page\.js/);
});

test("Agent workspace styles share the approved light shell and preserve role isolation", () => {
  assert.match(css, /\.mgmt-shell:is\(\[data-workspace-role="AGENT"\], \[data-workspace-role="ADMIN"\]\)[\s\S]*background: #f7f7f2/);
  assert.match(css, /\.mgmt-shell:is\(\[data-workspace-role="AGENT"\], \[data-workspace-role="ADMIN"\]\) \.workspace-profile__group/);
  assert.match(css, /\.mgmt-shell:is\(\[data-workspace-role="AGENT"\], \[data-workspace-role="ADMIN"\]\) \.workspace-visit-date/);
  assert.match(css, /\.mgmt-shell:is\(\[data-chat-scope="buyer"\], \[data-chat-scope="agent"\]\) \.workspace-messaging/);
  assert.match(css, /\.mgmt-shell:is\(\[data-chat-scope="buyer"\], \[data-chat-scope="agent"\]\) \.workspace-messaging \.conversation-row__preview \{\s*color: #626a62/);
});

test("Agent visit summary uses existing API totals and profile grouping keeps all submitted fields", () => {
  assert.match(dashboard, /pendingVisits\.meta\.totalElements/);
  assert.match(dashboard, /confirmedVisits\.meta\.totalElements/);
  for (const key of ["biography", "experienceYears", "agencyName", "serviceArea", "specialization", "businessPhone", "businessEmail", "publishBusinessContacts"]) {
    assert.ok(workflow.includes(`"${key}"`) || workflow.includes(`name: "${key}"`), key);
  }
  assert.match(workflow, /method: "PUT", body: JSON\.stringify\(payload\)/);
});

test("property and message API paths, methods, and Agent conversation controls remain unchanged", () => {
  assert.match(propertyApi, /\/agents\/me\/properties/);
  assert.match(propertyApi, /method: "PATCH"/);
  assert.match(propertyApi, /method: "PUT"/);
  assert.match(propertyApi, /\/images/);
  assert.match(chatThread, /data-chat-input/);
  assert.match(chatThread, /data-chat-send/);
  assert.match(html[8], /data-chat-workspace/);
  assert.match(html[8], /data-chat-history role="log"/);
});
