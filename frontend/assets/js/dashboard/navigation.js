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

const ICON_PATHS = {
  visits: "M4 5h16v15H4z M4 10h16 M8 3v4 M16 3v4",
  reports: "M5 21V4h14l-3 5 3 5H5",
  professional: "M5 21v-2a4 4 0 0 1 4-4h6a4 4 0 0 1 4 4v2 M16 7a4 4 0 1 1-8 0 4 4 0 0 1 8 0Z",
  audit: "M5 3h14v18H5z M8 8h8 M8 12h8 M8 16h5",
  overview: "M3 3h7v7H3z M14 3h7v7h-7z M3 14h7v7H3z M14 14h7v7h-7z",
  explore: "m21 21-4.3-4.3 M19 11a8 8 0 1 1-16 0 8 8 0 0 1 16 0Z",
  favorites: "M20.8 4.6a5.5 5.5 0 0 0-7.8 0L12 5.7l-1.1-1.1a5.5 5.5 0 0 0-7.8 7.8l1.1 1.1L12 21l7.8-7.5 1.1-1.1a5.5 5.5 0 0 0-.1-7.8Z",
  properties: "m3 10 9-7 9 7v10H3z M9 20v-6h6v6",
  inquiries: "M5 3h14v18H5z M8 8h8 M8 12h8 M8 16h5",
  conversations: "M21 11.5a8.5 8.5 0 0 1-8.5 8.5H4l1.5-4A8.5 8.5 0 1 1 21 11.5Z M9 11h6",
  assignments: "M4 6h15m-4-4 4 4-4 4 M20 18H5m4-4-4 4 4 4",
  users: "M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2 M13 7a4 4 0 1 1-8 0 4 4 0 0 1 8 0Z M22 21v-2a4 4 0 0 0-3-4 M17 3a4 4 0 0 1 0 8",
  notifications: "M18 8a6 6 0 0 0-12 0c0 7-3 8-3 9h18c0-1-3-2-3-9 M10 21h4",
  profile: "M5 21v-2a4 4 0 0 1 4-4h6a4 4 0 0 1 4 4v2 M16 7a4 4 0 1 1-8 0 4 4 0 0 1 8 0Z",
  logout: "M11 3H4v18h7 M10 12h11m-4-4 4 4-4 4"
};

export function navigationIcon(key) {
  const svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
  svg.setAttribute("viewBox", "0 0 24 24");
  svg.setAttribute("width", "18");
  svg.setAttribute("height", "18");
  svg.setAttribute("aria-hidden", "true");
  svg.setAttribute("fill", "none");
  svg.setAttribute("stroke", "currentColor");
  svg.setAttribute("stroke-width", "1.6");
  svg.setAttribute("stroke-linecap", "round");
  svg.setAttribute("stroke-linejoin", "round");
  const path = document.createElementNS(svg.namespaceURI, "path");
  path.setAttribute("d", ICON_PATHS[key]);
  svg.append(path);
  return svg;
}
