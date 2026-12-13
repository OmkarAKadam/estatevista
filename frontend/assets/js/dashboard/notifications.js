import { apiRequest } from "../core/api.js";
import { clearSessionState } from "../auth/auth-service.js";
import { getAuthRevision, getAuthState, subscribe } from "../auth/auth-state.js";
import { joinChatConnection } from "../chat/chat-hub.js";

const EVENTS = new Set(["NOTIFICATION_CREATED", "NOTIFICATION_READ", "NOTIFICATIONS_READ_ALL"]);

export function isNotificationHint(event) {
  return event?.destination === "/user/queue/notifications" && EVENTS.has(event.frame?.eventType);
}

export function notificationLink(role, item) {
  if (item.resourceType === "PROPERTY_VISIT" && ["BUYER", "AGENT", "ADMIN"].includes(role)) {
    return "/dashboard/" + role.toLowerCase() + "/visits.html";
  }
  if (item.resourceType === "PROPERTY_REPORT" && ["BUYER", "ADMIN"].includes(role)) {
    return "/dashboard/" + role.toLowerCase() + "/reports.html";
  }
  if (role === "AGENT" && item.resourceType === "PROPERTY" &&
      ["REPORT_WARNING", "REPORT_UNPUBLISHED"].includes(item.type)) {
    return "/dashboard/agent/properties.html";
  }
  if (["BUYER", "AGENT"].includes(role) && item.type === "NEW_MESSAGE" &&
      item.resourceType === "CONVERSATION" &&
      typeof item.resourceId === "string" &&
      /^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/i.test(item.resourceId)) {
    return "/dashboard/" + role.toLowerCase() + "/conversation.html?id=" + item.resourceId;
  }
  return null;
}

export function notificationPage(page, unreadOnly, signal) {
  return apiRequest("/notifications?page=" + page + "&size=20" + (unreadOnly ? "&isRead=false" : ""), { signal });
}

export function readNotifications(id, signal) {
  const suffix = id ? "/" + encodeURIComponent(id) + "/read" : "/read-all";
  return apiRequest("/notifications" + suffix, { method: "PATCH", signal });
}

let current = null;

export function signalNotificationChange() {
  current?.refresh(true);
}

export function mountNotificationIndicator(link, user, badge = null, { realtime = true } = {}) {
  if (current?.link === link) return current.dispose;
  current?.dispose();
  const revision = getAuthRevision();
  const controller = new AbortController();
  let timer;
  let busy = false;
  let dirty = false;
  let refreshHistory = false;
  let earliest = 0;
  let socket;
  let disposed = false;

  const refresh = (history = false) => {
    refreshHistory ||= history;
    if (document.hidden || disposed) return;
    if (busy) {
      dirty = true;
      return;
    }
    if (timer !== undefined) return;
    timer = window.setTimeout(update, Math.min(2147483647, Math.max(400, earliest - Date.now())));
  };

  async function update() {
    timer = undefined;
    if (disposed || document.hidden) return;
    busy = true;
    const reconcileHistory = refreshHistory;
    refreshHistory = false;
    try {
      const { data } = await apiRequest("/notifications/unread-count", { signal: controller.signal });
      if (disposed || getAuthRevision() !== revision) return;
      const count = data.count;
      if (badge) {
        badge.textContent = count ? String(count) : "";
        badge.hidden = !count;
        link.setAttribute("aria-label", count ? `Notifications, ${count} unread` : "Notifications");
      } else {
        link.textContent = count ? "Notifications (" + count + ")" : "Notifications";
      }
      if (reconcileHistory) document.dispatchEvent(new Event("estatevista:notification-refresh"));
      earliest = 0;
    } catch (error) {
      if (disposed) return;
      if (error.status === 401) clearSessionState();
      if (error.status === 403) dispose();
      if (error.status === 429) earliest = Date.now() + (error.retryAfterMs ?? 30000);
    } finally {
      busy = false;
      if (dirty) {
        dirty = false;
        refresh();
      }
    }
  }

  const visibility = () => {
    if (!document.hidden) refresh(true);
  };
  const interval = window.setInterval(() => refresh(true), 45000);
  const unsubscribe = subscribe((state) => {
    if (state.user?.id !== user.id || getAuthRevision() !== revision) dispose();
  });
  function dispose() {
    if (disposed) return;
    disposed = true;
    controller.abort();
    window.clearTimeout(timer);
    window.clearInterval(interval);
    socket?.destroy();
    unsubscribe();
    if (badge) {
      badge.hidden = true;
      link.setAttribute("aria-label", "Notifications");
    } else {
      link.textContent = "Notifications";
    }
    document.removeEventListener("visibilitychange", visibility);
    window.removeEventListener("pagehide", dispose);
    if (current?.dispose === dispose) current = null;
  }
  document.addEventListener("visibilitychange", visibility);
  window.addEventListener("pagehide", dispose);
  current = { link, refresh, dispose };
  if (realtime && (user.role === "BUYER" || user.role === "AGENT")) {
    socket = joinChatConnection({
      onEvent: (event) => { if (isNotificationHint(event)) refresh(true); },
      onReconnect: () => refresh(true),
      onStatus: (status) => { if (status === "auth_failure") refresh(true); }
    });
  }
  refresh();
  return dispose;
}
