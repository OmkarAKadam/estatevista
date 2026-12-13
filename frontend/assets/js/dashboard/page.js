import { initializeSession, clearSessionState } from "../auth/auth-service.js";
import { getAuthRevision, subscribe } from "../auth/auth-state.js";
import { initAuthNavigation } from "../auth/auth-ui.js";
import { initManagementShell } from "../management/management-shell.js";
import { ROLE_NAMES } from "./navigation.js";
import { el, errorMessage, showStatus } from "./ui.js";
import { mountOverview } from "./dashboard-page.js";
import { mountNotifications } from "./notification-page.js";
import { mountAccounts } from "./owner-page.js";
import { mountProfile } from "./profile-page.js";
import { mountVisits, mountReports, mountAudit, mountProfessional } from "./workflow-page.js";

const view = document.querySelector("[data-stage-view]");
const status = document.querySelector("[data-stage-status]");
const retry = document.querySelector("[data-stage-retry]");
const login = document.querySelector("[data-stage-login]");
const skeleton = el("div", { className: "workspace-loading", attributes: { "aria-hidden": "true", hidden: "" } },
  Array.from({ length: 3 }, () => el("span", { className: "ev-skeleton-shimmer" })));
status.after(skeleton);
const { stagePage, stageRole } = document.body.dataset;
const mounts = { overview: mountOverview, notifications: mountNotifications, users: mountAccounts, profile: mountProfile,
  visits: mountVisits, reports: mountReports, audit: mountAudit, professional: mountProfessional };
let lifetime;
let revision;
let mounted = false;
let disposeShell;
const hasWorkspace = Boolean(document.querySelector("[data-dash-sidebar]"));

function clear() {
  lifetime?.abort();
  disposeShell?.();
  disposeShell = null;
  view.replaceChildren();
  view.hidden = true;
}

function message(text, { canRetry = false, signIn = false, kind } = {}) {
  showStatus(status, text, kind);
  skeleton.hidden = kind !== "loading";
  status.hidden = !text;
  retry.hidden = !canRetry;
  login.hidden = !signIn;
}

async function start() {
  clear();
  const controller = new AbortController();
  const signal = controller.signal;
  lifetime = controller;
  mounted = false;
  message("Checking your session…", { kind: "loading" });
  const state = await initializeSession();
  if (signal.aborted) return;
  if (state.status !== "authenticated") {
    const unknown = state.status === "unknown";
    message(unknown ? "Could not verify your session." : "Sign in to continue.",
      { canRetry: unknown, signIn: !unknown, kind: unknown ? "error" : "restricted" });
    return;
  }
  const { user } = state;
  if ((stageRole && stageRole !== user.role) || !Object.hasOwn(ROLE_NAMES, user.role) ||
      (user.accountStatus && user.accountStatus !== "ACTIVE")) {
    document.body.setAttribute("data-workspace-unavailable", "");
    message("You do not have access to this page.", { kind: "restricted" });
    return;
  }

  revision = getAuthRevision();
  mounted = true;
  const active = () => !signal.aborted && revision === getAuthRevision();
  let shellReady = false;
  function show(...nodes) {
    if (!active()) return;
    if (hasWorkspace && !shellReady) {
      disposeShell = initManagementShell({ role: user.role, active: stagePage, owner: stagePage === "users" });
      shellReady = true;
    }
    view.replaceChildren(...nodes);
    view.hidden = false;
    message("");
  }

  function fail(error) {
    if (!active()) return;
    if (error.status === 401) {
      clearSessionState();
      return;
    }
    if (hasWorkspace && !shellReady) document.body.setAttribute("data-workspace-unavailable", "");
    view.replaceChildren();
    view.hidden = true;
    message(errorMessage(error), { canRetry: error.status !== 403, kind: error.status === 403 ? "restricted" : "error" });
  }

  if (hasWorkspace && stagePage !== "users") {
    disposeShell = initManagementShell({ role: user.role, active: stagePage });
    shellReady = true;
  }
  message("Loading…", { kind: "loading" });
  try {
    await mounts[stagePage]({ user, signal, active, show, fail });
  } catch (error) {
    fail(error);
  }
}

initAuthNavigation();
login.href = "/login.html?next=" + encodeURIComponent(location.pathname);
subscribe(() => {
  if (mounted && revision !== getAuthRevision()) {
    mounted = false;
    clear();
    message("Your session changed. Sign in to continue.", { signIn: true, kind: "restricted" });
  }
});
retry.addEventListener("click", start);
window.addEventListener("pagehide", clear);
window.addEventListener("pageshow", (event) => {
  if (event.persisted) void start();
});
void start();
