const reducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)");

const chapters = [...document.querySelectorAll("[data-chapter]")];
const journeyImages = [...document.querySelectorAll("[data-journey-image]")];

function activateChapter(index) {
  chapters.forEach((chapter, position) => {
    chapter.classList.toggle("is-active", position === index);
    if (position === index) chapter.setAttribute("aria-current", "step");
    else chapter.removeAttribute("aria-current");
  });
  journeyImages.forEach((image, position) => image.classList.toggle("is-active", position === index));
}

if ("IntersectionObserver" in window && !reducedMotion.matches && chapters.length) {
  const chapterObserver = new IntersectionObserver((entries) => {
    const visible = entries.filter((entry) => entry.isIntersecting)
      .sort((a, b) => b.intersectionRatio - a.intersectionRatio)[0];
    if (visible) activateChapter(chapters.indexOf(visible.target));
  }, { rootMargin: "-32% 0px -32% 0px", threshold: [0, .2, .5, .8] });
  chapters.forEach((chapter) => chapterObserver.observe(chapter));
}

const featureTabs = [...document.querySelectorAll("[data-feature]")];
const featureImage = document.querySelector("[data-feature-image]");
const featurePanel = document.getElementById("featurePanel");
const featureCaptions = ["Explore at your own pace", "See meaningful differences", "Find the right point of contact", "Make space for your next step"];
const featureDescriptions = [
  ["/assets/images/heroes/hero-home-exterior.webp", "Contemporary home framed by its landscape"],
  ["/assets/images/categories/apartments.webp", "Apartment building with contemporary architecture"],
  ["/assets/images/heroes/studio-court.webp", "Quiet architectural courtyard with greenery"],
  ["/assets/images/about/studio-interior.webp", "Light-filled interior with natural materials"]
];

function selectFeature(index, moveFocus = false) {
  featureTabs.forEach((tab, position) => {
    const selected = position === index;
    tab.setAttribute("aria-selected", String(selected));
    tab.tabIndex = selected ? 0 : -1;
    if (selected) featurePanel?.setAttribute("aria-labelledby", tab.id);
  });
  if (moveFocus) featureTabs[index].focus();
  if (!featureImage || !featureDescriptions[index]) return;
  const [src, alt] = featureDescriptions[index];
  const update = () => {
    featureImage.src = src;
    featureImage.alt = alt;
    featureImage.classList.remove("is-changing");
    featurePanel?.querySelector("[data-feature-caption]")?.replaceChildren(featureCaptions[index]);
  };
  if (reducedMotion.matches) update();
  else {
    featureImage.classList.add("is-changing");
    window.setTimeout(update, 160);
  }
}

featureTabs.forEach((tab, index) => {
  tab.addEventListener("click", () => selectFeature(index));
  tab.addEventListener("focus", () => selectFeature(index));
  tab.addEventListener("keydown", (event) => {
    let next = index;
    if (event.key === "ArrowDown" || event.key === "ArrowRight") next = (index + 1) % featureTabs.length;
    else if (event.key === "ArrowUp" || event.key === "ArrowLeft") next = (index - 1 + featureTabs.length) % featureTabs.length;
    else if (event.key === "Home") next = 0;
    else if (event.key === "End") next = featureTabs.length - 1;
    else return;
    event.preventDefault();
    selectFeature(next, true);
  });
});
