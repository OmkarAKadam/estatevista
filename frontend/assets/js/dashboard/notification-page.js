import { notificationLink, notificationPage, readNotifications, signalNotificationChange } from "./notifications.js";
import { el, button, errorMessage, formatDate, link, pagination, panel, statusRegion, showStatus } from "./ui.js";

export async function mountNotifications(context) {
  const status = statusRegion();
  const list = el("ul", { className: "stage-list" });
  const pages = el("div");
  const filter = el("select", { className: "form-select", attributes: { "aria-label": "Notification filter" } }, [
    el("option", { text: "All notifications", value: "all" }),
    el("option", { text: "Unread only", value: "unread" })
  ]);
  const bulk = button("Mark all as read", () => mutate(null));
  const retry = button("Try again", () => load(page));
  retry.hidden = true;
  let page = 0;
  let sequence = 0;
  let mutating = false;
  let loaded = false;
  let pendingRead;

  async function load(target, quiet = false) {
    const version = ++sequence;
    pendingRead?.abort();
    pendingRead = new AbortController();
    const signal = AbortSignal.any([context.signal, pendingRead.signal]);
    page = target;
    retry.hidden = true;
    if (!quiet) {
      list.replaceChildren();
      pages.replaceChildren();
      showStatus(status, "Loading notifications…", "loading");
    }
    try {
      const { data, meta } = await notificationPage(page, filter.value === "unread", signal);
      if (!context.active() || version !== sequence) return;
      if (!data.length && page > 0 && meta.totalPages <= page) {
        return load(Math.max(0, meta.totalPages - 1), quiet);
      }
      loaded = true;
      showStatus(status, data.length ? "" :
        filter.value === "unread" ? "You have no unread notifications." : "You have no notifications.", "empty");
      let lastDate;
      list.replaceChildren(...data.flatMap((item) => {
        const date = new Date(item.createdAt);
        const day = Number.isFinite(date.getTime()) ? date.toLocaleDateString(undefined, { dateStyle: "long" }) : null;
        const group = day && day !== lastDate
          ? el("li", { className: "workspace-notifications__date", text: day })
          : null;
        lastDate = day;
        const url = notificationLink(context.user.role, item);
        const title = url ? link(item.title, url) : el("strong", { text: item.title });
        const description = el("div", {}, [
          el("div", { className: "stage-actions" }, [
            title,
            item.isRead ? null : el("span", { className: "workspace-notification-state", text: "Unread" })
          ]),
          el("p", { text: item.body }),
          el("time", { className: "stage-time", text: formatDate(item.createdAt), attributes: { datetime: item.createdAt } })
        ]);
        const row = el("li", { className: item.isRead ? "" : "stage-list__unread" }, [
          description, item.isRead ? null : button("Mark as read", () => mutate(item.id))
        ]);
        return group ? [group, row] : [row];
      }));
      const nav = pagination(meta, load);
      pages.replaceChildren(...(nav ? [nav] : []));
    } catch (error) {
      if (!context.active() || version !== sequence) return;
      if (error.status === 401 || error.status === 403) context.fail(error);
      else {
        showStatus(status, errorMessage(error), "error");
        retry.hidden = false;
      }
    }
  }

  async function mutate(id) {
    if (mutating || !context.active()) return;
    mutating = true;
    const restoreRowFocus = list.contains(document.activeElement);
    const controls = [bulk, ...list.querySelectorAll("button")];
    controls.forEach((control) => { control.disabled = true; });
    try {
      await readNotifications(id, context.signal);
      if (context.active()) {
        await load(page, true);
        if (context.active() && !status.textContent) {
          showStatus(status, id ? "Notification marked as read." : "Notifications marked as read.", "success");
        }
        if (context.active() && restoreRowFocus) {
          (list.querySelector("button") || filter).focus();
        }
        signalNotificationChange();
      }
    } catch (error) {
      if (!context.active()) return;
      if (error.status === 401 || error.status === 403) context.fail(error);
      else showStatus(status, errorMessage(error), "error");
    } finally {
      mutating = false;
      if (context.active()) controls.forEach((control) => { control.disabled = false; });
    }
  }

  filter.addEventListener("change", () => load(0));
  document.addEventListener("estatevista:notification-refresh", () => {
    if (!mutating && loaded) void load(page, true);
  }, { signal: context.signal });
  const history = panel("Notification history", [
    el("div", { className: "stage-toolbar" }, [el("label", { className: "mgmt-field" }, [
      el("span", { text: "Show" }), filter
    ]), bulk]), status, retry, list, pages
  ]);
  history.classList.add("workspace-notifications");
  context.show(history);
  await load(0);
}
