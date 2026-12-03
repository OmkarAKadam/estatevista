import { apiRequest } from "../core/api.js";
import { applyApiFieldErrors, clearFieldErrors, setFieldError } from "../auth/auth-ui.js";
import { errorMessage } from "./ui.js";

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
  const buttons = [...form.querySelectorAll("[data-password-toggle]")];
  let request;
  let completed = false;
  const hidePasswords = () => buttons.forEach((button) => {
    document.getElementById(button.dataset.passwordToggle).type = "password";
    button.setAttribute("aria-pressed", "false");
    button.textContent = button.dataset.showLabel;
  });
  const clear = () => {
    request?.abort();
    request = null;
    form.reset();
    clearFieldErrors(form);
    hidePasswords();
    status.textContent = completed ? "Account activated. Sign in with your new password." : "";
    submit.disabled = completed;
  };
  buttons.forEach((button) => {
    button.dataset.showLabel = button.textContent;
    button.addEventListener("click", () => {
      const input = document.getElementById(button.dataset.passwordToggle);
      const show = input.type === "password";
      input.type = show ? "text" : "password";
      button.setAttribute("aria-pressed", String(show));
      button.textContent = show ? button.dataset.showLabel.replace("Show", "Hide") : button.dataset.showLabel;
    });
  });
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (request || completed) return;
    clearFieldErrors(form);
    const issue = passwordIssue(newPassword.value, confirmation.value);
    if (issue || !token.value.trim()) {
      const input = !token.value.trim() ? token : newPassword.value !== confirmation.value ? confirmation : newPassword;
      const message = !token.value.trim() ? "Enter your activation token." : issue;
      setFieldError(input, message);
      status.textContent = message;
      input.focus();
      return;
    }

    request = new AbortController();
    const task = request;
    const body = JSON.stringify({ token: token.value.trim(), newPassword: newPassword.value });
    form.reset();
    hidePasswords();
    status.textContent = "Activating account…";
    submit.disabled = true;
    try {
      await apiRequest("/auth/reset-password", { method: "POST", body, signal: task.signal });
      if (task.signal.aborted) return;
      completed = true;
      form.hidden = true;
      status.textContent = "Account activated. Sign in with your new password.";
    } catch (error) {
      if (task.signal.aborted) return;
      const validation = error.status === 400 && applyApiFieldErrors(form, {
        details: (error.details ?? [])
          .filter(({ field }) => field === "newPassword" || field === "password")
          .map(() => ({ field: "newPassword", message: "Choose a password that meets the password policy." }))
      });
      status.textContent = validation ? "Choose a password that meets the password policy." :
        error.status === 400 ? "This token is invalid, expired or no longer usable. Request a new token if needed." :
          error.status === 403 ? "Could not verify this request. Reload this page and try again." : errorMessage(error);
    } finally {
      if (!task.signal.aborted) {
        request = null;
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
