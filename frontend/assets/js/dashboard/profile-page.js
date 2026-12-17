import { apiRequest } from "../core/api.js";
import { ROLE_NAMES } from "./navigation.js";
import { el, button, errorMessage, formProfile, labelKey, link, panel, profileFields, statusRegion } from "./ui.js";

export async function mountProfile(context) {
  const { data } = await apiRequest("/users/me", { signal: context.signal });
  if (!context.active()) return;
  const status = statusRegion();
  const submit = button("Save profile", null, { primary: true, submit: true });
  let saved = { ...data };
  const identity = el("div", { className: "workspace-profile__identity" }, [
    el("span", { className: "workspace-profile__avatar", attributes: { "aria-hidden": "true" } }),
    el("p", { className: "workspace-profile__name" })
  ]);
  const identityName = identity.querySelector(".workspace-profile__name");
  const avatar = identity.querySelector(".workspace-profile__avatar");
  function updateIdentity() {
    const name = [saved.firstName, saved.lastName].filter(Boolean).join(" ");
    identityName.textContent = name || "Account profile";
    avatar.textContent = [saved.firstName, saved.lastName].filter(Boolean).map((part) => part.trim()[0]).join("").slice(0, 2).toUpperCase() || "EV";
  }
  updateIdentity();
  function revert() {
    for (const name of ["firstName", "lastName", "phone"]) {
      form.elements[name].value = saved[name] ?? "";
    }
    status.textContent = "";
  }
  const cancel = button("Cancel changes", revert);
  const form = el("form", { className: "stage-form", attributes: { method: "post" } }, [
    ...profileFields(saved), el("div", { className: "stage-actions" }, [submit, cancel]), status
  ]);
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (submit.disabled || !context.active()) return;
    const body = formProfile(form);
    if (!body.firstName || !body.lastName) {
      status.textContent = "Enter your first and last name.";
      return;
    }
    submit.disabled = true;
    cancel.disabled = true;
    status.textContent = "Saving…";
    try {
      const { data: updated } = await apiRequest("/users/me", {
        method: "PATCH", body: JSON.stringify(body), signal: context.signal
      });
      if (context.active()) {
        saved = { ...body, ...updated };
        updateIdentity();
        status.textContent = "Profile saved.";
      }
    } catch (error) {
      if (!context.active()) return;
      if (error.status === 401 || error.status === 403) context.fail(error);
      else status.textContent = errorMessage(error);
    } finally {
      if (context.active()) {
        submit.disabled = false;
        cancel.disabled = false;
      }
    }
  });
  context.show(el("div", { className: "workspace-profile" }, [
    panel("Personal information", [form]),
    accountDetails(data, context.user, identity)
  ]));
  initGoogleLink(context);
}

function accountDetails(data, user, identity) {
  const role = data.role ?? user.role;
  const accountStatus = data.accountStatus ?? user.accountStatus;
  const verification = typeof data.emailVerified === "boolean"
    ? (data.emailVerified ? "Verified" : "Unverified")
    : "Unavailable";
  const details = [
    ["Email", data.email],
    ["Role", ROLE_NAMES[role] ?? (role ? labelKey(role) : "Unavailable")],
    ["Account status", accountStatus ? labelKey(accountStatus) : "Unavailable"],
    ["Email verification", verification]
  ];
  const security = el("section", { className: "workspace-profile__security", attributes: { "aria-labelledby": "profileSecurityTitle" } }, [
    el("h3", { text: "Sign-in & Security", attributes: { id: "profileSecurityTitle" } }),
    role === "BUYER" ? el("div", { className: "workspace-profile__method" }, [
      el("h4", { text: "Password" }),
      link("Set or reset password", "/account-email.html", "btn btn-outline-secondary")
    ]) : null,
    el("div", { className: "workspace-profile__method", attributes: { id: "googleLinkSection" } }, [
      el("h4", { text: "Google Sign-In" }),
      el("p", { text: "Checking Google Sign-In availability…", attributes: { id: "googleLinkStatus", "aria-live": "polite" } }),
      el("form", { className: "workspace-profile__link-form", attributes: { id: "googleLinkForm", method: "post", hidden: "" } }, [
        el("label", { className: "mgmt-field" }, [
          el("span", { text: "Current password" }),
          el("input", { className: "form-control", type: "password", attributes: {
            id: "googleLinkPassword", name: "currentPassword", autocomplete: "current-password", required: ""
          } })
        ]),
        button("Link Google account", null, { primary: true, submit: true })
      ]),
      el("p", { attributes: { id: "googleLinkMessage", role: "status", "aria-live": "polite" } })
    ])
  ]);
  return panel("Account details", [
    identity,
    el("dl", { className: "workspace-profile__details" }, details.map(([name, value]) => el("div", {}, [
      el("dt", { text: name }), el("dd", { text: value })
    ]))),
    security
  ]);
}

export async function initGoogleLink(context) {
  const section = document.getElementById("googleLinkSection");
  const status = document.getElementById("googleLinkStatus");
  const form = document.getElementById("googleLinkForm");
  const message = document.getElementById("googleLinkMessage");
  const password = document.getElementById("googleLinkPassword");
  if (!section || !status || !form || !message || !password) return;
  const params = new URLSearchParams(window.location.search);
  const linkResult = params.get("googleLink");
  const googleResult = params.get("google");
  const messages = {
    success: "Google account linked successfully.",
    failed: "Google account linking could not be completed.",
    conflict: "This Google account is already linked or cannot be used.",
    not_allowed: "Google linking is not available for this account.",
    expired: "The Google linking request expired. Please try again."
  };
  if (Object.hasOwn(messages, linkResult)) {
    message.textContent = messages[linkResult];
    params.delete("googleLink");
    window.history.replaceState(null, "", `${window.location.pathname}${params.toString() ? `?${params}` : ""}`);
  } else if (googleResult === "registered") {
    message.textContent = "Your buyer account was created with Google. You can complete your profile details here.";
    params.delete("google");
    window.history.replaceState(null, "", `${window.location.pathname}${params.toString() ? `?${params}` : ""}`);
  }
  try {
    const data = await apiRequest("/auth/oauth/google/status", { signal: context.signal });
    if (!context.active()) return;
    if (data?.enabled !== true) {
      status.textContent = "Google Sign-In is disabled.";
      return;
    }
    section.hidden = false;
    context.signal.addEventListener("abort", () => {
      section.hidden = true;
      form.hidden = true;
      password.value = "";
      message.textContent = "";
    }, { once: true });
    if (data.linked) {
      status.textContent = "A Google account is linked to this EstateVista account.";
      form.hidden = true;
      return;
    }
    if (!data.linkEligible) {
      status.textContent = "Google account linking is unavailable for this account.";
      form.hidden = true;
      return;
    }
    status.textContent = "Link your Google account for future sign-in. Your current password is required to confirm this change.";
    form.hidden = false;
    const button = form.querySelector('button[type="submit"]');
    let submitting = false;
    form.addEventListener("submit", async (event) => {
      event.preventDefault();
      if (!context.active() || submitting) return;
      submitting = true;
      if (button) button.disabled = true;
      message.textContent = "Continuing to Google...";
      try {
        const res = await apiRequest("/auth/oauth/google/link/start", {
          method: "POST", body: JSON.stringify({ currentPassword: password.value }), signal: context.signal
        });
        if (!context.active()) return;
        const body = res?.data ?? res;
        if (body?.redirectUrl === "/oauth2/authorization/google?link") {
          window.location.assign(body.redirectUrl);
          return;
        }
        message.textContent = "Google linking could not be started.";
      } catch (error) {
        if (!context.active()) return;
        if (error?.status === 401) context.fail(error);
        else if (error?.status === 422) message.textContent = "Current password confirmation is required.";
        else if (error?.status === 409) message.textContent = "This Google account is already linked or cannot be used.";
        else if (error?.status === 403) message.textContent = "Google linking is not available for this account.";
        else if (error?.status === 429) message.textContent = "Too many attempts. Wait before trying again.";
        else message.textContent = "Google linking could not be started.";
      } finally {
        password.value = "";
        submitting = false;
        if (button) button.disabled = false;
      }
    }, { signal: context.signal });
  } catch {
    if (context.active()) status.textContent = "Google Sign-In status could not be loaded.";
  }
}
