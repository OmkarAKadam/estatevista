import "../public/property-public-api.js";
import { comparison, compatible, COMPARE_LIMIT, definitivelyUnavailable, propertyId } from "./local-properties.js";
import { createIcon } from "../ui-icons.js";

const api = window.EVPublicPropertyApi;
let pending = false;

const details = document.querySelector("#propertyDetail");
const bar = document.querySelector("[data-compare-bar]");
const counter = bar?.querySelector("[data-compare-count]");
const feedback = bar?.querySelector("[data-compare-feedback]");
let toastTimer;
let lastControl;

if (bar && counter && feedback) {
  bar.classList.add("discovery-compare-tray");
  bar.setAttribute("aria-label", "Property comparison selection");
  const icon = document.createElement("span");
  icon.className = "discovery-compare-tray__mark";
  icon.setAttribute("aria-hidden", "true");
  icon.append(createIcon("assignments", { size: 20 }));
  const countLabel = document.createElement("strong");
  const countNote = document.createElement("small");
  const countContent = document.createElement("span");
  countContent.className = "discovery-compare-tray__count-copy";
  countContent.append(countLabel, countNote);
  counter.className = "discovery-compare-tray__count";
  counter.replaceChildren(countContent);
  const go = document.createElement("a");
  go.className = "discovery-compare-tray__go";
  go.href = "/compare.html";
  go.textContent = "Compare";
  go.setAttribute("aria-label", "Compare selected properties");
  const clear = document.createElement("button");
  clear.className = "discovery-compare-tray__clear";
  clear.type = "button";
  clear.dataset.compareClear = "";
  clear.setAttribute("aria-label", "Clear all selected properties");
  const clearIcon = document.createElement("span");
  clearIcon.className = "discovery-compare-tray__clear-icon";
  clearIcon.append(createIcon("close", { size: 18 }));
  const clearLabel = document.createElement("span");
  clearLabel.className = "discovery-compare-tray__clear-label";
  clearLabel.textContent = "Clear all";
  clear.append(clearIcon, clearLabel);
  bar.replaceChildren(icon, counter, go, clear);
  document.body.append(bar);

  const toast = document.createElement("div");
  toast.className = "discovery-compare-toast";
  toast.dataset.compareFeedback = "";
  toast.id = "compare-action-feedback";
  toast.setAttribute("role", "status");
  toast.setAttribute("aria-live", "polite");
  toast.setAttribute("aria-atomic", "true");
  document.body.append(toast);

  function showFeedback(control, message, kind = "success") {
    if (!message) return;
    if (control) {
      lastControl?.removeAttribute("aria-describedby");
      lastControl = control;
      control.setAttribute("aria-describedby", toast.id);
    }
    window.clearTimeout(toastTimer);
    toast.textContent = message;
    toast.classList.toggle("is-error", kind === "error");
    toast.classList.add("is-visible");
    toastTimer = window.setTimeout(() => {
      toast.classList.remove("is-visible", "is-error");
      lastControl?.removeAttribute("aria-describedby");
      lastControl = null;
    }, kind === "error" ? 8500 : 4800);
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
    const compact = window.matchMedia("(max-width: 440px)").matches;
    countLabel.textContent = compact ? `${ids.length}/${COMPARE_LIMIT}`
      : `${ids.length} ${ids.length === 1 ? "property" : "properties"} selected`;
    counter.setAttribute("aria-label", `${ids.length} ${ids.length === 1 ? "property" : "properties"} selected out of up to ${COMPARE_LIMIT}.`);
    countNote.textContent = `Up to ${COMPARE_LIMIT} compatible listings`;
    bar.hidden = ids.length === 0;
    document.body.classList.toggle("has-discovery-compare-tray", ids.length > 0);
  }

  clear.addEventListener("click", () => {
    comparison.write([]);
    refresh();
    showFeedback(clear, "Comparison selection cleared.");
  });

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
      if (before.length >= COMPARE_LIMIT) {
        showFeedback(button, "You can compare up to three properties.", "error");
        return;
      }
      const results = await Promise.allSettled([...before, id].map((entry) => api.getPublishedDetail(entry)));
      const candidate = results.at(-1);
      if (candidate.status === "rejected") {
        showFeedback(button, definitivelyUnavailable(candidate.reason)
          ? "This property is unavailable." : "Could not check this property. Try again.", "error");
        return;
      }
      const kept = [];
      for (let index = 0; index < before.length; index++) {
        const result = results[index];
        if (result.status === "rejected" && !definitivelyUnavailable(result.reason)) {
          showFeedback(button, "Could not verify your selection. Try again.", "error");
          return;
        }
        if (result.status === "fulfilled") kept.push(result.value);
      }
      if (comparison.read().join() !== before.join()) {
        showFeedback(button, "Your selection changed. Try again.", "error");
        return;
      }
      comparison.write(kept.map((property) => property.id));
      if (kept.length >= COMPARE_LIMIT) {
        showFeedback(button, "You can compare up to three properties.", "error");
      } else if (!compatible(candidate.value, candidate.value) || kept.some((item) => !compatible(item, candidate.value))) {
        showFeedback(button, "Choose properties with the same listing purpose and category.", "error");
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
  window.addEventListener("resize", refresh, { passive: true });
  const observer = new MutationObserver((records) => {
    if (records.some((record) => [...record.addedNodes].some((node) => node.nodeType === 1 &&
        (node.matches("[data-compare-id]") || node.querySelector("[data-compare-id]"))))) refresh();
  });
  observer.observe(document.querySelector("main") ?? document.body, { childList: true, subtree: true });
  detailControl(window.EVActiveProperty);
  refresh();
}
