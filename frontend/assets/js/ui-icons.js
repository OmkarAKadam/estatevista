// EstateVista outline icons. Paths are fixed local data and share a 24px viewBox.
const ICON_PATHS = {
  menu: "M4 6h16 M4 12h16 M4 18h16",
  close: "m6 6 12 12 M18 6 6 18",
  warning: "M12 3 2 20h20L12 3Z M12 9v5 M12 17h.01",
  bed: "M3 19v-8h18v8 M3 16h18 M5 11V6h14v5 M8 11V9h8v2",
  bath: "M3 12h18v3a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4z M7 19l-1 2 M17 19l1 2 M6 12V6a2 2 0 0 1 4 0",
  area: "M3 4h18v16H3z M7 8h3 M7 12h2 M7 16h3",
  arrow: "M4 12h15m-6-6 6 6-6 6",
  "chevron-down": "m6 9 6 6 6-6",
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
  check: "m5 12 4 4L19 6",
  info: "M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0Z M12 11v5 M12 8h.01",
  pin: "M19 10c0 5-7 10-7 10S5 15 5 10a7 7 0 1 1 14 0Z M14 10a2 2 0 1 1-4 0 2 2 0 0 1 4 0Z",
  logout: "M11 3H4v18h7 M10 12h11m-4-4 4 4-4 4"
};

const SVG_NAMESPACE = "http://www.w3.org/2000/svg";

/** Supply a label only when surrounding text does not convey the icon's meaning. */
export function createIcon(name, { label, size = 24, strokeWidth = 1.75 } = {}) {
  if (!Object.hasOwn(ICON_PATHS, name)) throw new RangeError("Unknown EstateVista icon");

  const svg = document.createElementNS(SVG_NAMESPACE, "svg");
  svg.setAttribute("viewBox", "0 0 24 24");
  svg.setAttribute("width", String(size));
  svg.setAttribute("height", String(size));
  svg.setAttribute("focusable", "false");
  svg.setAttribute("fill", "none");
  svg.setAttribute("stroke", "currentColor");
  svg.setAttribute("stroke-width", String(strokeWidth));
  svg.setAttribute("stroke-linecap", "round");
  svg.setAttribute("stroke-linejoin", "round");

  if (label) {
    svg.setAttribute("role", "img");
    svg.setAttribute("aria-label", label);
  } else {
    svg.setAttribute("aria-hidden", "true");
  }

  const path = document.createElementNS(SVG_NAMESPACE, "path");
  path.setAttribute("d", ICON_PATHS[name]);
  svg.append(path);
  return svg;
}
