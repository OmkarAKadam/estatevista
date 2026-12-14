document.querySelectorAll("[data-focus-form]").forEach((link) => {
  link.addEventListener("click", (event) => {
    const heading = document.getElementById("contactFormHeading");
    if (!heading) return;
    event.preventDefault();
    heading.scrollIntoView({ behavior: matchMedia("(prefers-reduced-motion: reduce)").matches ? "auto" : "smooth", block: "start" });
    window.setTimeout(() => document.getElementById("contactName")?.focus({ preventScroll: true }), 0);
  });
});
