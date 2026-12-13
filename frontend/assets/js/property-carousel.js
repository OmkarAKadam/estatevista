/** Enhance an existing collection. Rendering, eligibility and data stay with its caller. */
export function mountPropertyCarousel(track) {
  const section = track.closest("section");
  const label = section.querySelector("h2").textContent;
  const controls = document.createElement("div");
  controls.className = "rail-controls";
  track.setAttribute("role", "region");
  track.setAttribute("aria-label", label);
  track.tabIndex = 0;

  function button(direction, glyph, name) {
    const control = document.createElement("button");
    control.type = "button";
    control.textContent = glyph;
    control.setAttribute("aria-label", name + " " + label.toLowerCase());
    control.addEventListener("click", () => {
      const card = track.firstElementChild;
      if (!card) return;
      const step = card.offsetWidth + parseFloat(getComputedStyle(track).columnGap);
      track.scrollBy({ left: direction * step, behavior: matchMedia("(prefers-reduced-motion: reduce)").matches ? "instant" : "smooth" });
    });
    controls.append(control);
    return control;
  }
  const prev = button(-1, "←", "Previous");
  const next = button(1, "→", "Next");
  track.after(controls);
  function update() {
    const end = track.scrollWidth - track.clientWidth;
    controls.hidden = !track.clientWidth || end <= 2;
    prev.disabled = track.scrollLeft < 2;
    next.disabled = track.scrollLeft >= end - 2;
  }
  track.addEventListener("scroll", update, { passive: true });
  new ResizeObserver(update).observe(track);
  new MutationObserver(update).observe(track, { childList: true });
  update();
}
document.querySelectorAll("[data-property-track]").forEach(mountPropertyCarousel);
