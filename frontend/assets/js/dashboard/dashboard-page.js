import { apiRequest } from "../core/api.js";
import { isUuid } from "../chat/chat-format.js";
import { safeImageUrl } from "../management/dom.js";
import { ROLE_NAMES, roleLinks } from "./navigation.js";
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

function metrics(entries, className) {
  return el("dl", { className }, entries.map(([name, count, url]) => {
    if (!Number.isSafeInteger(count) || count < 0) throw new Error("Invalid dashboard count");
    return el("div", {}, [
      el("dt", {}, [url ? link(name, url) : name]),
      el("dd", { text: count })
    ]);
  }));
}

function breakdown(source, keys) {
  return metrics(keys.map((key) => [labelKey(key), source[key]]), "workspace-status-list");
}

function roleActivity(role, items) {
  const rows = items.map((item) => {
    let url = notificationLink(role, item);
    let title = item.title || (item.type === "NEW_MESSAGE" ? "New message" : "Notification");
    if (role === "ADMIN") {
      title = Object.hasOwn(ACTIONS, item.action) ? ACTIONS[item.action] : "Property activity";
      if (item.entityType === "PROPERTY" && isUuid(item.entityId)) {
        url = "/dashboard/admin/property-edit.html?id=" + encodeURIComponent(item.entityId);
      }
    }
    return el("li", {}, [
      url ? link(title, url) : el("strong", { text: title }),
      el("p", { className: "stage-time", text: formatDate(item.occurredAt) })
    ]);
  });
  const activity = panel("Recent activity", [
    rows.length ? el("ul", { className: "stage-list" }, rows) : el("p", { text: "No recent activity." }),
    ...(role === "ADMIN" ? [] : [link("View notifications", "/dashboard/notifications.html")])
  ]);
  activity.classList.add("workspace-activity");
  return activity;
}

function buyerPreviews(favorites, inquiries) {
  const saved = favorites?.data?.filter((item) =>
    isUuid(item.propertyId) && item.property?.title && item.property.available !== false
  ) ?? [];
  const updates = inquiries?.data ?? [];
  const savedPanel = panel("Recently saved", [
    el("p", { className: "workspace-panel-note", text: "A short list of properties you have saved." }),
    saved.length ? el("ul", { className: "workspace-saved" }, saved.map(({ propertyId, property }) =>
      el("li", {}, [el("a", { attributes: { href: "/property-details.html?id=" + propertyId } }, [
        el("img", { attributes: { src: safeImageUrl(property.primaryImageUrl), alt: "", width: 82, height: 55, loading: "lazy" } }),
        el("span", { text: property.title })
      ])])
    )) : el("p", { text: favorites ? "No published saved properties to preview." : "Saved properties are temporarily unavailable." }),
    link("View saved properties", "/favorites.html")
  ]);
  const inquiryPanel = panel("Recent inquiries", [
    el("p", { className: "workspace-panel-note", text: "Updates from the properties you have contacted." }),
    updates.length ? el("ul", { className: "stage-list" }, updates.map((item) =>
      el("li", {}, [
        el("strong", { text: item.propertyTitle || "Property unavailable" }),
        el("p", { className: "stage-time", text: labelKey(item.status) + " · " + formatDate(item.createdAt) })
      ])
    )) : el("p", { text: inquiries ? "No inquiries yet." : "Recent inquiries are temporarily unavailable." }),
    link("View inquiries", "/dashboard/buyer/inquiries.html")
  ]);
  return [savedPanel, inquiryPanel];
}

function buyerVisitSummary(pending, confirmed, href) {
  const section = panel("Visit requests", [
    el("p", { className: "workspace-panel-note", text: "Your current requests by status." }),
    el("div", { className: "workspace-visit-summary" }, [
      el("div", {}, [el("span", { text: "Pending" }), el("strong", { text: String(pending.meta.totalElements) })]),
      el("div", {}, [el("span", { text: "Confirmed" }), el("strong", { text: String(confirmed.meta.totalElements) })])
    ]),
    link("View visits", href)
  ]);
  section.classList.add("workspace-visit-panel");
  return section;
}

export async function mountOverview(context) {
  const { role, firstName } = context.user;
  const buyer = role === "BUYER";
  const agent = role === "AGENT";
  const admin = role === "ADMIN";
  const request = (path) => apiRequest(path, { signal: context.signal });
  const [overview, favorites, inquiries, pendingVisits, confirmedVisits, pendingReports, adminPendingVisits] = await Promise.all([
    request("/dashboard/" + role.toLowerCase()),
    buyer ? request("/favorites?page=0&size=3&sort=newest").catch(() => null) : null,
    buyer ? request("/inquiries/me?page=0&size=3&sort=newest").catch(() => null) : null,
    !admin ? request("/visits?size=1&status=PENDING").catch(() => null) : null,
    !admin ? request("/visits?size=1&status=CONFIRMED").catch(() => null) : null,
    admin ? request("/admin/reports?status=PENDING&size=1").catch(() => null) : null,
    admin ? request("/visits?size=1&status=PENDING").catch(() => null) : null
  ]);
  if (!context.active()) return;
  const { data } = overview;
  const shortcuts = new Map(roleLinks(role).map(([key, , href]) => [key, href]));
  const headingActions = [link(buyer ? "Browse properties" : agent ? "View assigned properties" : "Create property",
    buyer ? shortcuts.get("explore") : agent ? shortcuts.get("properties") : "/dashboard/admin/property-create.html", "btn btn-primary")];
  const pendingReportCount = pendingReports?.meta?.totalElements;
  if (admin && Number.isSafeInteger(pendingReportCount) && pendingReportCount > 0) {
    headingActions.push(link(`${pendingReportCount} reports to review`, shortcuts.get("reports"), "btn btn-outline-secondary"));
  }
  const heading = el("header", { className: "workspace-heading workspace-overview-heading" }, [
    el("div", {}, [
      ...(buyer ? [el("p", { className: "workspace-eyebrow", text: "YOUR ESTATEVISTA" })] : []),
      el("h1", { text: buyer ? (firstName ? "Welcome back, " + firstName : "Your property search") : ROLE_NAMES[role] + " overview" }),
      el("p", { text: buyer ? "Your saved homes, conversations, and upcoming steps in one place." : agent ? "Your listings, inquiries and conversations." : "Platform activity and listing operations." })
    ]),
    el("div", { className: "workspace-heading-actions" }, headingActions)
  ]);

  let entries;
  const panels = [];
  if (admin) {
    entries = [
      ["Total properties", data.properties.total, shortcuts.get("properties")],
      ["Published", data.properties.byStatus.PUBLISHED],
      ["Drafts", data.properties.byStatus.DRAFT],
      ["Buyer accounts", data.accounts.byRole.BUYER],
      ["Agents", data.accounts.byRole.AGENT],
      ["Inquiries", data.inquiries.total, shortcuts.get("inquiries")]
    ];
    if (Number.isSafeInteger(pendingReportCount)) {
      entries.push(["Pending reports", pendingReportCount, shortcuts.get("reports")]);
    }
    if (Number.isSafeInteger(adminPendingVisits?.meta?.totalElements)) {
      entries.push(["Pending visits", adminPendingVisits.meta.totalElements, shortcuts.get("visits")]);
    }
    panels.push(panel("Property lifecycle", [breakdown(data.properties.byStatus, PROPERTY)]));
    panels.push(panel("Account status by role", [
      el("div", { className: "workspace-breakdowns" }, ROLES.map((key) => el("section", {}, [
        el("h3", { text: labelKey(key) }), breakdown(data.accounts.byRoleAndStatus[key], ACCOUNT)
      ])))
    ]));
  } else {
    const properties = buyer ? data.savedProperties : data.assignedProperties;
    entries = [
      [buyer ? "Saved properties" : "Assigned properties", properties.total, shortcuts.get(buyer ? "favorites" : "properties")],
      [buyer ? "Available saved listings" : "Published listings", properties.published],
      ["Active inquiries", data.inquiries.active, shortcuts.get("inquiries")],
      ["Conversations", data.conversations.total, shortcuts.get("conversations")],
      ["Unread messages", data.conversations.unreadMessages, shortcuts.get("conversations")]
    ];
    if (buyer) panels.push(...buyerPreviews(favorites, inquiries));
    else panels.push(panel("Assigned property lifecycle", [breakdown(properties.byStatus, PROPERTY)]));
    if (pendingVisits && confirmedVisits) {
      panels.push(buyer ? buyerVisitSummary(pendingVisits, confirmedVisits, shortcuts.get("visits")) : panel("Visit requests", [
        el("p", { className: "workspace-panel-note", text: "Requests awaiting action and confirmed appointments." }),
        el("div", { className: "workspace-visit-summary" }, [
          el("div", {}, [el("span", { text: "Pending" }), el("strong", { text: String(pendingVisits.meta.totalElements) })]),
          el("div", {}, [el("span", { text: "Confirmed" }), el("strong", { text: String(confirmedVisits.meta.totalElements) })])
        ]),
        link("Manage visit requests", shortcuts.get("visits"))
      ]));
    }
  }
  panels.push(panel("Inquiry status", [breakdown(data.inquiries.byStatus, INQUIRY)]));
  panels.push(roleActivity(role, data.recentActivity));
  context.show(heading, metrics(entries, "workspace-kpis"),
    el("div", { className: "workspace-overview-grid" }, panels));
}
