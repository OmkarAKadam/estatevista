import { apiRequest } from "../core/api.js";
import { accountActions } from "./owner-actions.js";
import { el, button, errorMessage, field, formatDate, formProfile, labelKey,
  pagination, panel, profileFields, statusRegion } from "./ui.js";

const BASE = "/admin/users";
const ROLES = [["AGENT", "Agent"], ["ADMIN", "Administrator"]];
const STATUSES = [["ACTIVE", "Active"], ["INACTIVE", "Inactive"], ["SUSPENDED", "Suspended"]];
const ACCOUNT_STATUS_CLASS = { ACTIVE: "ev-badge--success", INACTIVE: "ev-badge--neutral", SUSPENDED: "ev-badge--danger" };

function openDialog(context, title, content, scrub) {
  const dialog = el("dialog", { className: "stage-dialog", attributes: { "aria-label": title } }, [
    el("h2", { text: title }), ...content
  ]);
  const previousFocus = document.activeElement;
  let closed = false;
  function cleanup() {
    if (closed) return;
    closed = true;
    scrub?.();
    dialog.replaceChildren();
    if (dialog.open) dialog.close();
    dialog.remove();
    context.signal.removeEventListener("abort", cleanup);
    document.removeEventListener("click", clearOnLogout, true);
    document.removeEventListener("visibilitychange", clearOnHide);
    if (previousFocus?.isConnected) previousFocus.focus();
  }
  function clearOnLogout(event) {
    if (event.target.closest?.("[data-auth-logout]")) cleanup();
  }
  function clearOnHide() {
    if (document.hidden && dialog.querySelector("output")) cleanup();
  }
  context.signal.addEventListener("abort", cleanup, { once: true });
  document.addEventListener("click", clearOnLogout, true);
  document.addEventListener("visibilitychange", clearOnHide);
  dialog.addEventListener("close", cleanup, { once: true });
  document.body.append(dialog);
  dialog.showModal();
  return { dialog, cleanup };
}

function showToken(context, response) {
  if (!context.active() || typeof response.activationToken !== "string" || !response.activationToken) return;
  const secret = el("output", { text: response.activationToken, attributes: { "aria-label": "One-time activation token" } });
  const status = statusRegion();
  const done = button("Dismiss", () => modal.cleanup());
  const copy = button("Copy token", async () => {
    try {
      await navigator.clipboard.writeText(secret.textContent);
      if (secret.isConnected) status.textContent = "Token copied.";
    } catch {
      if (secret.isConnected) status.textContent = "Copy was unavailable. Select and copy the token manually.";
    }
  });
  const modal = openDialog(context, "One-time activation token", [
    el("p", { text: "Deliver this token securely out of band. It can be used once and expires 72 hours after issue." }),
    el("p", { text: "Expires " + formatDate(response.activationExpiresAt) + "." }),
    el("p", { text: "If the token is lost, reissue it to invalidate the previous outstanding token." }),
    secret, status, el("div", { className: "stage-actions" }, [copy, done])
  ], () => { secret.textContent = ""; });
}

function mutationDialog(context, action, account, onChange) {
  const provisioning = action.kind === "create";
  const editing = action.kind === "profile";
  const special = provisioning ? [
    field("Role", "role", { choices: ROLES, value: "AGENT" }),
    field("Email", "email", { type: "email", required: "", maxlength: 255 })
  ] : [];
  const agent = el("div", { className: "stage-form" }, [
    field("Agency name", "agencyName", { maxlength: 150 }),
    field("Bio (optional)", "bio", { multiline: true, maxlength: 2000 })
  ]);
  const status = statusRegion();
  const passwordField = field("Your current password", "currentPassword", {
    type: "password", required: "", maxlength: 200, autocomplete: "current-password"
  });
  const submit = button(provisioning ? "Create account" : action.label, null, { submit: true, primary: true });
  const cancel = button("Cancel", () => modal.cleanup());
  const form = el("form", { className: "stage-form", attributes: { method: "post", autocomplete: "off" } }, [
    ...(provisioning || editing ? profileFields(account) : []),
    ...special, ...(provisioning ? [agent] : []),
    ...(!provisioning ? [el("p", { text: "Confirm this change for " + account.email + "." })] : []),
    passwordField, status, el("div", { className: "stage-actions" }, [cancel, submit])
  ]);
  const password = form.elements.currentPassword;
  let busy = false;
  const modal = openDialog(context, action.label, [form], () => { password.value = ""; });
  modal.dialog.addEventListener("cancel", (event) => { if (busy) event.preventDefault(); });

  if (provisioning) {
    const update = () => {
      const isAgent = form.elements.role.value === "AGENT";
      agent.hidden = !isAgent;
      form.elements.agencyName.required = isAgent;
      form.elements.agencyName.disabled = !isAgent;
      form.elements.bio.disabled = !isAgent;
    };
    form.elements.role.addEventListener("change", update);
    update();
  }

  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (busy || !context.active()) return;
    const body = { ...(action.body ?? {}), currentPassword: password.value };
    password.value = "";
    if (provisioning || editing) {
      Object.assign(body, formProfile(form));
      if (!body.firstName || !body.lastName) {
        status.textContent = "Enter your first and last name.";
        return;
      }
    }
    if (provisioning) {
      body.role = form.elements.role.value;
      body.email = form.elements.email.value.trim();
      if (body.role === "AGENT") {
        body.agencyName = form.elements.agencyName.value.trim();
        body.bio = form.elements.bio.value.trim() || null;
        if (!body.agencyName) {
          status.textContent = "Enter an agency name.";
          return;
        }
      }
    }

    busy = true;
    submit.disabled = true;
    cancel.disabled = true;
    status.textContent = "Submitting…";
    try {
      const endpoint = provisioning ? BASE : BASE + "/" + encodeURIComponent(account.id) + action.suffix;
      const { data } = await apiRequest(endpoint, {
        method: action.method, body: JSON.stringify(body), signal: context.signal
      });
      if (!context.active() || !modal.dialog.isConnected) return;
      modal.cleanup();
      if (provisioning || action.suffix === "/activation") showToken(context, data);
      onChange(provisioning || action.suffix === "/activation"
        ? (data?.activationToken ? "A one-time activation token was issued."
          : "Invitation email requested. The account stays inactive until setup is complete.")
        : "Account updated.");
    } catch (error) {
      if (!context.active() || !modal.dialog.isConnected) return;
      if (error.status === 401 || (error.status === 403 &&
          !/Current password is incorrect|cannot change|last authorized owner|last active administrator/.test(error.message))) {
        context.fail(error);
      } else {
        status.textContent = errorMessage(error, { owner: true });
        password.focus();
      }
    } finally {
      busy = false;
      submit.disabled = false;
      cancel.disabled = false;
    }
  });
}

function accountTitle(account) {
  return [account.firstName, account.lastName].filter(Boolean).join(" ") || account.email;
}

function accountInitials(account) {
  const parts = [account.firstName, account.lastName].filter((value) => typeof value === "string" && value.trim());
  const initials = parts.map((value) => Array.from(value.trim())[0]).join("");
  return (initials || String(account.email || "?").trim()[0] || "?").toLocaleUpperCase();
}

function accountDate(value) {
  const date = value ? new Date(value) : null;
  if (!date || !Number.isFinite(date.getTime())) return el("span", { text: "—" });
  return el("time", {
    className: "workspace-admin-account-date",
    text: new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" }).format(date),
    attributes: {
      datetime: date.toISOString(),
      title: new Intl.DateTimeFormat(undefined, { dateStyle: "full", timeStyle: "long" }).format(date)
    }
  });
}

export async function mountAccounts(context) {
  const first = await apiRequest(BASE + "?page=0&size=20", { signal: context.signal });
  if (!context.active()) return;
  if (first.success !== true || !Array.isArray(first.data)) throw new Error("Invalid account directory");
  const status = statusRegion();
  const statusOfChange = statusRegion();
  const listingBody = el("tbody");
  const listing = el("table", { className: "workspace-admin-table" }, [
    el("caption", { className: "visually-hidden", text: "Managed administrator and agent accounts" }),
    el("colgroup", {}, ["account", "role", "status", "created", "last-signin", "actions"].map((name) =>
      el("col", { className: `workspace-admin-table__col workspace-admin-table__col--${name}` }))),
    el("thead", {}, [el("tr", {}, ["Account", "Role", "Status", "Created", "Last sign-in", "Actions"].map((label) =>
      el("th", { text: label, attributes: { scope: "col" } }))) ]),
    listingBody
  ]);
  const listingRegion = el("div", {
    className: "workspace-admin-table-wrap",
    attributes: { role: "region", tabindex: "0", "aria-label": "Managed accounts" }
  }, [listing]);
  const pages = el("div");
  const details = el("div");
  const retry = button("Try again", () => load(page));
  retry.hidden = true;
  const filters = el("form", { className: "stage-toolbar workspace-admin-filters" }, [
    field("Search names or email", "q", { maxlength: 100, type: "search" }),
    field("Role", "role", { choices: [["", "All roles"], ...ROLES] }),
    field("Status", "status", { choices: [["", "All statuses"], ...STATUSES] }),
    el("div", { className: "workspace-admin-filter-actions" }, [
      button("Apply filters", null, { submit: true, primary: true }), button("Clear filters", () => {
      filters.reset();
      applyFilters();
      })
    ])
  ]);
  let page = 0;
  let query = {};
  let listingVersion = 0;
  let detailVersion = 0;
  let pendingList;
  let pendingDetail;
  let selected;

  function applyFilters() {
    const { q, role, status } = filters.elements;
    query = { q: q.value.trim(), role: role.value, status: status.value };
    selected = null;
    pendingDetail?.abort();
    detailVersion++;
    details.replaceChildren();
    void load(0);
  }

  function render({ data, meta }) {
    const accounts = data.filter((account) => ["AGENT", "ADMIN"].includes(account.role));
    status.textContent = accounts.length ? "" : "No accounts match these filters.";
    listingBody.replaceChildren(...accounts.map((account) => {
      const name = accountTitle(account);
      const open = button("View details", () => loadDetail(account.id, true));
      open.setAttribute("aria-label", `View details for ${name}`);
      const email = el("span", {
        className: "workspace-admin-account-email",
        text: account.email || "Email unavailable",
        attributes: account.email ? { title: account.email, "aria-label": account.email } : {}
      });
      return el("tr", {}, [
        el("td", { attributes: { "data-label": "Account" } }, [
          el("div", { className: "workspace-admin-account-identity" }, [
            el("span", { className: "workspace-admin-account-avatar", text: accountInitials(account), attributes: { "aria-hidden": "true" } }),
            el("div", { className: "workspace-admin-account-copy" }, [
              el("strong", { className: "workspace-admin-account-name", text: name, attributes: { title: name } }),
              email,
              account.owner ? el("span", { className: "workspace-admin-owner", text: "Owner capability" }) : null
            ])
          ])
        ]),
        el("td", { className: "workspace-admin-account-role", attributes: { "data-label": "Role" } }, [
          el("span", { className: "workspace-admin-account-role-name", text: labelKey(account.role) })
        ]),
        el("td", { attributes: { "data-label": "Status" } }, [
          el("span", { className: `ev-badge ${ACCOUNT_STATUS_CLASS[account.accountStatus] || "ev-badge--neutral"}`, text: labelKey(account.accountStatus) })
        ]),
        el("td", { attributes: { "data-label": "Created" } }, [accountDate(account.createdAt)]),
        el("td", { attributes: { "data-label": "Last sign-in" } }, [accountDate(account.lastLoginAt)]),
        el("td", { className: "workspace-admin-account-actions", attributes: { "data-label": "Actions" } }, [open])
      ]);
    }));
    const nav = pagination(meta, load);
    pages.replaceChildren(...(nav ? [nav] : []));
  }

  async function load(target) {
    const version = ++listingVersion;
    pendingList?.abort();
    pendingList = new AbortController();
    const signal = AbortSignal.any([context.signal, pendingList.signal]);
    page = target;
    const params = new URLSearchParams({ page, size: 20 });
    Object.entries(query).forEach(([key, value]) => { if (value) params.set(key, value); });
    status.textContent = "Loading accounts…";
    listingBody.replaceChildren();
    pages.replaceChildren();
    retry.hidden = true;
    try {
      const response = await apiRequest(BASE + "?" + params, { signal });
      if (context.active() && version === listingVersion) render(response);
    } catch (error) {
      if (!context.active() || version !== listingVersion) return;
      if (error.status === 401 || error.status === 403) context.fail(error);
      else {
        status.textContent = errorMessage(error);
        retry.hidden = false;
      }
    }
  }

  async function loadDetail(id, moveFocus = false) {
    const version = ++detailVersion;
    pendingDetail?.abort();
    pendingDetail = new AbortController();
    const signal = AbortSignal.any([context.signal, pendingDetail.signal]);
    selected = id;
    details.replaceChildren(el("p", { text: "Loading account details…" }));
    try {
      const { data } = await apiRequest(BASE + "/" + encodeURIComponent(id), { signal });
      if (!context.active() || version !== detailVersion) return;
      if (!["AGENT", "ADMIN"].includes(data.role)) throw new Error("Unexpected role");
      const metadata = [
        ["Email", data.email], ["Phone", data.phone], ["Role", labelKey(data.role)],
        ["Status", labelKey(data.accountStatus)], ["Owner capability", data.owner ? "Granted" : "None"],
        ["Last sign-in", formatDate(data.lastLoginAt)], ["Created", formatDate(data.createdAt)]
      ];
      if (data.role === "AGENT") metadata.push(["Agency", data.agencyName], ["Bio", data.bio]);
      const fields = metadata.map(([label, value]) => el("div", {}, [
        el("dt", { text: label }), el("dd", { text: value || "—" })
      ]));
      const actions = accountActions(data, context.user.id).map((action) =>
        button(action.label, () => {
          statusOfChange.textContent = "";
          mutationDialog(context, action, data, changed);
        })
      );
      const section = panel(accountTitle(data), [
        el("dl", { className: "stage-account-meta stage-grid" }, fields),
        el("div", { className: "stage-actions" }, actions)
      ]);
      details.replaceChildren(section);
      if (moveFocus) {
        section.tabIndex = -1;
        section.focus();
      }
    } catch (error) {
      if (!context.active() || version !== detailVersion) return;
      if (error.status === 401 || error.status === 403) context.fail(error);
      else details.replaceChildren(el("p", { text: errorMessage(error) }), button("Retry details", () => loadDetail(id, true)));
    }
  }

  function changed(message) {
    statusOfChange.textContent = message;
    void load(page);
    if (selected) void loadDetail(selected, !document.querySelector("dialog[open]"));
  }

  filters.addEventListener("submit", (event) => {
    event.preventDefault();
    applyFilters();
  });
  const create = button("Create account", () => {
    statusOfChange.textContent = "";
    mutationDialog(context, { kind: "create", label: "Provision account", method: "POST" }, {}, changed);
  }, { primary: true });
  const heading = document.querySelector(".workspace-heading");
  if (heading) {
    heading.append(el("div", { className: "workspace-admin-heading-actions" }, [create]));
  }
  render(first);
  context.show(panel("Managed accounts", [
    statusOfChange, filters, status, retry, listingRegion, pages
  ]), details);
}
