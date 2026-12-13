import { createIcon } from "../ui-icons.js";

export const ROLE_NAMES = { BUYER: "Buyer", AGENT: "Agent", ADMIN: "Administrator" };

export function overviewUrl(role) {
  return Object.hasOwn(ROLE_NAMES, role) ? "/dashboard/" + role.toLowerCase() + "/index.html" : "/index.html";
}

export function roleLinks(role) {
  const base = overviewUrl(role).replace(/index\.html$/, "");
  const links = {
    BUYER: [
      ["explore", "Explore properties", "/properties.html"],
      ["favorites", "Saved properties", "/favorites.html"],
      ["visits", "My Visits", base + "visits.html"],
      ["reports", "My Reports", base + "reports.html"],
      ["inquiries", "Inquiries", base + "inquiries.html"],
      ["conversations", "Messages", base + "conversations.html"]
    ],
    AGENT: [
      ["properties", "Assigned properties", base + "properties.html"],
      ["visits", "Visit Requests", base + "visits.html"],
      ["professional", "Professional profile", base + "professional-profile.html"],
      ["inquiries", "Inquiries", base + "inquiries.html"],
      ["conversations", "Messages", base + "conversations.html"]
    ],
    ADMIN: [
      ["properties", "Property management", base + "properties.html"],
      ["assignments", "Assignments", base + "property-assignments.html"],
      ["visits", "Visit oversight", base + "visits.html"],
      ["reports", "Property Reports", base + "reports.html"],
      ["audit", "Audit History", base + "audit-history.html"],
      ["inquiries", "Inquiry oversight", base + "inquiries.html"]
    ]
  };
  return [
    ["overview", "Overview", overviewUrl(role)],
    ...(links[role] ?? []),
    ["notifications", "Notifications", "/dashboard/notifications.html"],
    ["profile", "Profile", "/dashboard/profile.html"]
  ];
}

export function navigationIcon(key) {
  return createIcon(key, { size: 18, strokeWidth: 1.6 });
}
