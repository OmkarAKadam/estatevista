import { apiRequest } from "../core/api.js";

const form = document.getElementById("accountEmailForm");
const status = document.getElementById("accountEmailStatus");
const submit = form.querySelector("button");
const activation = new URLSearchParams(window.location.search).get("mode") === "activation";
if (activation) document.getElementById("email-heading").textContent = "Resend your activation email";
submit.disabled = false;

form.addEventListener("submit", async (event) => {
  event.preventDefault();
  if (submit.disabled || !form.reportValidity()) return;
  submit.disabled = true;
  status.textContent = "Requesting email…";
  try {
    await apiRequest(activation ? "/auth/activation/resend" : "/auth/recovery/request", {
      method: "POST", body: JSON.stringify({ email: form.elements.email.value.trim() })
    });
    form.reset();
    status.textContent = "If the account is eligible, check your inbox for an email.";
  } catch (error) {
    status.textContent = error.status === 429 ? "Too many requests. Wait and try again."
      : error.status === 503 ? "Email is currently unavailable."
      : "The request could not be completed. Check the address and try again.";
  } finally {
    submit.disabled = false;
    status.focus();
  }
});
