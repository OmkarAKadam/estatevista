import test from "node:test";
import assert from "node:assert/strict";
import { overviewUrl, roleLinks } from "../assets/js/dashboard/navigation.js";
import { accountActions } from "../assets/js/dashboard/owner-actions.js";
import { isNotificationHint, notificationLink } from "../assets/js/dashboard/notifications.js";
import { passwordIssue } from "../assets/js/dashboard/activation-page.js";
import { intersectsReadViewport } from "../assets/js/chat/chat-viewport.js";
import { inquiryThread } from "../assets/js/inquiries/inquiry-contact.js";

test("roles route to their own overview with working scoped destinations", () => {
  assert.equal(overviewUrl("BUYER"), "/dashboard/buyer/index.html");
  assert.equal(overviewUrl("ADMIN"), "/dashboard/admin/index.html");
  assert.equal(overviewUrl("OTHER"), "/index.html");
  assert.equal(roleLinks("ADMIN").some(([key]) => ["users", "conversations"].includes(key)), false);
  assert.equal(roleLinks("AGENT").some(([key]) => key === "assignments"), false);
});

test("owner action controls follow self, role and status constraints", () => {
  const account = { id: "one", role: "ADMIN", owner: true, accountStatus: "ACTIVE" };
  assert.deepEqual(accountActions(account, "one").map(({ kind }) => kind), ["profile"]);
  assert.equal(accountActions(account, "two").some(({ suffix }) => suffix === "/role"), false);
  assert.equal(accountActions(account, "two").find(({ suffix }) => suffix === "/owner").body.owner, false);
  assert.equal(accountActions({ ...account, owner: false, accountStatus: "SUSPENDED" }, "two")
    .find(({ suffix }) => suffix === "/status").body.status, "ACTIVE");
  assert.ok(accountActions({ ...account, accountStatus: "INACTIVE" }, "two")
    .some(({ suffix }) => suffix === "/activation"));
});

test("inquiry conversation matching respects the buyer, property and historical agent", () => {
  const inquiry = { propertyId: "property-a", buyerId: "buyer-a", assignedAgentId: "agent-a" };
  const unrelated = { ...inquiry, buyerId: "buyer-b" };
  const otherProperty = { ...inquiry, propertyId: "property-b" };
  const differentAgent = { ...inquiry, assignedAgentId: "agent-b" };
  assert.equal(inquiryThread([unrelated, otherProperty, inquiry], inquiry, "AGENT"), inquiry);
  assert.equal(inquiryThread([unrelated, differentAgent], inquiry, "AGENT"), undefined);
  assert.equal(inquiryThread([unrelated, differentAgent], inquiry, "BUYER"), differentAgent);
});

test("notification resource navigation only allows recognized participant routes with UUIDs", () => {
  const item = { type: "NEW_MESSAGE", resourceType: "CONVERSATION", resourceId: "00000000-0000-0000-0000-000000000001" };
  assert.match(notificationLink("AGENT", item), /^\/dashboard\/agent\/conversation\.html\?id=/);
  assert.equal(notificationLink("ADMIN", item), null);
  assert.equal(notificationLink("BUYER", { ...item, resourceId: "//unsafe.invalid" }), null);
  assert.equal(notificationLink("BUYER", { ...item, type: "ADMIN" }), null);
});

test("only notification events from the notification queue trigger reconciliation", () => {
  const destination = "/user/queue/notifications";
  for (const type of ["NOTIFICATION_CREATED", "NOTIFICATION_READ", "NOTIFICATIONS_READ_ALL"]) {
    assert.equal(isNotificationHint({ destination, frame: { eventType: type } }), true);
  }
  assert.equal(isNotificationHint({ destination, frame: { eventType: "MESSAGE_CREATED" } }), false);
  assert.equal(isNotificationHint({ destination: "/user/queue/messages", frame: { eventType: "NOTIFICATION_CREATED" } }), false);
});

test("activation validates confirmation and character and UTF-8 limits", () => {
  assert.match(passwordIssue("a-short", "a-short"), /10 to 64/);
  assert.match(passwordIssue("😀".repeat(20), "😀".repeat(20)), /72/);
  assert.match(passwordIssue("matched-value", "different"), /match/);
  assert.equal(passwordIssue("matched-value", "matched-value"), null);
});

test("chat read eligibility requires actual intersection with document and chat viewport", () => {
  const scroll = { top: 50, bottom: 600, left: 50, right: 600 };
  assert.equal(intersectsReadViewport({ top: 300, bottom: 360, left: 60, right: 500 }, scroll, 500, 450), true);
  assert.equal(intersectsReadViewport({ top: 451, bottom: 500, left: 60, right: 500 }, scroll, 500, 450), false);
  assert.equal(intersectsReadViewport({ top: 5, bottom: 40, left: 60, right: 500 }, scroll, 500, 450), false);
  assert.equal(intersectsReadViewport({ top: 440, bottom: 480, left: 60, right: 500 }, scroll, 500, 450), false);
});
