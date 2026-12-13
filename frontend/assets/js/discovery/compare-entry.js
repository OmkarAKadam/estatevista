import "../public/property-public-api.js";
import { comparison, compatible, COMPARE_LIMIT, definitivelyUnavailable, propertyId } from "./local-properties.js";

const api = window.EVPublicPropertyApi;
let pending = false;

const details = document.querySelector("#propertyDetail");
const bar = document.querySelector("[data-compare-bar]");
const counter = bar?.querySelector("[data-compare-count]");
const feedback = bar?.querySelector("[data-compare-feedback]");
const inlineFeedback = document.createElement("span");
inlineFeedback.className = "discovery-compare-feedback";
inlineFeedback.id = "compare-action-feedback";
let lastControl;

function showFeedback(button, message) {
  if (feedback) feedback.textContent = message;
  if (lastControl !== button) {
    lastControl?.removeAttribute("aria-describedby");
    lastControl = button;
    button.setAttribute("aria-describedby", inlineFeedback.id);
    button.after(inlineFeedback);
  }
  inlineFeedback.textContent = message;
}

function refresh() {
  const ids = comparison.read();
  for (const button of document.querySelectorAll("[data-compare-id]")) {
    const selected = ids.includes(propertyId(button.dataset.compareId));
    button.setAttribute("aria-pressed", String(selected));
    const label = selected ? "Added to Compare" : "Add to Compare";
    button.setAttribute("aria-label", label);
    button.textContent = button.closest(".card-estate") ? (selected ? "Selected" : "+ Compare") : label;
  }
  if (counter) counter.textContent = "Compare properties (" + ids.length + "/" + COMPARE_LIMIT + ")";
  if (bar) bar.hidden = ids.length === 0 && !feedback?.textContent;
}

function detailControl({ propertyId: id, property } = {}) {
  const host = details?.querySelector("[data-compare-detail]");
  if (!host) return;
  host.replaceChildren();
  if (propertyId(id) && property?.status === "published") {
    const button = document.createElement("button");
    button.className = "btn btn-secondary";
    button.type = "button";
    button.dataset.compareId = id;
    host.append(button);
  }
  refresh();
}

document.addEventListener("click", async (event) => {
  const button = event.target.closest("[data-compare-id]");
  const id = propertyId(button?.dataset.compareId);
  if (!id || pending) return;
  pending = true;
  button.disabled = true;
  showFeedback(button, "Checking listings…");
  refresh();
  try {
    const before = comparison.read();
    if (before.includes(id)) {
      comparison.write(before.filter((entry) => entry !== id));
      showFeedback(button, "Property removed from comparison.");
      return;
    }
    const results = await Promise.allSettled([...before, id].map((entry) => api.getPublishedDetail(entry)));
    const candidate = results.at(-1);
    if (candidate.status === "rejected") {
      showFeedback(button, definitivelyUnavailable(candidate.reason)
        ? "This property is unavailable." : "Could not check this property. Try again.");
      return;
    }
    const kept = [];
    for (let index = 0; index < before.length; index++) {
      const result = results[index];
      if (result.status === "rejected" && !definitivelyUnavailable(result.reason)) {
        showFeedback(button, "Could not verify your selection. Try again.");
        return;
      }
      if (result.status === "fulfilled") kept.push(result.value);
    }
    if (comparison.read().join() !== before.join()) {
      showFeedback(button, "Your selection changed. Try again.");
      return;
    }
    comparison.write(kept.map((property) => property.id));
    if (kept.length >= COMPARE_LIMIT) {
      showFeedback(button, "You can compare up to three properties.");
    } else if (!compatible(candidate.value, candidate.value) || kept.some((item) => !compatible(item, candidate.value))) {
      showFeedback(button, "Choose properties with the same listing purpose and category.");
    } else {
      comparison.write([...kept.map((property) => property.id), id]);
      showFeedback(button, "Property added to comparison.");
    }
  } finally {
    pending = false;
    button.disabled = false;
    refresh();
  }
});

window.addEventListener("estatevista:property-workflows", (event) => detailControl(event.detail));
window.addEventListener("storage", (event) => { if (event.key === comparison.key || event.key === null) refresh(); });
const observer = new MutationObserver((records) => {
  if (records.some((record) => [...record.addedNodes].some((node) => node.nodeType === 1 &&
      (node.matches("[data-compare-id]") || node.querySelector("[data-compare-id]"))))) refresh();
});
observer.observe(document.querySelector("main") ?? document.body, { childList: true, subtree: true });
detailControl(window.EVActiveProperty);
refresh();
