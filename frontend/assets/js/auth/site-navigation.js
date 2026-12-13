import { mountPublicNavigation } from "./public-navigation.js";
import { mountWorkspaceNavigation } from "../dashboard/workspace-navigation.js";

let render;

export function renderSiteNavigation(state) {
  if (!render) {
    const header = document.querySelector("[data-site-header]");
    if (!header) return;
    const sidebar = document.querySelector("[data-dash-sidebar]");
    if (header.hasAttribute("data-public-header")) render = mountPublicNavigation(header);
    else if (sidebar) render = mountWorkspaceNavigation(header, sidebar);
  }
  render?.(state);
}
