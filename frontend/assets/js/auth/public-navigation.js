import { apiRequest } from "../core/api.js";
import { overviewUrl, roleLinks, ROLE_NAMES } from "../dashboard/navigation.js";
import { mountNotificationIndicator } from "../dashboard/notifications.js";
import { element } from "../management/dom.js";
import { createIcon } from "../ui-icons.js";

const desktopShortcuts = {
  BUYER: ["visits", "conversations"],
  AGENT: ["properties", "visits", "conversations"],
  ADMIN: ["properties", "visits"]
};

function icon(name) {
  const svg = createIcon(name);
  svg.classList.add("ev-icon", "ev-icon--inline");
  return svg;
}

function link(text, href, glyph, className) {
  return element("a", {
    className,
    attributes: { href, "aria-current": location.pathname === href ? "page" : null }
  }, [glyph && icon(glyph), text]);
}

function item(child, className) {
  return element("li", { className }, [child]);
}

export function mountPublicNavigation(header) {
  const panel = header.querySelector("#primaryNav");
  const toggle = header.querySelector(".public-nav__toggle");
  const slot = header.querySelector("[data-auth-nav]");
  const toolbar = header.querySelector(".public-nav__toolbar");
  const footer = document.querySelector("[data-footer-account]");
  const guestControls = [...slot.childNodes];
  const guestFooter = footer ? [...footer.childNodes] : [];
  const desktop = window.matchMedia("(min-width: 992px)");
  let trigger;
  let quickLinks;
  let dropdown;
  let disposeNotifications;
  let ownerCheck;

  function setAccountOpen(open, restoreFocus = false) {
    if (!trigger) return;
    trigger.setAttribute("aria-expanded", String(open));
    dropdown.inert = desktop.matches && !open;
    if (restoreFocus) trigger.focus();
  }

  function accountOpen() {
    return trigger?.getAttribute("aria-expanded") === "true";
  }

  function setNavigationOpen(open, restoreFocus = false) {
    toggle.setAttribute("aria-expanded", String(open));
    toggle.setAttribute("aria-label", open ? "Close navigation menu" : "Open navigation menu");
    panel.inert = !desktop.matches && !open;
    if (restoreFocus) toggle.focus();
  }

  function navigationOpen() {
    return toggle.getAttribute("aria-expanded") === "true";
  }

  toggle.addEventListener("click", () => setNavigationOpen(!navigationOpen()));
  panel.addEventListener("click", (event) => {
    if (navigationOpen() && event.target.closest("a")) setNavigationOpen(false);
  });

  function placeQuickLinks() {
    if (!quickLinks) return;
    if (desktop.matches) slot.prepend(quickLinks);
    else toolbar.append(quickLinks);
  }

  desktop.addEventListener("change", () => {
    const focus = document.activeElement;
    const inside = panel.contains(focus);
    const focusedQuickLink = quickLinks?.contains(focus);
    const movingToDesktop = desktop.matches;
    setNavigationOpen(false);
    setAccountOpen(false);
    placeQuickLinks();
    if (focusedQuickLink) {
      focus.focus();
    } else if (movingToDesktop && (inside || focus === toggle)) {
      (trigger ?? panel.querySelector("a")).focus();
    } else if (!movingToDesktop && inside) {
      toggle.focus();
    }
  });

  header.addEventListener("focusout", (event) => {
    if (!event.relatedTarget) return;
    if (accountOpen() && event.relatedTarget !== trigger && !dropdown.contains(event.relatedTarget)) setAccountOpen(false);
    if (navigationOpen() && !header.contains(event.relatedTarget)) setNavigationOpen(false);
  });

  document.addEventListener("click", (event) => {
    if (accountOpen() && !trigger.contains(event.target) && !dropdown.contains(event.target)) {
      setAccountOpen(false, dropdown.contains(document.activeElement));
    }
    if (navigationOpen() && !header.contains(event.target)) {
      setNavigationOpen(false, panel.contains(document.activeElement));
    }
  });

  header.addEventListener("keydown", (event) => {
    if (event.key !== "Escape") return;
    if (accountOpen()) {
      event.preventDefault();
      setAccountOpen(false, true);
    } else if (navigationOpen()) {
      event.preventDefault();
      setNavigationOpen(false, true);
    }
  });

  function updateScroll() {
    header.classList.toggle("is-scrolled", window.scrollY > 16);
  }
  window.addEventListener("scroll", updateScroll, { passive: true });
  updateScroll();
  setNavigationOpen(false);
  header.dataset.publicEnhanced = "";

  document.querySelectorAll("[data-public-footer] [data-current-year]").forEach((node) => {
    node.textContent = String(new Date().getFullYear());
  });

  // The existing auth state subscriber calls this renderer on identity changes.
  return function render(state) {
    if (state.status === "unknown") return;
    const user = state.status === "authenticated" && Object.hasOwn(ROLE_NAMES, state.user?.role) ? state.user : null;
    if (!user && !trigger) return;

    const restoreFooterFocus = footer?.contains(document.activeElement);
    const restoreFocus = slot.contains(document.activeElement) || toolbar.contains(document.activeElement);
    disposeNotifications?.();
    ownerCheck?.abort();
    disposeNotifications = null;
    ownerCheck = null;
    trigger = null;
    dropdown = null;
    quickLinks = null;
    toolbar.replaceChildren();
    if (!user) {
      slot.replaceChildren(...guestControls);
      footer?.replaceChildren(...guestFooter);
      if (restoreFocus) (desktop.matches || navigationOpen() ? slot.querySelector("a") : toggle).focus();
      if (restoreFooterFocus) footer.querySelector("a").focus();
      return;
    }

    const names = [user.firstName, user.lastName].map((name) => name.trim()).filter(Boolean);
    const initials = names.map((name) => Array.from(name)[0].toLocaleUpperCase()).join("") ||
      ROLE_NAMES[user.role][0];
    const overview = overviewUrl(user.role);
    const profile = "/dashboard/profile.html";
    const badge = element("span", {
      className: "site-nav__count", attributes: { hidden: "", "aria-hidden": "true" }
    });
    const notifications = element("a", {
      className: "public-nav__icon-link",
      attributes: { href: "/dashboard/notifications.html", "aria-label": "Notifications" }
    }, [icon("notifications"), badge]);
    const favorites = user.role === "BUYER" ? element("a", {
      className: "public-nav__icon-link",
      attributes: { href: "/favorites.html", "aria-label": "Favorites" }
    }, [icon("favorites")]) : null;
    quickLinks = element("div", { className: "public-nav__quick" }, [favorites, notifications]);
    trigger = element("button", {
      className: "public-account__trigger", type: "button",
      attributes: { "aria-expanded": "false", "aria-controls": "publicAccount" }
    }, [
      element("span", { className: "public-account__initials", text: initials, attributes: { "aria-hidden": "true" } }),
      "Account", icon("chevron-down")
    ]);
    trigger.addEventListener("click", () => setAccountOpen(!accountOpen()));

    const links = element("ul", {
      className: "public-account__links", attributes: { "data-mobile-workspace": "" }
    }, [
      item(link("Dashboard", overview, "overview")), item(link("Profile", profile, "profile"))
    ]);
    for (const [key, label, href] of roleLinks(user.role)) {
      if (["overview", "explore", "profile", "notifications", "favorites"].includes(key)) continue;
      links.append(item(link(label, href, key), desktopShortcuts[user.role].includes(key) ? "" : "public-account__mobile-link"));
    }

    dropdown = element("div", { className: "public-account", id: "publicAccount" }, [
      element("div", { className: "public-account__identity" }, [
        element("strong", { text: names.join(" ") || "Your account" }),
        element("span", { text: ROLE_NAMES[user.role] })
      ]),
      links,
      element("div", { className: "public-account__actions" }, [
        link("Notifications", "/dashboard/notifications.html", "notifications"),
        element("button", {
          type: "button", attributes: { "data-auth-logout": "" }
        }, [icon("logout"), element("span", { text: "Log out", attributes: { "data-auth-logout-label": "" } })]),
        element("p", {
          className: "site-auth__error",
          attributes: { "data-auth-error": "", role: "alert", tabindex: "-1", hidden: "" }
        })
      ])
    ]);

    slot.replaceChildren(trigger, dropdown);
    placeQuickLinks();
    setAccountOpen(false);
    if (restoreFocus) (desktop.matches ? trigger : notifications).focus();
    footer?.replaceChildren(item(link("Dashboard", overview)), item(link("Profile", profile)),
      ...(favorites ? [item(link("Favorites", "/favorites.html"))] : []));
    if (restoreFooterFocus) footer.querySelector("a").focus();
    disposeNotifications = mountNotificationIndicator(notifications, user, badge, { realtime: false });

    // The workspace uses this same server-authorized read to detect owner access.
    if (user.role === "ADMIN") {
      ownerCheck = new AbortController();
      const { signal } = ownerCheck;
      apiRequest("/admin/users?page=0&size=1", { signal }).then((result) => {
        if (!signal.aborted && result?.success === true && Array.isArray(result.data)) {
          links.append(item(link("Account management", "/dashboard/admin/users.html", "users")));
        }
      }).catch(() => {});
    }
  };
}
