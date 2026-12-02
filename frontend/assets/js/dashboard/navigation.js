export const ROLE_NAMES = { BUYER: "Buyer", AGENT: "Agent", ADMIN: "Administrator" };

export function overviewUrl(role) {
  return Object.hasOwn(ROLE_NAMES, role) ? "/dashboard/" + role.toLowerCase() + "/" : "/index.html";
}

export function roleLinks(role) {
  const base = overviewUrl(role);
  const links = {
    BUYER: [
      ["explore", "Explore properties", "/properties.html"],
      ["favorites", "Favorites", "/favorites.html"],
      ["inquiries", "Inquiries", base + "inquiries.html"],
      ["conversations", "Messages", base + "conversations.html"]
    ],
    AGENT: [
      ["properties", "Assigned properties", base + "properties.html"],
      ["inquiries", "Inquiries", base + "inquiries.html"],
      ["conversations", "Messages", base + "conversations.html"]
    ],
    ADMIN: [
      ["properties", "Property administration", base + "properties.html"],
      ["assignments", "Assignments", base + "property-assignments.html"],
      ["inquiries", "Inquiry oversight", base + "inquiries.html"]
    ]
  };
  return [
    ["overview", "Overview", base],
    ...(links[role] ?? []),
    ["notifications", "Notifications", "/dashboard/notifications.html"],
    ["profile", "Profile", "/dashboard/profile.html"]
  ];
}
