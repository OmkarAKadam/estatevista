import { mountPublicNavigation } from "./public-navigation.js";
import { overviewUrl, roleLinks } from "../dashboard/navigation.js";
import { mountNotificationIndicator } from "../dashboard/notifications.js";
import { element } from "../management/dom.js";

const publicLinks = [["Home", "/index.html"], ["Browse Properties", "/properties.html"]];
let primary;
let account;
let disposeNotifications;
let renderPublic;

function route(path) {
  return path.endsWith("/") ? path + "index.html" : path;
}

function navLink(label, href, active) {
  const page = route(location.pathname);
  const current = active ?? (page === href || (href === "/properties.html" && page === "/property-details.html"));
  return element("a", {
    className: "site-nav__link nav-link",
    text: label,
    attributes: { href, "aria-current": current ? "page" : null }
  });
}

function navItem(link) {
  return element("li", { className: "nav-item" }, [link]);
}

function buildHeader() {
  const header = document.querySelector("[data-site-header]");
  if (!header) return false;
  header.classList.add("app-header");

  const brand = element("a", { className: "site-brand", attributes: { href: "/index.html" } }, [
    element("img", {
      className: "site-brand__wordmark",
      attributes: { src: "/assets/images/brand/estatevista-wordmark.svg", alt: "EstateVista", width: "1063", height: "266" }
    })
  ]);
  const toggle = element("button", {
    className: "navbar-toggler site-nav__toggle", type: "button",
    attributes: { "aria-label": "Open navigation menu", "aria-controls": "primaryNav", "aria-expanded": "false" }
  }, [element("span", { className: "site-nav__bar", attributes: { "aria-hidden": "true" } })]);
  primary = element("ul", { className: "navbar-nav site-nav__list" });
  account = element("div", { className: "site-auth", attributes: { "data-auth-nav": "" } });
  const workspace = element("div", { attributes: { "data-mobile-workspace": "", hidden: "" } });
  const panel = element("div", { id: "primaryNav", className: "navbar-collapse site-nav__panel" }, [
    primary, account, workspace
  ]);
  header.replaceChildren(element("nav", {
    className: "navbar navbar-expand-lg site-nav",
    attributes: { "aria-label": "Primary" }
  }, [element("div", { className: "container ev-container" }, [brand, toggle, panel])]));

  const narrow = window.matchMedia("(max-width: 991.98px)");
  function setOpen(open) {
    toggle.setAttribute("aria-expanded", String(open));
    panel.inert = narrow.matches && !open;
    toggle.setAttribute("aria-label", open ? "Close navigation menu" : "Open navigation menu");
  }
  function isOpen() {
    return narrow.matches && toggle.getAttribute("aria-expanded") === "true";
  }
  toggle.addEventListener("click", () => setOpen(!isOpen()));
  narrow.addEventListener("change", () => setOpen(false));
  header.addEventListener("focusout", (event) => {
    if (isOpen() && event.relatedTarget && !header.contains(event.relatedTarget)) setOpen(false);
  });
  document.addEventListener("click", (event) => {
    if (isOpen() && !header.contains(event.target)) {
      if (panel.contains(document.activeElement)) toggle.focus();
      setOpen(false);
    }
  });
  document.addEventListener("keydown", (event) => {
    if (event.key !== "Escape" || !isOpen()) return;
    event.preventDefault();
    setOpen(false);
    toggle.focus();
  });
  panel.addEventListener("click", (event) => {
    if (isOpen() && event.target.closest("a")) setOpen(false);
  });
  function updateElevation() {
    header.classList.toggle("is-scrolled", window.scrollY > 4);
  }
  window.addEventListener("scroll", updateElevation, { passive: true });
  updateElevation();
  setOpen(false);
  return true;
}

export function renderSiteNavigation(state) {
  if (!primary && !renderPublic) {
    const header = document.querySelector("[data-public-header]");
    if (header) renderPublic = mountPublicNavigation(header);
  }
  if (renderPublic) return renderPublic(state);
  const firstRender = !primary;
  if (firstRender && !buildHeader()) return;
  const links = publicLinks.map(([label, href]) => navItem(navLink(label, href)));
  if (firstRender && state.status === "unknown") {
    primary.replaceChildren(...links);
    return;
  }

  disposeNotifications?.();
  disposeNotifications = null;
  const user = state.status === "authenticated" ? state.user : null;
  const page = route(location.pathname);
  const dashboard = user ? overviewUrl(user.role) : null;
  const rail = document.querySelector("[data-dash-sidebar]");
  const workspacePage = Boolean(rail && user && (
    page.startsWith(dashboard.replace(/index\.html$/, "")) ||
    (user.role === "BUYER" && page === "/favorites.html")
  ));
  if (rail) document.body.toggleAttribute("data-workspace-unavailable", !workspacePage);
  const controls = [];
  if (user) {
    links.push(navItem(navLink("Dashboard", dashboard, page === dashboard || workspacePage)));
    const messages = roleLinks(user.role).find(([key]) => key === "conversations");
    if (messages) {
      const [, label, href] = messages;
      links.push(navItem(navLink(label, href, /^\/dashboard\/(buyer|agent)\/conversations?\.html$/.test(location.pathname))));
    }
    const notifications = navLink("Notifications", "/dashboard/notifications.html");
    const badge = element("span", { className: "site-nav__count", attributes: { hidden: "" } });
    notifications.append(badge);
    links.push(navItem(notifications));
    // Keep the existing workspace indicator on the shared STOMP hub.
    // Public browsing needs only the Notifications destination.
    if (document.body.classList.contains("mgmt-shell")) {
      disposeNotifications = mountNotificationIndicator(notifications, user, badge);
    }
    controls.push(navLink("Profile", "/dashboard/profile.html"), element("button", {
      className: "btn btn-outline-secondary btn-sm site-auth__logout",
      text: "Log out", type: "button", attributes: { "data-auth-logout": "" }
    }));
  } else {
    links.push(navItem(navLink("About us", "/about.html")), navItem(navLink("Contact us", "/contact.html")));
    controls.push(navLink("Log in", "/login.html"), element("a", {
      className: "btn btn-primary btn-sm site-auth__cta", text: "Create account",
      attributes: { href: "/register.html", "aria-current": page === "/register.html" ? "page" : null }
    }));
    setMobileWorkspaceLinks([]);
  }
  controls.push(element("p", {
    className: "site-auth__error",
    attributes: { "data-auth-error": "", role: "alert", tabindex: "-1", hidden: "" }
  }));
  primary.replaceChildren(...links);
  account.replaceChildren(...controls);
}

export function setMobileWorkspaceLinks(entries, active) {
  const workspace = document.querySelector("[data-mobile-workspace]");
  if (!workspace) return;
  const focusedHref = workspace.contains(document.activeElement) ? document.activeElement.getAttribute("href") : null;
  const links = entries.map(([key, label, href]) => navLink(label, href, key === active));
  workspace.replaceChildren(
    element("p", { className: "site-nav__workspace-label", text: "Workspace" }),
    element("ul", { className: "navbar-nav" }, links.map(navItem))
  );
  workspace.hidden = links.length === 0;
  if (focusedHref) links.find((link) => link.getAttribute("href") === focusedHref)?.focus();
}
