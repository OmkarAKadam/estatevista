import { apiRequest } from "../core/api.js";
import { applyApiFieldErrors, clearFieldErrors, setFieldError, setFormBusy, setPasswordVisibility } from "../auth/auth-ui.js";
import { errorMessage, showStatus } from "./ui.js";

export function passwordIssue(password, confirmation) {
  const length = Array.from(password).length;
  if (length < 10 || length > 64 || password.includes(String.fromCharCode(0))) {
    return "Use 10 to 64 characters without unsupported characters.";
  }
  if (new TextEncoder().encode(password).length > 72) return "Use at most 72 UTF-8 bytes.";
  if (password !== confirmation) return "Passwords do not match.";
  return null;
}

function startActivation(form) {
  const status = document.querySelector("[data-activation-status]");
  const submit = form.querySelector("button[type=submit]");
  const { token, newPassword, confirmation } = form.elements;
  const link = new URLSearchParams(window.location.hash.slice(1));
  const mode = new URLSearchParams(window.location.search).get("action") ?? link.get("action");
  let retained = ["buyer", "invite", "recovery"].includes(mode) ? link.get("token") : null;
  if (window.location.hash && (link.has("token") || link.has("action"))) {
    window.history.replaceState(null, "", window.location.pathname + window.location.search);
  }
  const buyer = mode === "buyer";
  const invitation = mode === "invite";
  const recovery = mode === "recovery";
  const eyebrow = document.querySelector("[data-activation-eyebrow]");
  const heading = document.querySelector(".auth-intro__title");
  const resend = document.querySelector("[data-activation-resend]");
  if (retained) {
    token.required = false;
    token.closest(".auth-field").hidden = true;
  }
  if (buyer) {
    eyebrow.textContent = "Email confirmation";
    heading.textContent = "Confirm your email.";
    for (const input of [newPassword, confirmation]) {
      input.required = false;
      input.closest(".auth-field").hidden = true;
    }
    document.getElementById("activationFormHeading").textContent = "Confirm your email";
    document.querySelector("[data-activation-intro]").textContent = "Paste the one-time code from your email to activate your buyer account.";
    submit.textContent = "Confirm email";
    if (resend) resend.hidden = false;
  } else if (invitation) {
    eyebrow.textContent = "Your invitation";
    heading.textContent = "A new place to begin.";
    document.getElementById("activationFormHeading").textContent = "Set up your account";
    document.querySelector("[data-activation-intro]").textContent = "Enter the one-time code from your invitation and choose a password to get started.";
    submit.textContent = "Accept invitation";
  } else if (recovery) {
    eyebrow.textContent = "Account recovery";
    heading.textContent = "Choose a new password.";
    document.getElementById("activationFormHeading").textContent = "Secure your account";
    document.querySelector("[data-activation-intro]").textContent = "Paste the one-time code from your email and choose a password for your existing account.";
    submit.textContent = "Save password";
  } else {
    eyebrow.textContent = "Account setup";
    heading.textContent = "Your account, ready.";
    document.querySelector("[data-activation-intro]").textContent = "Enter the one-time activation token you received and choose a password to finish setting up your EstateVista account.";
  }
  const success = recovery ? "Password saved. Sign in with your new password."
    : buyer ? "Account activated. You can now sign in." : "Account activated. Sign in with your new password.";
  const buttons = [...form.querySelectorAll("[data-password-toggle]")];
  let request;
  let completed = false;
  const hidePasswords = () => buttons.forEach((button) => setPasswordVisibility(button, false));
  const clear = () => {
    request?.abort();
    request = null;
    form.reset();
    retained = null;
    clearFieldErrors(form);
    hidePasswords();
    showStatus(status, completed ? success : "", completed ? "success" : null);
    setFormBusy(form, submit, false);
    submit.disabled = completed;
  };
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (request || completed) return;
    clearFieldErrors(form);
    const rawToken = retained || token.value.trim();
    const issue = buyer ? null : passwordIssue(newPassword.value, confirmation.value);
    if (issue || !rawToken) {
      const input = !rawToken ? token : newPassword.value !== confirmation.value ? confirmation : newPassword;
      const message = !rawToken ? "Enter the one-time code from your email." : issue;
      setFieldError(input, message);
      showStatus(status, message, "error");
      input.focus();
      return;
    }

    request = new AbortController();
    const task = request;
    const body = JSON.stringify(buyer ? { token: rawToken } : { token: rawToken, newPassword: newPassword.value });
    form.reset();
    hidePasswords();
    showStatus(status, buyer ? "Activating account…" : "Saving password…", "loading");
    setFormBusy(form, submit, true, "Please wait…");
    try {
      const endpoint = buyer ? "/auth/activation/confirm" : recovery ? "/auth/recovery/complete" : "/auth/reset-password";
      await apiRequest(endpoint, { method: "POST", body, signal: task.signal });
      if (task.signal.aborted) return;
      completed = true;
      retained = null;
      form.hidden = true;
      showStatus(status, success, "success");
    } catch (error) {
      if (task.signal.aborted) return;
      const validation = error.status === 400 && applyApiFieldErrors(form, {
        details: (error.details ?? [])
          .filter(({ field }) => field === "newPassword" || field === "password")
          .map(() => ({ field: "newPassword", message: "Choose a password that meets the password policy." }))
      });
      const message = validation ? "Choose a password that meets the password policy." :
        error.status === 400 ? "This token is invalid, expired or no longer usable. Request a new token if needed." :
          error.status === 403 ? "Could not verify this request. Reload this page and try again." : errorMessage(error);
      showStatus(status, message, "error");
    } finally {
      if (!task.signal.aborted) {
        request = null;
        setFormBusy(form, submit, false);
        submit.disabled = completed;
        status.focus();
      }
    }
  });
  window.addEventListener("pagehide", clear);
  window.addEventListener("pageshow", (event) => { if (event.persisted) clear(); });
  submit.disabled = false;
}

const form = globalThis.document?.querySelector("[data-activation-form]");
if (form) startActivation(form);
