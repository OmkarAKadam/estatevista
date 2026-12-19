import { overviewUrl, ROLE_NAMES } from "./navigation.js";
import { mountNotificationIndicator } from "./notifications.js";
import { element } from "../management/dom.js";
import { createIcon } from "../ui-icons.js";

const desktop = "(min-width: 992px)";

export function mountWorkspaceNavigation(header, sidebar) {
  const breakpoint = window.matchMedia(desktop);
  const toggle = element("button", {
    type: "button", className: "workspace-topbar__toggle",
    attributes: { "aria-label": "Open workspace navigation", "aria-controls": sidebar.id, "aria-expanded": "false" }
  }, [createIcon("menu")]);
  const title = document.body.dataset.workspaceTitle ||
    document.title.replace(/\s*[|—–]\s*EstateVista.*$/i, "");
  const context = element("div", { className: "workspace-topbar__context" }, [
    element("span", { className: "workspace-topbar__section", text: "Workspace" }),
    element("span", { className: "workspace-topbar__title", text: title })
  ]);
  const account = element("div", { className: "workspace-topbar__account", attributes: { "data-auth-nav": "" } });
  header.replaceChildren(toggle, context, account);

  let disposeNotifications;
  let disclosure;
  let summary;

  function drawerOpen() {
    return sidebar.hasAttribute("data-open");
  }

  function setDrawer(open) {
    const visible = open && !breakpoint.matches && !sidebar.hidden;
    sidebar.toggleAttribute("data-open", visible);
    sidebar.inert = !breakpoint.matches && !visible;
    toggle.setAttribute("aria-expanded", String(visible));
    toggle.setAttribute("aria-label", visible ? "Close workspace navigation" : "Open workspace navigation");
  }

  function closeDrawer(restore = false) {
    setDrawer(false);
    if (restore) (breakpoint.matches ? header.querySelector("a, summary") : toggle)?.focus();
  }

  toggle.addEventListener("click", () => {
    setDrawer(!drawerOpen());
    if (drawerOpen()) sidebar.querySelector("[data-workspace-close]").focus();
  });
  sidebar.addEventListener("click", (event) => {
    if (event.target.closest("[data-workspace-close]")) closeDrawer(true);
    else if (event.target.closest("a")) closeDrawer();
  });
  breakpoint.addEventListener("change", () => {
    const hadFocus = sidebar.contains(document.activeElement) || document.activeElement === toggle;
    closeDrawer(hadFocus);
  });
  document.addEventListener("focusin", (event) => {
    if (drawerOpen() && event.target !== toggle && !sidebar.contains(event.target)) closeDrawer();
  });
  document.addEventListener("click", (event) => {
    if (drawerOpen() && !toggle.contains(event.target) && !sidebar.contains(event.target)) {
      closeDrawer(sidebar.contains(document.activeElement));
    }
    if (disclosure?.open && !disclosure.contains(event.target)) disclosure.open = false;
  });
  document.addEventListener("keydown", (event) => {
    if (event.key !== "Escape") return;
    if (drawerOpen()) {
      event.preventDefault();
      closeDrawer(true);
    } else if (disclosure?.open) {
      event.preventDefault();
      disclosure.open = false;
      summary.focus();
    }
  });
  setDrawer(false);

  for (const [selector, icon] of [
    ["[data-chat-empty]", "conversations"], ["[data-inquiry-empty]", "inquiries"],
    ["#favoritesEmpty", "favorites"], ["[data-list-empty], [data-image-empty]", "explore"]
  ]) {
    document.querySelectorAll(selector).forEach((region) => {
      const glyph = createIcon(icon);
      glyph.classList.add("ev-state-icon");
      region.prepend(glyph);
    });
  }

  const link = (text, href, icon) => element("a", {
    attributes: { href, "aria-current": location.pathname === href ? "page" : null }
  }, [icon ? createIcon(icon, { size: 18 }) : null, text]);

  return function render(state) {
    const restore = account.contains(document.activeElement);
    disposeNotifications?.();
    disposeNotifications = undefined;
    disclosure = undefined;
    summary = undefined;
    const user = state.status === "authenticated" && Object.hasOwn(ROLE_NAMES, state.user?.role) &&
      (!state.user.accountStatus || state.user.accountStatus === "ACTIVE") ? state.user : null;

    if (!user) {
      if (state.status === "anonymous") document.body.setAttribute("data-workspace-unavailable", "");
      closeDrawer();
      account.replaceChildren(link("Visit EstateVista", "/index.html"));
      if (restore) account.firstElementChild.focus();
      return;
    }

    const label = ROLE_NAMES[user.role];
    const name = [user.firstName, user.lastName].filter(Boolean).join(" ").trim() || label;
    const badge = element("span", { className: "site-nav__count", attributes: { hidden: "", "aria-hidden": "true" } });
    const notifications = element("a", {
      className: "workspace-topbar__notice",
      attributes: { href: "/dashboard/notifications.html", "aria-label": "Notifications",
        "aria-current": location.pathname === "/dashboard/notifications.html" ? "page" : null }
    }, [createIcon("notifications", { size: 20 }), badge]);
    summary = element("summary", { className: "workspace-topbar__trigger" }, [
      element("span", { className: "workspace-topbar__avatar", text: Array.from(name)[0].toUpperCase(),
        attributes: { "aria-hidden": "true" } }),
      element("span", { className: "workspace-topbar__name", text: name }),
      element("span", { className: "visually-hidden", text: "account menu" }),
      createIcon("chevron-down", { size: 16 })
    ]);
    disclosure = element("details", { className: "workspace-account" }, [summary,
      element("div", { className: "workspace-account__panel" }, [
        element("strong", { text: name }),
        element("p", { className: "ev-meta", text: label }),
        link("Dashboard", overviewUrl(user.role), "overview"),
        link("Profile", "/dashboard/profile.html", "profile"),
        link("Visit EstateVista", "/index.html", "explore"),
        element("button", { type: "button", attributes: { "data-auth-logout": "" } }, [
          createIcon("logout", { size: 18 }), element("span", { text: "Log out", attributes: { "data-auth-logout-label": "" } })
        ]),
        element("p", { className: "ev-field-error", attributes: { "data-auth-error": "", role: "alert", tabindex: "-1", hidden: "" } })
      ])
    ]);
    account.replaceChildren(notifications, disclosure);
    if (restore) summary.focus();
    disposeNotifications = mountNotificationIndicator(notifications, user, badge);
  };
}
