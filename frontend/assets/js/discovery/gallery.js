import { galleryUrl, optimizedImage, nextImage } from "./gallery-media.js";

const main = document.querySelector("#detailMainImage");
const thumbs = document.querySelector("#detailThumbs");
const caption = document.querySelector("#detailImageCaption");
const opener = document.querySelector("[data-gallery-open]");
const dialog = document.querySelector("[data-gallery-dialog]");
const zoom = dialog.querySelector("[data-gallery-zoom]");
const viewport = dialog.querySelector("[data-gallery-viewport]");
const full = viewport.querySelector("img");
const count = dialog.querySelector("[data-gallery-count]");
const inlineCount = document.querySelector("#detailImageCount");
const controls = [...document.querySelectorAll("[data-gallery-step]")];
const placeholder = window.EVPropertyCard.PLACEHOLDER_IMAGE;
let assets = [];
let active = 0;
let touch = null;
let propertyTitle = "";

function resetZoom() {
  viewport.classList.remove("discovery-gallery-zoomed");
  viewport.scrollTo(0, 0);
  zoom.setAttribute("aria-pressed", "false");
  zoom.textContent = "Zoom in";
}

function showImage(image, asset, width, responsive = false) {
  image.onerror = () => {
    image.onerror = null;
    image.removeAttribute("srcset");
    image.src = placeholder;
    image.alt = "Property photograph unavailable";
  };
  image.alt = asset.alt || "Photograph of " + propertyTitle;
  image.removeAttribute("srcset");
  if (responsive && optimizedImage(asset.url, 640) !== asset.url) {
    image.srcset = optimizedImage(asset.url, 640) + " 640w, " + optimizedImage(asset.url, width) + " " + width + "w";
    image.sizes = "(max-width: 700px) 100vw, 60vw";
  }
  image.src = optimizedImage(asset.url, width);
}

function select(index) {
  active = index;
  const image = assets[active];
  main.classList.add("is-changing");
  requestAnimationFrame(() => requestAnimationFrame(() => main.classList.remove("is-changing")));
  showImage(main, image, 1200, true);
  const position = "Image " + (active + 1) + " of " + assets.length;
  caption.textContent = image.fallback ? "No photograph is available for this property." : position;
  count.textContent = position;
  if (inlineCount) inlineCount.textContent = image.fallback ? "Photograph unavailable" : assets.length > 1 ? position : "1 photograph";
  [...thumbs.children].forEach((thumb) => thumb.setAttribute("aria-pressed", String(Number(thumb.dataset.imageIndex) === active)));
  if (dialog.open) {
    resetZoom();
    showImage(full, image, 1600);
  }
}

function step(delta) {
  if (assets.length > 1) select(nextImage(active, delta, assets.length));
}

function keys(event) {
  if (event.key !== "ArrowLeft" && event.key !== "ArrowRight") return;
  event.preventDefault();
  step(event.key === "ArrowRight" ? 1 : -1);
  if (thumbs.contains(event.target)) thumbs.querySelector(`[data-image-index="${active}"]`)?.focus();
}

function gestures(surface) {
  surface.addEventListener("pointerdown", (event) => {
    if (event.pointerType === "touch" && !viewport.classList.contains("discovery-gallery-zoomed")) {
      touch = { x: event.clientX, y: event.clientY };
    }
  });
  surface.addEventListener("pointercancel", () => { touch = null; });
  surface.addEventListener("pointerup", (event) => {
    if (!touch || event.pointerType !== "touch") return;
    const dx = event.clientX - touch.x;
    const dy = event.clientY - touch.y;
    touch = null;
    if (Math.abs(dx) >= 48 && Math.abs(dx) > 1.5 * Math.abs(dy)) step(dx < 0 ? 1 : -1);
  });
}

function mount({ property } = {}) {
  if (dialog.open) dialog.close();
  thumbs.replaceChildren();
  propertyTitle = property?.title ?? "";
  assets = (property?.images ?? []).map((asset) => ({
    url: galleryUrl(window.EVPropertyCard.resolveImagePath(asset.url), location.origin), alt: asset.alt, primary: asset.primary
  })).filter((asset) => asset.url !== placeholder);
  const real = assets.length > 0;
  opener.hidden = !real;
  thumbs.hidden = assets.length < 2;
  controls.forEach((control) => { control.hidden = assets.length < 2; });
  if (!real) assets = [{ url: placeholder, alt: "Property photograph unavailable", fallback: true }];
  if (assets.length > 1) assets.slice(1, 3).forEach((asset, offset) => {
    const i = offset + 1;
    const button = document.createElement("button");
    button.className = "property-gallery__thumb";
    button.type = "button";
    button.setAttribute("aria-label", "Show image " + (i + 1) + " of " + assets.length);
    button.dataset.imageIndex = String(i);
    const image = document.createElement("img");
    image.width = 160;
    image.height = 120;
    image.loading = "lazy";
    image.decoding = "async";
    showImage(image, asset, 240);
    image.alt = "";
    button.append(image);
    button.addEventListener("click", () => select(i));
    thumbs.append(button);
  });
  select(Math.max(0, assets.findIndex((asset) => asset.primary)));
}

controls.forEach((control) => control.addEventListener("click", () => step(Number(control.dataset.galleryStep))));
opener.addEventListener("click", () => {
  if (dialog.open || opener.hidden) return;
  dialog.showModal();
  document.documentElement.classList.add("discovery-gallery-open");
  select(active);
  dialog.querySelector("[data-gallery-close]").focus();
});
dialog.querySelector("[data-gallery-close]").addEventListener("click", () => dialog.close());
dialog.addEventListener("close", () => {
  document.documentElement.classList.remove("discovery-gallery-open");
  full.removeAttribute("src");
  resetZoom();
  if (!opener.hidden) opener.focus();
});
zoom.addEventListener("click", () => {
  const magnified = viewport.classList.toggle("discovery-gallery-zoomed");
  zoom.setAttribute("aria-pressed", String(magnified));
  zoom.textContent = magnified ? "Zoom out" : "Zoom in";
});
dialog.addEventListener("keydown", keys);
document.querySelector(".property-gallery").addEventListener("keydown", keys);
gestures(viewport);
gestures(main);
window.addEventListener("estatevista:property-workflows", (event) => mount(event.detail));
mount(window.EVActiveProperty);
