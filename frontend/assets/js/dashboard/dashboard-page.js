import { apiRequest } from "../core/api.js";
import { notificationLink } from "./notifications.js";
import { el, panel, formatDate, labelKey, link } from "./ui.js";

const INQUIRY = ["NEW", "IN_PROGRESS", "RESOLVED", "CLOSED"];
const PROPERTY = ["DRAFT", "PUBLISHED", "UNAVAILABLE", "SOLD", "RENTED", "ARCHIVED"];
const ACCOUNT = ["ACTIVE", "INACTIVE", "SUSPENDED"];
const ROLES = ["BUYER", "AGENT", "ADMIN"];
const ACTIONS = {
  PROPERTY_CREATE: "Property created",
  PROPERTY_UPDATE: "Property updated",
  PROPERTY_STATUS_CHANGE: "Property status changed",
  PROPERTY_ASSIGN: "Property assignment changed",
  PROPERTY_ASSIGNMENT_CHANGE: "Property assignment changed",
  INQUIRY_STATUS_CHANGED: "Inquiry status changed"
};

function metrics(entries) {
  return el("dl", { className: "stage-metrics" }, entries.map(([name, count]) => {
    if (!Number.isSafeInteger(count) || count < 0) throw new Error("Invalid dashboard count");
    return el("div", {}, [el("dt", { text: name }), el("dd", { text: count })]);
  }));
}

function counts(source, keys) {
  return keys.map((key) => [labelKey(key), source[key]]);
}

function roleActivity(role, items) {
  if (!Array.isArray(items)) throw new Error("Invalid dashboard activity");
  const rows = items.map((item) => {
    const url = notificationLink(role, item);
    const title = role === "ADMIN"
      ? (Object.hasOwn(ACTIONS, item.action) ? ACTIONS[item.action] :
          item.entityType === "PROPERTY" && /^PROPERTY_[A-Z_]+$/.test(item.action)
            ? "Property activity" : "Platform activity")
      : (item.type === "NEW_MESSAGE" ? "New message" : "Notification");
    return el("li", {}, [
      url ? link(title, url) : el("span", { text: title }),
      el("p", { className: "stage-time", text: formatDate(item.occurredAt) })
    ]);
  });
  return panel("Recent activity", [rows.length ? el("ul", { className: "stage-list" }, rows) :
    el("p", { text: "No recent activity." })]);
}

export async function mountOverview(context) {
  const { role } = context.user;
  const { data } = await apiRequest("/dashboard/" + role.toLowerCase(), { signal: context.signal });
  if (!context.active()) return;
  const cards = [];
  if (role === "ADMIN") {
    cards.push(panel("Accounts", [metrics([
      ["Total accounts", data.accounts.total], ...counts(data.accounts.byRole, ROLES),
      ...counts(data.accounts.byStatus, ACCOUNT)
    ])]));
    cards.push(panel("Accounts by role and status", ROLES.map((key) => el("div", {}, [
      el("h3", { text: labelKey(key) }), metrics(counts(data.accounts.byRoleAndStatus[key], ACCOUNT))
    ]))));
    cards.push(panel("Properties", [metrics([["Total properties", data.properties.total],
      ...counts(data.properties.byStatus, PROPERTY)])]));
  } else {
    const buyer = role === "BUYER";
    const properties = buyer ? data.savedProperties : data.assignedProperties;
    cards.push(panel(buyer ? "Saved properties" : "Current property assignments", [metrics([
      ["Total", properties.total], ["Published", properties.published],
      ...(buyer ? [] : counts(properties.byStatus, PROPERTY).filter(([key]) => key !== "Published"))
    ])]));
    cards.push(panel(buyer ? "Conversations" : "Historically assigned conversations", [metrics([
      ["Total conversations", data.conversations.total], ["Unread messages", data.conversations.unreadMessages]
    ])]));
  }
  const inquiries = [["Total inquiries", data.inquiries.total]];
  if (role !== "ADMIN") inquiries.push(["Active inquiries", data.inquiries.active]);
  cards.push(panel(role === "AGENT" ? "Historically assigned inquiries" : "Inquiries", [
    metrics([...inquiries, ...counts(data.inquiries.byStatus, INQUIRY)])
  ]));
  context.show(el("div", { className: "stage-grid" }, cards), roleActivity(role, data.recentActivity));
}
