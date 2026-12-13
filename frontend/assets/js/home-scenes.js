const hero = document.querySelector(".home-hero");
const slides = [...hero.querySelectorAll(".home-slide")];
const controls = hero.querySelector(".scene-controls");
const play = document.createElement("button");
const motion = matchMedia("(prefers-reduced-motion: reduce)");
let index = 0;
let requested = 0;
let paused = motion.matches;
let visible = false;
let hovering = false;
let timer;
let touch;

function prepare(slide) {
  const image = slide.querySelector("img");
  if (image.dataset.src) {
    image.srcset = image.dataset.srcset;
    image.src = image.dataset.src;
    delete image.dataset.src;
  }
  return image;
}

function schedule() {
  clearTimeout(timer);
  play.setAttribute("aria-label", paused ? "Play slideshow" : "Pause slideshow");
  play.textContent = paused ? "Play" : "Pause";
  if (paused || !visible || document.hidden || hovering || hero.contains(document.activeElement)) return;
  timer = setTimeout(() => change(index + 1), 7000);
}

async function change(target) {
  clearTimeout(timer);
  const next = (target + slides.length) % slides.length;
  requested = next;
  const image = prepare(slides[next]);
  try { await image.decode(); } catch { /* The forest surface also supports the copy. */ }
  if (requested !== next) return;
  slides.forEach((slide, position) => {
    const active = position === next;
    slide.inert = !active;
    slide.setAttribute("aria-hidden", String(!active));
    slide.classList.toggle("is-active", active);
    indicators[position].setAttribute("aria-current", String(active));
  });
  index = next;
  controls.querySelector("[data-position]").textContent = "0" + (index + 1) + " / 04";
  schedule();
}

const progress = document.createElement("div");
progress.className = "scene-progress";
const indicators = slides.map((slide, position) => {
  const indicator = document.createElement("button");
  indicator.type = "button";
  indicator.setAttribute("aria-label", "Show scene " + (position + 1));
  indicator.setAttribute("aria-current", String(position === 0));
  indicator.addEventListener("click", () => change(position));
  progress.append(indicator);
  return indicator;
});
play.type = "button";
play.setAttribute("data-play", "");
progress.append(play);
controls.before(progress);
controls.hidden = false;
controls.querySelector("[data-prev]").onclick = () => change(requested - 1);
controls.querySelector("[data-next]").onclick = () => change(requested + 1);
play.onclick = () => { paused = !paused; schedule(); };
hero.addEventListener("pointerenter", event => { hovering = event.pointerType === "mouse"; schedule(); });
hero.addEventListener("pointerleave", () => { hovering = false; schedule(); });
hero.addEventListener("focusin", schedule);
hero.addEventListener("focusout", () => queueMicrotask(schedule));
hero.addEventListener("touchstart", event => { touch = event.touches[0]; clearTimeout(timer); }, { passive: true });
hero.addEventListener("touchend", event => {
  if (!touch) return;
  const dx = event.changedTouches[0].clientX - touch.clientX;
  const dy = event.changedTouches[0].clientY - touch.clientY;
  touch = null;
  if (Math.abs(dx) > 50 && Math.abs(dx) > Math.abs(dy)) change(index + (dx < 0 ? 1 : -1));
  else schedule();
}, { passive: true });
hero.addEventListener("touchcancel", () => { touch = null; schedule(); });
motion.addEventListener("change", () => { if (motion.matches) paused = true; schedule(); });
document.addEventListener("visibilitychange", schedule);
new IntersectionObserver(([entry]) => { visible = entry.isIntersecting; schedule(); }).observe(hero);
schedule();
