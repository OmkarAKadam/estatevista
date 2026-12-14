const journeyChapters = [...document.querySelectorAll("[data-chapter]")];
const journeyImages = [...document.querySelectorAll("[data-journey-image]")];
const journeyCaptions = [
  "Begin with a place that draws you in.",
  "Bring the useful details into view.",
  "Connect when the next step feels right."
];

function activateJourney(index) {
  if (index < 0 || index >= journeyChapters.length) return;
  journeyChapters.forEach((chapter, position) => {
    chapter.classList.toggle("is-active", position === index);
    if (position === index) chapter.setAttribute("aria-current", "step");
    else chapter.removeAttribute("aria-current");
  });
  journeyImages.forEach((image, position) => image.classList.toggle("is-active", position === index));
  const caption = document.querySelector("[data-journey-caption]");
  const count = document.querySelector("[data-journey-count]");
  const progress = document.querySelector("[data-journey-progress]");
  if (caption) caption.textContent = journeyCaptions[index];
  if (count) count.textContent = String(index + 1).padStart(2, "0");
  if (progress) progress.style.width = `${((index + 1) / journeyChapters.length) * 100}%`;
}

function observeChapters(nodes, callback) {
  if (!nodes.length) return;
  if ("IntersectionObserver" in window) {
    let active = -1;
    const observer = new IntersectionObserver((entries) => {
      const visible = entries.filter((entry) => entry.isIntersecting)
        .sort((a, b) => b.intersectionRatio - a.intersectionRatio)[0];
      if (!visible) return;
      const index = nodes.indexOf(visible.target);
      if (index !== active) {
        active = index;
        callback(index);
      }
    }, { rootMargin: "-36% 0px -36% 0px", threshold: [0, .2, .45, .7, 1] });
    nodes.forEach((node) => observer.observe(node));
    return;
  }

  let scheduled = false;
  const update = () => {
    scheduled = false;
    const marker = window.innerHeight * .5;
    const index = nodes.reduce((best, node, current) => {
      const rect = node.getBoundingClientRect();
      const distance = Math.abs((rect.top + rect.bottom) / 2 - marker);
      return distance < best.distance ? { index: current, distance } : best;
    }, { index: 0, distance: Infinity }).index;
    callback(index);
  };
  window.addEventListener("scroll", () => {
    if (!scheduled) {
      scheduled = true;
      requestAnimationFrame(update);
    }
  }, { passive: true });
  update();
}

observeChapters(journeyChapters, activateJourney);

const featureChapters = [...document.querySelectorAll("[data-feature-chapter]")];
const featureImages = [...document.querySelectorAll("[data-feature-image]")];
const featureButtons = [...document.querySelectorAll("[data-feature-select]")];
const featureCaptions = [
  "Explore by place, type and the details that matter.",
  "See compatible property details alongside one another.",
  "Find a professional and start a conversation.",
  "Explore visit scheduling and financial tools on eligible listings."
];

function activateFeature(index) {
  if (index < 0 || index >= featureChapters.length) return;
  featureChapters.forEach((chapter, position) => {
    chapter.classList.toggle("is-active", position === index);
    if (position === index) chapter.setAttribute("aria-current", "step");
    else chapter.removeAttribute("aria-current");
  });
  featureButtons.forEach((button, position) => button.setAttribute("aria-pressed", String(position === index)));
  featureImages.forEach((image, position) => image.classList.toggle("is-active", position === index));
  const caption = document.querySelector("[data-feature-caption]");
  const count = document.querySelector("[data-feature-count]");
  const progress = document.querySelector("[data-feature-progress]");
  if (caption) caption.textContent = featureCaptions[index];
  if (count) count.textContent = String(index + 1).padStart(2, "0");
  if (progress) progress.style.width = `${((index + 1) / featureChapters.length) * 100}%`;
}

observeChapters(featureChapters, activateFeature);

const motionSections = [...document.querySelectorAll("[data-motion-reveal]")];
if ("IntersectionObserver" in window && motionSections.length) {
  const revealObserver = new IntersectionObserver((entries, observer) => {
    entries.forEach((entry) => {
      if (!entry.isIntersecting) return;
      entry.target.classList.add("is-revealed");
      observer.unobserve(entry.target);
    });
  }, { rootMargin: "0px 0px -8% 0px", threshold: .08 });
  motionSections.forEach((section) => revealObserver.observe(section));
} else {
  motionSections.forEach((section) => section.classList.add("is-revealed"));
}

featureButtons.forEach((button, index) => {
  button.addEventListener("click", () => activateFeature(index));
  button.addEventListener("keydown", (event) => {
    let next = index;
    if (event.key === "ArrowDown" || event.key === "ArrowRight") next = (index + 1) % featureButtons.length;
    else if (event.key === "ArrowUp" || event.key === "ArrowLeft") next = (index - 1 + featureButtons.length) % featureButtons.length;
    else if (event.key === "Home") next = 0;
    else if (event.key === "End") next = featureButtons.length - 1;
    else return;
    event.preventDefault();
    featureButtons[next].focus();
    activateFeature(next);
    featureButtons[next].scrollIntoView({ behavior: matchMedia("(prefers-reduced-motion: reduce)").matches ? "auto" : "smooth", block: "center" });
  });
});
