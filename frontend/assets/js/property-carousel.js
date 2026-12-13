const mounted = new WeakMap();

/** Return a disposer. The caller owns the collection's content and loading state. */
export function mountPropertyCarousel(track, { autoplay = true, interval = 3500 } = {}) {
  if (mounted.has(track)) return mounted.get(track);
  const section = track.closest("section");
  const label = section.querySelector("h2").textContent;
  const motion = matchMedia("(prefers-reduced-motion: reduce)");
  const events = new AbortController();
  const options = { signal: events.signal, passive: true };
  const controls = document.createElement("div");
  controls.className = "rail-controls";
  track.setAttribute("role", "region");
  track.setAttribute("aria-label", label);
  track.tabIndex = 0;
  let visible = false;
  let paused = false;
  let hovering = false;
  let touching = false;
  let timer, frame, lastWritten;

  function button(name, glyph, action) {
    const control = document.createElement("button");
    control.type = "button";
    control.textContent = glyph;
    control.setAttribute("aria-label", name + " " + label.toLowerCase());
    control.addEventListener("click", action, options);
    controls.append(control);
    return control;
  }
  const step = () => track.firstElementChild.offsetWidth + parseFloat(getComputedStyle(track).columnGap);
  function manual(direction) {
    stop();
    if (track.firstElementChild) track.scrollBy({ left: direction * step(), behavior: motion.matches ? "instant" : "smooth" });
    schedule();
  }
  const prev = button("Previous", "←", () => manual(-1));
  const next = button("Next", "→", () => manual(1));
  const toggle = button("Pause", "Pause", () => {
    paused = !paused;
    toggle.textContent = paused ? "Resume" : "Pause";
    toggle.setAttribute("aria-label", toggle.textContent + " automatic scrolling for " + label);
    reset();
  });
  toggle.className = "rail-controls__motion";
  toggle.setAttribute("aria-label", "Pause automatic scrolling for " + label);
  track.after(controls);

  function update() {
    const end = track.scrollWidth - track.clientWidth;
    controls.hidden = !track.clientWidth || end <= 2;
    prev.disabled = track.scrollLeft < 2;
    next.disabled = track.scrollLeft >= end - 2;
    toggle.hidden = !autoplay || motion.matches;
  }
  function stop() {
    clearTimeout(timer);
    cancelAnimationFrame(frame);
    frame = null;
    track.classList.remove("is-advancing");
  }
  function eligible() {
    return autoplay && visible && !paused && !hovering && !touching && !motion.matches &&
      !document.hidden && !controls.hidden && !section.contains(document.activeElement) &&
      track.firstElementChild && track.getAttribute("aria-busy") !== "true";
  }
  function schedule(delay = interval) {
    clearTimeout(timer);
    if (eligible()) timer = setTimeout(advance, delay);
  }
  function reset() {
    stop();
    update();
    schedule();
  }
  function advance() {
    if (!eligible()) return;
    const start = track.scrollLeft;
    const end = track.scrollWidth - track.clientWidth;
    const target = next.disabled ? 0 : Math.min(end, start + step());
    const began = performance.now();
    const duration = 800;
    track.classList.add("is-advancing");
    function draw(now) {
      const fraction = Math.min(1, (now - began) / duration);
      const eased = fraction * fraction * (3 - 2 * fraction);
      track.scrollLeft = start + (target - start) * eased;
      lastWritten = track.scrollLeft;
      if (fraction < 1) frame = requestAnimationFrame(draw);
      else {
        frame = null;
        track.classList.remove("is-advancing");
        schedule(interval - duration);
      }
    }
    frame = requestAnimationFrame(draw);
  }
  track.addEventListener("scroll", () => {
    update();
    if (frame == null && lastWritten !== track.scrollLeft) schedule();
  }, options);
  section.addEventListener("pointerenter", event => { hovering = event.pointerType !== "touch"; reset(); }, options);
  section.addEventListener("pointerleave", () => { hovering = false; reset(); }, options);
  section.addEventListener("touchstart", () => { touching = true; reset(); }, options);
  function endTouch(event) { touching = event.touches.length > 0; reset(); }
  section.addEventListener("touchend", endTouch, options);
  section.addEventListener("touchcancel", endTouch, options);
  track.addEventListener("wheel", reset, options);
  section.addEventListener("focusin", reset, options);
  section.addEventListener("focusout", () => queueMicrotask(() => { if (!events.signal.aborted) reset(); }), options);
  document.addEventListener("visibilitychange", reset, options);
  motion.addEventListener("change", reset, options);
  const intersection = new IntersectionObserver(([entry]) => { visible = entry.isIntersecting; reset(); });
  const resize = new ResizeObserver(reset);
  const mutation = new MutationObserver(reset);
  intersection.observe(track);
  resize.observe(track);
  mutation.observe(track, { childList: true, attributes: true, attributeFilter: ["hidden", "aria-busy"] });
  reset();
  function dispose() {
    stop();
    events.abort();
    intersection.disconnect();
    resize.disconnect();
    mutation.disconnect();
    controls.remove();
    mounted.delete(track);
  }
  mounted.set(track, dispose);
  return dispose;
}

function mountCollections() {
  document.querySelectorAll("[data-property-track]").forEach(track => mountPropertyCarousel(track));
}
window.addEventListener("pagehide", event => {
  if (!event.persisted) document.querySelectorAll("[data-property-track]").forEach(track => mounted.get(track)?.());
});
mountCollections();
