import { checkSession, clearSessionState } from "./auth-service.js";
import { getAuthState, subscribe } from "./auth-state.js";
import { runChatTeardowns } from "../chat/chat-lifecycle.js";

const INTERVAL_MS = 30000;
let initialized = false;

export function isProtectedPage(path) {
  return path.startsWith("/dashboard/") || path === "/favorites.html";
}

/** Identity checks are passive under S8-D13. No timer grants server activity. */
export function initProtectedSessionLifecycle() {
  if (initialized || !isProtectedPage(location.pathname)) return;
  initialized = true;
  let previous = getAuthState().user;
  let covered = false;
  let ending = false;
  let timer;
  let checking = null;

  function cover() {
    covered = true;
    document.body.style.setProperty("display", "none", "important");
    document.querySelectorAll('input[type="password"]')
      .forEach((input) => { input.value = ""; });
  }

  function reveal() {
    covered = false;
    document.body.style.removeProperty("display");
  }

  async function verify() {
    if (checking || ending || document.hidden || !getAuthState().user) return;
    checking = checkSession();
    try {
      const result = await checking;
      if (ending || document.hidden) return;
      if (result === "valid" && covered) reveal();
      if (result === "unknown" && covered) {
        // Reload the normal page guard rather than exposing its cached DOM.
        location.reload();
      }
    } finally {
      checking = null;
    }
  }

  const unsubscribe = subscribe((state) => {
    const prior = previous;
    previous = state.user;
    if (!prior || ending || (state.user?.id === prior.id && state.user?.role === prior.role)) return;
    ending = true;
    cover();
    runChatTeardowns();
    window.clearInterval(timer);
    if (state.user) {
      location.reload();
      return;
    }
    // Let an explicit logout finish its own home redirect.
    if (document.querySelector("[data-auth-logout]:disabled")) return;
    const target = "/login.html?expired=1&next=" +
      encodeURIComponent(location.pathname + location.search);
    location.replace(target);
  });
  timer = window.setInterval(verify, INTERVAL_MS);
  document.addEventListener("visibilitychange", () => {
    if (document.hidden && getAuthState().user) cover();
    if (!document.hidden) void verify();
  });
  window.addEventListener("pagehide", () => {
    ending = true;
    cover();
    runChatTeardowns();
    window.clearInterval(timer);
    unsubscribe();
  });
  window.addEventListener("pageshow", (event) => {
    if (event.persisted) {
      cover();
      clearSessionState();
      location.reload();
    }
  });
}
