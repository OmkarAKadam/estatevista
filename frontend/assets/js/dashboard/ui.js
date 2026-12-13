import { element } from "../management/dom.js";
import { createIcon } from "../ui-icons.js";

export { element as el };

export function button(text, action, options = {}) {
  const control = element("button", {
    text, type: options.submit ? "submit" : "button",
    className: options.primary ? "btn btn-primary" : "btn btn-outline-secondary"
  });
  if (action) control.addEventListener("click", action);
  return control;
}

export function link(text, href, className) {
  return element("a", { text, className, attributes: { href } });
}

export function statusRegion() {
  return element("p", { attributes: { role: "status", "aria-live": "polite" } });
}

/** Update the existing live region without putting API details in markup. */
export function showStatus(region, text, kind) {
  region.replaceChildren();
  region.classList.toggle("ev-feedback", Boolean(text && kind));
  if (kind && text) {
    region.dataset.feedback = kind;
    if (kind === "loading") {
      region.append(element("span", { className: "ev-feedback__loading ev-skeleton-shimmer", attributes: { "aria-hidden": "true" } }));
    } else {
      const glyph = { empty: "explore", success: "check", error: "warning", restricted: "info" }[kind] || "info";
      region.append(createIcon(glyph, { size: 20 }));
    }
  } else {
    delete region.dataset.feedback;
  }
  if (text) region.append(element("span", { text }));
}

export function panel(title, children = []) {
  return element("section", { className: "stage-panel", attributes: { "aria-label": title } }, [
    element("h2", { text: title }), ...children
  ]);
}

export function field(label, name, options = {}) {
  const { value, choices, multiline, type, ...attributes } = options;
  const input = element(choices ? "select" : multiline ? "textarea" : "input", {
    className: choices ? "form-select" : "form-control",
    type, attributes: { name, ...attributes }
  });
  if (choices) choices.forEach(([key, text]) => input.append(
    element("option", { text, attributes: { value: key } })
  ));
  input.value = value ?? "";
  return element("label", { className: "mgmt-field" }, [
    element("span", { text: label }), input
  ]);
}

export function pagination(meta, load) {
  if (!meta || (!meta.hasPrevious && !meta.hasNext)) return null;
  const previous = button("Previous", () => load(meta.page - 1));
  previous.classList.add("btn-sm");
  const next = button("Next", () => load(meta.page + 1));
  next.classList.add("btn-sm");
  previous.disabled = !meta.hasPrevious;
  next.disabled = !meta.hasNext;
  return element("nav", {
    className: "stage-pagination ev-page-controls",
    attributes: { "aria-label": "Pagination" }
  }, [previous, element("span", { text: "Page " + (meta.page + 1), attributes: { "aria-current": "page" } }), next]);
}

export function formatDate(value) {
  const date = value ? new Date(value) : null;
  return date && Number.isFinite(date.getTime()) ? date.toLocaleString() : "—";
}

export function labelKey(value) {
  if (typeof value !== "string" || !value.trim()) return "—";
  const label = value.toLowerCase().replaceAll("_", " ");
  return label ? label[0].toUpperCase() + label.slice(1) : "";
}

const CONFLICTS = {
  "An account with that email address already exists": "An account already uses that email address.",
  "The account must complete credential initialization": "Ask the recipient to complete setup before activating this account.",
  "The account is not awaiting credential initialization": "This account has already completed setup or is ineligible for a new token.",
  "The agent still holds property assignments, open inquiries, or private conversations": "This agent still has assignments or private conversations. Their role cannot be changed.",
  "The requested status transition is not allowed": "That status change is unavailable. Refresh the account and check its current status."
};

export function errorMessage(error, options = {}) {
  if (error?.status === 429) return "Too many requests. Try again shortly.";
  if (error?.status === 401) return "Your session ended. Sign in again.";
  if (error?.status === 403) {
    if (options.owner && error.message === "Current password is incorrect") return "Your current password was incorrect.";
    if (options.owner && /last authorized owner|last active administrator/.test(error.message)) {
      return "This change would remove the final active owner or administrator.";
    }
    return "You do not have access to do that.";
  }
  if (error?.status === 404) return "This item is no longer available.";
  if (error?.status === 409) return Object.hasOwn(CONFLICTS, error.message)
    ? CONFLICTS[error.message] : "The current account state prevents this change. Refresh and try again.";
  if (error?.status === 400) return "Check the form fields and try again.";
  return "The request could not be completed. Check your connection and try again.";
}

export function profileFields(values = {}) {
  return [
    field("First name", "firstName", { value: values.firstName, required: "", maxlength: 100, autocomplete: "given-name" }),
    field("Last name", "lastName", { value: values.lastName, required: "", maxlength: 100, autocomplete: "family-name" }),
    field("Phone (optional)", "phone", { value: values.phone, type: "tel", maxlength: 20, autocomplete: "tel" })
  ];
}

export function formProfile(form) {
  const { firstName, lastName, phone } = form.elements;
  return { firstName: firstName.value.trim(), lastName: lastName.value.trim(), phone: phone.value.trim() || null };
}
