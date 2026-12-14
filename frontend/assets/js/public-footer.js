const footer = document.querySelector("[data-footer-reveal]");
const reduceMotion = window.matchMedia("(prefers-reduced-motion: reduce)");

if (footer && !reduceMotion.matches && "IntersectionObserver" in window) {
  const reveal = new IntersectionObserver((entries, observer) => {
    if (!entries.some((entry) => entry.isIntersecting)) return;
    footer.dataset.footerRevealed = "";
    observer.disconnect();
  }, { rootMargin: "0px 0px -3% 0px", threshold: .08 });
  reveal.observe(footer);
}

document.querySelectorAll("[data-footer-top]").forEach((link) => {
  link.addEventListener("click", (event) => {
    if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
    event.preventDefault();
    if (reduceMotion.matches) window.scrollTo(0, 0);
    else window.scrollTo({ top: 0, behavior: "smooth" });
    if (event.detail === 0) {
      document.querySelector("[data-public-header] .site-brand")?.focus({ preventScroll: true });
    }
  });
});
