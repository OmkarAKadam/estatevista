import { apiRequest } from "../core/api.js";
import { el, button, link, field, pagination, panel, statusRegion, showStatus, errorMessage, labelKey } from "./ui.js";
import { categories, formatIst, workflowError } from "../workflows/common.js";

const visitStatuses = ["PENDING", "CONFIRMED", "RESCHEDULE_PROPOSED", "DECLINED", "CANCELLED", "COMPLETED"];
const reportStatuses = ["PENDING", "UNDER_REVIEW", "RESOLVED", "DISMISSED"];
const actionNames = {
  ACCEPT: "Accept alternative", PROPOSE: "Propose alternative", COMPLETE: "Mark completed",
  REVIEW: "Start review", WARN: "Warn agent and resolve", UNPUBLISH: "Unpublish and resolve"
};

const options = (values) => [["", "All"], ...values.map((value) => [value, labelKey(value)])];
const propertyLink = (item) => link(item.propertyTitle || "View property", "/property-details.html?id=" + encodeURIComponent(item.propertyId));
const line = (label, value) => value ? el("p", { text: label + " · " + value }) : null;

function dateFilters() {
  return [field("From (IST)", "from", { type: "date" }), field("Through (IST)", "to", { type: "date" })];
}

function query(form, page) {
  const params = new URLSearchParams({ page });
  for (const [key, value] of new FormData(form)) {
    if (!value.trim()) continue;
    if (key === "from" || key === "to") {
      const date = new Date(value + "T00:00:00+05:30");
      if (key === "to") date.setUTCDate(date.getUTCDate() + 1);
      params.set(key, date.toISOString());
    } else {
      params.set(key, value.trim());
    }
  }
  return params;
}

function makeList(context, { title, path, filters = [], render, summary, listClass = "" }) {
  const feedback = statusRegion();
  const list = el("div", { className: ["stage-list", listClass].filter(Boolean).join(" ") });
  const pages = el("div");
  const form = el("form", { className: "stage-toolbar ev-filter-toolbar" }, [...filters, button("Apply filters", null, { submit: true })]);
  if (listClass.includes("workspace-admin-audit-list")) form.classList.add("workspace-admin-audit-filters");
  let sequence = 0;

  async function load(page = 0, notice = "") {
    const current = ++sequence;
    showStatus(feedback, "Loading…", "loading");
    list.replaceChildren();
    pages.replaceChildren();
    try {
      const result = await apiRequest(path + "?" + query(form, page), { signal: context.signal });
      if (!context.active() || sequence !== current) return;
      showStatus(feedback, notice || (result.data.length ? "" : "No matching records."), notice ? "success" : "empty");
      list.replaceChildren(...result.data.map((item) => render(item, (message) => load(page, message), form, load)));
      const navigation = pagination(result.meta, load);
      if (navigation) pages.append(navigation);
    } catch (error) {
      if (context.active() && sequence === current) {
        showStatus(feedback, workflowError(error), "error");
        list.append(button("Try again", () => load(page)));
      }
    }
  }
  form.addEventListener("submit", (event) => {
    event.preventDefault();
    void load();
  });
  context.show(...[el("h1", { text: title }), summary, filters.length ? form : null, feedback, list, pages].filter(Boolean));
  return load();
}

function actions(item, path, context, refresh) {
  if (!item.actions?.length) return null;
  const feedback = statusRegion();
  const form = el("form", { className: "stage-form" });
  const select = field("Action", "action", {
    choices: item.actions.map((action) => [action, actionNames[action] || labelKey(action)]), required: ""
  });
  const fields = el("div", { className: "stage-form" });
  const submit = button("Apply action", null, { submit: true, primary: true });

  function setFields() {
    const action = form.elements.action.value;
    const reason = ["WARN", "UNPUBLISH", "RESOLVE", "DISMISS", "DECLINE", "CANCEL"].includes(action);
    fields.replaceChildren();
    if (action === "PROPOSE") {
      fields.append(field("Alternative date (IST)", "date", { type: "date", required: "" }),
        field("Alternative time (IST)", "time", { type: "time", min: "09:00", max: "18:30", required: "" }));
    }
    if (reason) {
      fields.append(field(action === "CANCEL" ? "Reason (optional)" : "Reason", "reason",
        { multiline: true, maxlength: 500, required: action === "CANCEL" ? null : "" }));
    }
  }
  form.append(select, fields, submit, feedback);
  setFields();
  select.addEventListener("change", setFields);
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    const payload = Object.fromEntries(new FormData(form));
    if (payload.action === "ACCEPT") payload.expectedProposedAt = item.proposedAt;
    submit.disabled = true;
    form.setAttribute("aria-busy", "true");
    showStatus(feedback, "Saving…", "loading");
    try {
      await apiRequest(path + "/" + encodeURIComponent(item.id), {
        method: "PATCH", body: JSON.stringify(payload), signal: context.signal
      });
      if (context.active()) await refresh("Action saved.");
    } catch (error) {
      if (context.active()) showStatus(feedback, workflowError(error), "error");
    } finally {
      form.removeAttribute("aria-busy");
      submit.disabled = false;
    }
  });
  const disclosure = el("details", { className: "ev-action-disclosure" }, [el("summary", { text: "Manage" }), form]);
  disclosure.addEventListener("keydown", (event) => {
    if (event.key === "Escape" && disclosure.open) {
      event.preventDefault();
      disclosure.open = false;
      disclosure.firstElementChild.focus();
    }
  });
  return disclosure;
}

export function mountVisits(context) {
  const { role } = context.user;
  const path = "/visits";
  return makeList(context, {
    title: { BUYER: "My Visits", AGENT: "Visit Requests", ADMIN: "Visit oversight" }[role],
    path,
    listClass: role === "ADMIN" ? "workspace-admin-workflow-list" : "",
    filters: [field("Visit status", "status", { choices: options(visitStatuses) }),
      ...(role === "ADMIN" ? [field("Property ID", "propertyId", { maxlength: 36 })] : [])],
    render: (item, refresh) => {
      const schedule = item.scheduledAt || item.proposedAt || item.requestedAt;
      const card = panel(
        labelKey(item.status) + (item.expired ? " · Schedule elapsed" : ""), [
        schedule ? el("p", { className: "workspace-visit-date buyer-visit-date", text: formatIst(schedule) }) : null,
        propertyLink(item), line("Requested", formatIst(item.requestedAt)),
        line("Proposed", formatIst(item.proposedAt)),
        line(item.status === "RESCHEDULE_PROPOSED" ? "Previous appointment" : "Appointment", formatIst(item.scheduledAt)),
        line("Message", item.message), line("Reason", item.reason),
        role === "ADMIN" ? line("Buyer ID", item.buyerId) : null,
        role === "ADMIN" ? line("Agent ID", item.agentId) : null,
        actions(item, path, context, refresh)
      ]);
      card.classList.add("workspace-visit-card");
      if (role === "ADMIN") card.classList.add("workspace-admin-visit-card");
      if (role === "BUYER") card.classList.add("buyer-visit-card");
      return card;
    }
  });
}

export function mountReports(context) {
  const admin = context.user.role === "ADMIN";
  const path = admin ? "/admin/reports" : "/reports";
  const summary = admin ? statusRegion() : null;
  const pending = () => apiRequest(path + "?status=PENDING&size=1", { signal: context.signal }).then((result) => {
    if (context.active()) summary.textContent = "Pending reports · " + result.meta.totalElements;
  }).catch(() => {});
  if (admin) void pending();
  return makeList(context, {
    title: admin ? "Property Reports" : "My Reports", path, summary,
    listClass: admin ? "workspace-admin-workflow-list" : "",
    filters: admin ? [
      field("Report status", "status", { choices: options(reportStatuses) }),
      field("Category", "category", { choices: [["", "All"], ...categories] }),
      field("Property ID", "propertyId", { maxlength: 36 }), ...dateFilters()
    ] : [],
    render: (item, refresh, form, load) => {
      const card = panel(labelKey(item.status), [
      propertyLink(item), line("Category", categories.find(([key]) => key === item.category)?.[1]),
      line("Submitted", formatIst(item.createdAt)), line("Description", item.description),
      line("Outcome", item.outcome && labelKey(item.outcome)), line("Resolution", item.resolutionReason),
      admin ? line("Property status", labelKey(item.propertyStatus)) : null,
      item.reporter ? line("Reporter", item.reporter.displayName + " (" + item.reporter.id + ")") : null,
      admin ? button("Show reports for this property", () => {
        form.reset();
        form.elements.propertyId.value = item.propertyId;
        void load();
      }) : null,
      admin ? actions(item, path, context, (notice) => {
        void pending();
        return refresh(notice);
      }) : null
      ]);
      if (!admin) card.classList.add("buyer-report-card");
      else {
        card.classList.add("workspace-admin-report-card");
        card.dataset.reportStatus = item.status || "";
      }
      return card;
    }
  });
}

export async function mountAudit(context) {
  const owner = await apiRequest("/admin/users?size=1", { signal: context.signal }).then(() => true).catch(() => false);
  if (!context.active()) return;
  return makeList(context, {
    title: "Audit History", path: "/admin/audit-history",
    listClass: "workspace-admin-workflow-list workspace-admin-audit-list",
    filters: [
      ...(owner ? [field("History", "scope", { choices: [["ADMINISTRATIVE", "Administrative"], ["SECURITY", "Security"]],
        value: "ADMINISTRATIVE" })] : []),
      field("Actor ID", "actorId", { maxlength: 36 }),
      field("Action", "action", { maxlength: 100, pattern: "[A-Z][A-Z0-9_]*" }),
      field("Entity type", "entityType", { maxlength: 80, pattern: "[A-Z][A-Z0-9_]*" }), ...dateFilters()
    ],
    render: (item) => {
      const contextEntries = Object.entries(item.context ?? {});
      const contextDetails = contextEntries.length ? el("details", { className: "workspace-audit-context" }, [
        el("summary", { text: `View event details (${contextEntries.length})` }),
        el("dl", {}, contextEntries.map(([key, value]) => el("div", {}, [
          el("dt", { text: key.replace(/([A-Z])/g, " $1").replace(/^./, (letter) => letter.toUpperCase()) }),
          el("dd", { text: typeof value === "string" || typeof value === "number" || typeof value === "boolean"
            ? String(value) : JSON.stringify(value) ?? "Details unavailable" })
        ])))
      ]) : null;
      const card = panel(labelKey(item.action), [
      line("When", formatIst(item.createdAt)), line("Actor", item.actorName || "System or anonymous"),
      line("Actor ID", item.actorId), line("Entity", [labelKey(item.entityType), item.entityId].filter(Boolean).join(" · ")),
      contextDetails
      ]);
      card.classList.add("workspace-admin-audit-card");
      return card;
    }
  });
}

export async function mountProfessional(context) {
  const path = "/agents/me/professional-profile";
  const { data } = await apiRequest(path, { signal: context.signal });
  if (!context.active()) return;
  const feedback = statusRegion();
  const submit = button("Save professional profile", null, { submit: true, primary: true });
  const photoStatus = statusRegion();
  const photoPreview = el("img", { className: "workspace-professional-photo", attributes: { alt: "Agent profile photograph", width: 96, height: 96 } });
  const photoInput = el("input", { attributes: { type: "file", accept: "image/jpeg,image/png,image/webp", "aria-label": "Choose profile photograph" } });
  const photoSave = button("Upload photograph");
  const photoRemove = button("Remove photograph");
  function setPhoto(url) { photoPreview.hidden = !url; if (url) photoPreview.src = url; else photoPreview.removeAttribute("src"); photoRemove.disabled = !url; }
  setPhoto(data.photoUrl);
  let selectedPhoto = null;
  photoInput.addEventListener("change", () => {
    const file = photoInput.files?.[0]; selectedPhoto = file || null;
    if (!file) { setPhoto(data.photoUrl); return; }
    if (!/^image\/(jpeg|png|webp)$/.test(file.type) || file.size > 5 * 1024 * 1024) { selectedPhoto = null; photoInput.value = ""; showStatus(photoStatus, "Choose a JPEG, PNG or WebP image no larger than 5 MB.", "error"); return; }
    photoPreview.src = URL.createObjectURL(file); photoPreview.hidden = false;
  });
  photoSave.addEventListener("click", async () => {
    if (!selectedPhoto || !context.active()) return;
    photoSave.disabled = true; showStatus(photoStatus, "Uploading photograph…", "loading");
    try { const body = new FormData(); body.append("file", selectedPhoto); const result = await apiRequest(path + "/photo", { method: "POST", body, signal: context.signal }); data.photoUrl = result.data; setPhoto(data.photoUrl); selectedPhoto = null; photoInput.value = ""; showStatus(photoStatus, "Photograph saved.", "success"); }
    catch (error) { showStatus(photoStatus, errorMessage(error), "error"); }
    finally { photoSave.disabled = false; }
  });
  photoRemove.addEventListener("click", async () => {
    if (!data.photoUrl || !window.confirm("Remove your profile photograph?")) return;
    photoRemove.disabled = true;
    try { await apiRequest(path + "/photo", { method: "DELETE", signal: context.signal }); data.photoUrl = null; setPhoto(null); showStatus(photoStatus, "Photograph removed.", "success"); }
    catch (error) { showStatus(photoStatus, errorMessage(error), "error"); photoRemove.disabled = false; }
  });
  const photoPanel = el("section", { className: "workspace-profile__group" }, [el("h2", { text: "Profile photograph" }), photoPreview, photoInput, photoSave, photoRemove, el("p", { text: "JPEG, PNG or WebP · maximum 5 MB" }), photoStatus]);
  const biography = el("fieldset", { className: "workspace-profile__group" }, [
    el("legend", { text: "Professional introduction" }),
    field("Biography", "biography", { multiline: true, maxlength: 1000, value: data.biography }),
    field("Years of experience", "experienceYears", { type: "number", min: 0, max: 80, value: data.experienceYears })
  ]);
  const practice = el("fieldset", { className: "workspace-profile__group" }, [
    el("legend", { text: "Practice" }),
    field("Agency", "agencyName", { maxlength: 150, value: data.agencyName }),
    field("Service area", "serviceArea", { maxlength: 150, value: data.serviceArea }),
    field("Specialization (required)", "specialization", { value: data.specialization, required: "",
      choices: [["", "Select specialization"], ...options(["RESIDENTIAL", "COMMERCIAL", "BOTH"]).slice(1)] })
  ]);
  const contact = el("fieldset", { className: "workspace-profile__group" }, [
    el("legend", { text: "Business contact" }),
    field("Business phone", "businessPhone", { type: "tel", maxlength: 20, value: data.businessPhone }),
    field("Business email", "businessEmail", { type: "email", maxlength: 255, value: data.businessEmail }),
    el("label", { className: "workspace-profile__publish" }, [el("input", { type: "checkbox", attributes: { name: "publishBusinessContacts",
      checked: data.publishBusinessContacts } }), " Publish my business contact details"])
  ]);
  const form = el("form", { className: "stage-form workspace-profile__form" }, [biography, practice, contact, submit, feedback]);
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    const raw = new FormData(form);
    const payload = Object.fromEntries([...raw].map(([key, value]) => [key, value.trim() || null]));
    payload.experienceYears = payload.experienceYears == null ? null : Number(payload.experienceYears);
    payload.publishBusinessContacts = raw.has("publishBusinessContacts");
    submit.disabled = true;
    form.setAttribute("aria-busy", "true");
    showStatus(feedback, "Saving…", "loading");
    try {
      await apiRequest(path, { method: "PUT", body: JSON.stringify(payload), signal: context.signal });
      if (context.active()) feedback.textContent = "Professional profile saved.";
    } catch (error) {
      if (context.active()) feedback.textContent = workflowError(error) || errorMessage(error);
    } finally {
      form.removeAttribute("aria-busy");
      submit.disabled = false;
    }
  });
  context.show(el("h1", { text: "Professional profile" }),
    link("View public profile", "/agent-profile.html?id=" + encodeURIComponent(context.user.id)), photoPanel, form);
}
