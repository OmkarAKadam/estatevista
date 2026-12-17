import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const root = new URL("../", import.meta.url);
const [collection, thread, agentCollection, agentThread, styles] = await Promise.all([
  readFile(new URL("dashboard/buyer/conversations.html", root), "utf8"),
  readFile(new URL("dashboard/buyer/conversation.html", root), "utf8"),
  readFile(new URL("dashboard/agent/conversations.html", root), "utf8"),
  readFile(new URL("dashboard/agent/conversation.html", root), "utf8"),
  readFile(new URL("assets/css/workspace.css", root), "utf8")
]);

test("E-II messaging composition retains Buyer appearance and shares reusable Agent presentation hooks", () => {
  assert.match(collection, /class="workspace-page workspace-messaging buyer-messaging"/);
  assert.match(collection, /class="ev-panel ev-chat-shell workspace-messaging__collection buyer-messaging__collection"/);
  assert.match(thread, /class="workspace-page workspace-messaging buyer-messaging workspace-messaging--thread buyer-messaging--thread"/);
  assert.match(thread, /class="workspace-inbox workspace-messaging__layout buyer-messaging__layout"/);
  assert.match(agentCollection, /class="workspace-page workspace-messaging"/);
  assert.match(agentCollection, /class="ev-panel ev-chat-shell workspace-messaging__collection"/);
  assert.match(agentThread, /class="workspace-inbox workspace-messaging__layout"/);
  assert.match(agentThread, /data-chat-scope="agent"/);
  assert.match(thread, /data-chat-history role="log"/);
  assert.match(thread, /data-chat-load-older/);
  assert.match(thread, /data-chat-composer/);
  assert.match(styles, /\.mgmt-shell:is\(\[data-chat-scope="buyer"\], \[data-chat-scope="agent"\]\) \.workspace-messaging/);
  assert.match(styles, /@media \(min-width: 992px\)[\s\S]*workspace-messaging__layout/);
  assert.match(styles, /@media \(max-width: 575\.98px\)[\s\S]*workspace-messaging__layout/);
});
