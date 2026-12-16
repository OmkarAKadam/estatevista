import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const root = new URL("../", import.meta.url);
const [collection, thread, agentThread, styles] = await Promise.all([
  readFile(new URL("dashboard/buyer/conversations.html", root), "utf8"),
  readFile(new URL("dashboard/buyer/conversation.html", root), "utf8"),
  readFile(new URL("dashboard/agent/conversation.html", root), "utf8"),
  readFile(new URL("assets/css/workspace.css", root), "utf8")
]);

test("E-II messaging composition is Buyer-scoped and retains responsive thread hooks", () => {
  assert.match(collection, /class="workspace-page buyer-messaging"/);
  assert.match(collection, /class="ev-panel ev-chat-shell buyer-messaging__collection"/);
  assert.match(thread, /class="workspace-page buyer-messaging buyer-messaging--thread"/);
  assert.match(thread, /class="workspace-inbox buyer-messaging__layout"/);
  assert.match(thread, /data-chat-history role="log"/);
  assert.match(thread, /data-chat-load-older/);
  assert.match(thread, /data-chat-composer/);
  assert.doesNotMatch(agentThread, /buyer-messaging/);
  assert.match(styles, /\.mgmt-shell\[data-chat-scope="buyer"\] \.buyer-messaging/);
  assert.match(styles, /@media \(min-width: 992px\)[\s\S]*buyer-messaging__layout/);
  assert.match(styles, /@media \(max-width: 575\.98px\)[\s\S]*buyer-messaging__layout/);
});
