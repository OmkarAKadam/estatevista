import { createIcon } from "/assets/js/ui-icons.js";

document.querySelectorAll("[data-icon]").forEach((placeholder) => {
  const { icon, iconSize, iconLabel } = placeholder.dataset;
  const svg = createIcon(icon, { label: iconLabel });
  svg.classList.add("ev-icon");
  if (iconSize) svg.classList.add("ev-icon--" + iconSize);
  placeholder.append(svg);
});

const feedback = document.querySelector("#preview-feedback");
document.querySelectorAll("[data-preview-action]").forEach((button) => {
  button.addEventListener("click", () => {
    feedback.textContent = button.dataset.previewAction + " activated.";
  });
});

document.querySelectorAll(".ev-chip[aria-pressed]").forEach((chip) => {
  chip.addEventListener("click", () => {
    chip.setAttribute("aria-pressed", String(chip.getAttribute("aria-pressed") !== "true"));
  });
});

const motionClasses = ["fade", "rise", "scale", "slide"].map((name) => "ev-motion-" + name);
const target = document.querySelector("[data-motion-target]");
const motionFeedback = document.querySelector("[data-motion-feedback]");
const reduceMotion = window.matchMedia("(prefers-reduced-motion: reduce)");

document.querySelectorAll("[data-motion]").forEach((button) => {
  button.addEventListener("click", () => {
    target.classList.remove(...motionClasses);
    // Read layout after removing the class so repeated clicks restart the animation.
    target.getBoundingClientRect();
    target.classList.add("ev-motion-" + button.dataset.motion);
    motionFeedback.textContent = reduceMotion.matches
      ? "Reduced motion is enabled."
      : button.textContent + " transition preview.";
  });
});
