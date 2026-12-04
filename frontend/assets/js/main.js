/**
 * EstateVista — shared foundation script.
 *
 * Sets the progressive-enhancement class and updates the year in the footer.
 *
 * Page-level behaviour lives in its own file (home.js, properties.js, ...).
 */
(function () {
  "use strict";

  document.documentElement.classList.add("ev-js");

  /** Fill any [data-current-year] element with the current year. */
  function setCurrentYear() {
    var year = String(new Date().getFullYear());
    var nodes = document.querySelectorAll("[data-current-year]");

    Array.prototype.forEach.call(nodes, function (node) {
      node.textContent = year;
    });
  }

  function init() {
    setCurrentYear();
    if (!("IntersectionObserver" in window) ||
        window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
      return;
    }
    var observer = new IntersectionObserver(function (entries) {
      entries.forEach(function (entry) {
        if (entry.isIntersecting) {
          entry.target.classList.add("ev-revealed");
          observer.unobserve(entry.target);
        }
      });
    }, { rootMargin: "0px 0px -24px" });
    document.querySelectorAll("[data-reveal]").forEach(function (section) {
      observer.observe(section);
    });
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init);
  } else {
    init();
  }
})();
