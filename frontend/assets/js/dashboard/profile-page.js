import { apiRequest } from "../core/api.js";
import { ROLE_NAMES } from "./navigation.js";
import { el, button, errorMessage, formProfile, labelKey, panel, profileFields, statusRegion } from "./ui.js";

export async function mountProfile(context) {
  const { data } = await apiRequest("/users/me", { signal: context.signal });
  if (!context.active()) return;
  const status = statusRegion();
  const submit = button("Save profile", null, { primary: true, submit: true });
  let saved = { ...data };
  const identity = el("p", { className: "workspace-profile__name" });
  function updateIdentity() {
    identity.textContent = [saved.firstName, saved.lastName].filter(Boolean).join(" ");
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
  const details = [
    ["Email", data.email], ["Role", ROLE_NAMES[context.user.role]],
    ["Account status", labelKey(data.accountStatus ?? context.user.accountStatus)]
  ];
  context.show(el("div", { className: "workspace-profile" }, [
    panel("Personal information", [form]),
    panel("Account details", [identity, el("dl", {}, details.map(([name, value]) => el("div", {}, [
      el("dt", { text: name }), el("dd", { text: value })
    ]))), ...(context.user.role === "BUYER"
      ? [el("a", { text: "Set or reset your password by email", attributes: { href: "/account-email.html" } })]
      : [])])
  ]));
  initGoogleLink(context);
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
    if (!context.active() || data?.enabled !== true) return;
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
      status.textContent = "Google linking is available only for eligible buyer accounts.";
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
    // leave hidden
  }
}
