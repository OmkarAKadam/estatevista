/**
 * Reusable compact property table actions for management workspaces.
 * The menu is portaled to the document body so table scroll containers cannot
 * clip it. Callers provide their existing status/archive workflow handlers.
 */
import { element } from "./dom.js";
import { permittedTransitions, transitionLabel } from "./constants.js";

let menuSequence = 0;

function propertyHref(role, page, id) {
  return `/dashboard/${role.toLowerCase()}/${page}.html?id=${encodeURIComponent(id)}`;
}

export function createPropertyTableActions(row, { role, onAction }) {
  const id = row.id;
  const title = row.title || "Untitled property";
  const editHref = propertyHref(role, "property-edit", id);
  const group = element("div", { className: "property-table-actions" });
  const edit = element("a", {
    className: "btn btn-sm btn-outline-primary property-table-edit",
    text: "Edit",
    attributes: { href: editHref }
  });
  const trigger = element("button", {
    className: "btn btn-sm btn-outline-secondary property-table-menu-trigger",
    text: "More",
    type: "button",
    attributes: {
      "aria-haspopup": "menu",
      "aria-expanded": "false",
      "aria-label": `More actions for ${title}`
    },
    dataset: { propertyMenuTrigger: "", propertyId: id }
  });
  group.append(edit, trigger);

  const menuItems = [];
  menuItems.push(element("a", {
    className: "property-table-menu__item",
    text: "Manage images",
    attributes: { href: propertyHref(role, "property-images", id), role: "menuitem", tabindex: "-1" }
  }));
  permittedTransitions(row, role).forEach((status) => {
    menuItems.push(element("button", {
      className: "property-table-menu__item",
      text: transitionLabel(status),
      type: "button",
      attributes: { role: "menuitem", tabindex: "-1" },
      dataset: { action: "status" }
    }));
  });
  if (role === "ADMIN" && row.status !== "ARCHIVED") {
    menuItems.push(element("button", {
      className: "property-table-menu__item property-table-menu__item--danger",
      text: "Archive",
      type: "button",
      attributes: { role: "menuitem", tabindex: "-1" },
      dataset: { action: "archive" }
    }));
  }

  trigger.addEventListener("click", () => {
    const menu = element("div", {
      className: "property-table-menu",
      attributes: { role: "menu", "aria-label": `Actions for ${title}` }
    }, menuItems);
    const menuId = `property-actions-${++menuSequence}`;
    menu.id = menuId;
    trigger.setAttribute("aria-controls", menuId);
    trigger.setAttribute("aria-expanded", "true");
    document.body.append(menu);

    const items = () => Array.from(menu.querySelectorAll('[role="menuitem"]'));
    const place = () => {
      const rect = trigger.getBoundingClientRect();
      const width = menu.offsetWidth;
      const left = Math.max(8, Math.min(rect.right - width, window.innerWidth - width - 8));
      menu.style.left = `${left}px`;
      menu.style.top = `${Math.max(8, Math.min(rect.bottom + 6, window.innerHeight - menu.offsetHeight - 8))}px`;
    };
    let dismissed = false;
    const close = (restoreFocus = false) => {
      if (dismissed) return;
      dismissed = true;
      menu.remove();
      trigger.setAttribute("aria-expanded", "false");
      trigger.removeAttribute("aria-controls");
      document.removeEventListener("pointerdown", outside);
      document.removeEventListener("keydown", keydown);
      window.removeEventListener("resize", closeOnViewportChange);
      window.removeEventListener("scroll", closeOnViewportChange, true);
      if (restoreFocus && trigger.isConnected) trigger.focus();
    };
    const closeOnViewportChange = () => close(false);
    const outside = (event) => {
      if (!menu.contains(event.target) && !trigger.contains(event.target)) close(false);
    };
    const keydown = (event) => {
      if (event.key === "Escape") {
        event.preventDefault();
        close(true);
        return;
      }
      const current = items();
      const index = current.indexOf(document.activeElement);
      let target = null;
      if (event.key === "ArrowDown") target = current[(index + 1 + current.length) % current.length];
      if (event.key === "ArrowUp") target = current[(index - 1 + current.length) % current.length];
      if (event.key === "Home") target = current[0];
      if (event.key === "End") target = current[current.length - 1];
      if (target) {
        event.preventDefault();
        target.focus();
      }
      if (event.key === "Tab") close(true);
    };
    menu.addEventListener("click", (event) => {
      const item = event.target.closest('[role="menuitem"]');
      if (!item) return;
      if (item.tagName === "BUTTON") {
        event.preventDefault();
        const action = item.dataset.action;
        close(false);
        Promise.resolve(onAction?.(action, id, trigger)).finally(() => {
          if (trigger.isConnected) trigger.focus();
          else {
            const refreshed = document.querySelector(`[data-property-menu-trigger][data-property-id="${CSS.escape(id)}"]`);
            (refreshed || document.querySelector("[data-list-filters] select, [data-list-filters] input"))?.focus();
          }
        });
      } else {
        close(false);
      }
    });
    place();
    document.addEventListener("pointerdown", outside);
    document.addEventListener("keydown", keydown);
    window.addEventListener("resize", closeOnViewportChange);
    window.addEventListener("scroll", closeOnViewportChange, true);
    items()[0]?.focus();
  });
  return group;
}
