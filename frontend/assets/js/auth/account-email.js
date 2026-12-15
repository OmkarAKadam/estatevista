import { apiRequest } from "../core/api.js";

const form = document.getElementById("accountEmailForm");
const status = document.getElementById("accountEmailStatus");
const submit = form.querySelector("button");
const activation = new URLSearchParams(window.location.search).get("mode") === "activation";
const heading = document.getElementById("email-heading");
const eyebrow = document.querySelector("[data-email-eyebrow]");
const intro = document.querySelector("[data-email-intro]");
const formHeading = document.getElementById("email-form-heading");
if (activation) {
  heading.textContent = "Confirm your email.";
  eyebrow.textContent = "Buyer account activation";
  intro.textContent = "Request another activation email for an eligible buyer account.";
  formHeading.textContent = "Resend activation email";
}
submit.disabled = false;

form.addEventListener("submit", async (event) => {
  event.preventDefault();
  if (submit.disabled || !form.reportValidity()) return;
  submit.disabled = true;
  submit.textContent = "Sending request…";
  form.setAttribute("aria-busy", "true");
  status.dataset.state = "loading";
  status.textContent = "Requesting email…";
  try {
    await apiRequest(activation ? "/auth/activation/resend" : "/auth/recovery/request", {
      method: "POST", body: JSON.stringify({ email: form.elements.email.value.trim() })
    });
    form.reset();
    status.dataset.state = "success";
    status.textContent = "If the account is eligible, check your inbox for an email.";
  } catch (error) {
    status.dataset.state = "error";
    status.textContent = error.status === 429 ? "Too many requests. Wait and try again."
      : error.status === 503 ? "Email is currently unavailable."
      : "The request could not be completed. Check the address and try again.";
  } finally {
    submit.disabled = false;
    submit.textContent = activation ? "Send activation email" : "Request reset email";
    form.setAttribute("aria-busy", "false");
    status.focus();
  }
});
