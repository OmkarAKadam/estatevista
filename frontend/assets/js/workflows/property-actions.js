import { apiRequest } from "../core/api.js";
import { initializeSession } from "../auth/auth-service.js";
import { getAuthState, subscribe } from "../auth/auth-state.js";
import { el, field, button, link, statusRegion } from "../dashboard/ui.js";
import { categories, uuid, workflowError } from "./common.js";

const host = document.getElementById("propertyWorkflowActions");
let current;

function group(title, form) {
  return el("details", { className: "stage-panel" }, [el("summary", { text: title }), form]);
}

function requestForm(id, fields, action, submitLabel, successText, historyPath, historyLabel) {
  const feedback = statusRegion();
  const history = link(historyLabel, historyPath);
  history.hidden = true;
  const submit = button(submitLabel, null, { submit: true, primary: action === "visits" });
  const form = el("form", { className: "stage-form" }, [...fields, submit, feedback, history]);
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    const payload = Object.fromEntries(new FormData(form));
    submit.disabled = true;
    feedback.textContent = "Submitting…";
    try {
      await apiRequest("/properties/" + id + "/" + action, { method: "POST", body: JSON.stringify(payload) });
      form.reset();
      feedback.textContent = successText;
      history.hidden = false;
    } catch (error) {
      feedback.textContent = workflowError(error);
    } finally {
      submit.disabled = false;
    }
  });
  return form;
}

function render() {
  const { propertyId, property } = current ?? {};
  host.replaceChildren();
  host.hidden = !uuid.test(propertyId ?? "") || property?.status !== "published";
  if (host.hidden) return;
  const agent = property.publicAgentId;
  if (uuid.test(agent ?? "")) host.append(link("View agent profile", "/agent-profile.html?id=" + agent));
  const state = getAuthState();
  if (state.status !== "authenticated") {
    const next = "/property-details.html?id=" + propertyId;
    const login = "/login.html?next=" + encodeURIComponent(next);
    if (uuid.test(agent ?? "")) host.append(link("Sign in to schedule a visit", login, "btn btn-primary"));
    host.append(link("Sign in to report property", login, "btn btn-outline-secondary"));
    return;
  }
  if (state.user.role !== "BUYER") return;
  if (uuid.test(agent ?? "")) {
    host.append(group("Schedule Visit", requestForm(propertyId, [
      field("Preferred date (IST)", "date", { type: "date", required: "" }),
      field("Preferred time (IST)", "time", { type: "time", min: "09:00", max: "18:30", required: "" }),
      field("Message (optional)", "message", { multiline: true, maxlength: 500 })
    ], "visits", "Request visit", "Visit request submitted.", "/dashboard/buyer/visits.html", "View My Visits")));
  }
  const report = requestForm(propertyId, [
    field("Category", "category", { choices: [["", "Select a category"], ...categories], required: "" }),
    field("Description (required for Other)", "description", { multiline: true, maxlength: 1000 })
  ], "reports", "Submit report", "Property report submitted.", "/dashboard/buyer/reports.html", "View My Reports");
  const category = report.elements.category;
  category.addEventListener("change", () => { report.elements.description.required = category.value === "OTHER"; });
  report.addEventListener("reset", () => { report.elements.description.required = false; });
  host.append(group("Report Property", report));
}

window.addEventListener("estatevista:property-workflows", (event) => {
  current = event.detail;
  render();
});
current = window.EVActiveProperty;
subscribe(render);
void initializeSession();
render();
