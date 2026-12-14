import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";

const source = (path) => readFile(new URL("../" + path, import.meta.url), "utf8");

test("About presents the compact editorial story and two scroll-driven narratives", async () => {
  const html = await source("about.html");
  const js = await source("assets/js/about.js");
  const css = await source("assets/css/about.css");
  for (const section of ["About EstateVista", "A better perspective", "01 / The idea behind EstateVista", "02 / What guides us", "03 / The EstateVista experience", "04 / Made for the way you move", "Different perspectives", "05 / Considered in every detail"]) {
    assert.ok(html.includes(section), `missing About section: ${section}`);
  }
  assert.equal((html.match(/data-chapter="\d"/g) ?? []).length, 3);
  assert.equal((html.match(/class="aa-chapter__mobile-image"/g) ?? []).length, 3);
  assert.equal((html.match(/data-feature-select="\d"/g) ?? []).length, 4);
  assert.equal((html.match(/class="aa-feature-chapter__mobile-image"/g) ?? []).length, 4);
  assert.doesNotMatch(html, /role="tab"|aa-hero__photo|aa-interlude|aa-close/);
  assert.match(js, /ArrowDown.*ArrowRight/);
  assert.match(js, /observeChapters\(journeyChapters, activateJourney\)/);
  assert.match(js, /observeChapters\(featureChapters, activateFeature\)/);
  assert.match(js, /IntersectionObserver/);
  assert.match(js, /requestAnimationFrame/);
  assert.match(js, /prefers-reduced-motion/);
  assert.match(css, /@media \(max-width: 767\.98px\)/);
  assert.match(css, /\.aa-hero h1 \{ max-width: 12ch; font-size: clamp\(32px, 12vw, 83px\); \}/);
  assert.match(css, /\.aa-feature-picture \{ display: none; position: relative; top: auto; \}/);
  assert.match(css, /@media \(prefers-reduced-motion: reduce\)/);
  assert.doesNotMatch(html, /Ananya Rao|Dev Malhotra|Meera Iyer|14 Meridian Court/);
});

test("Contact keeps the backend form contract and offers usable pathways and disclosures", async () => {
  const html = await source("contact.html");
  const controller = await source("assets/js/contact.js");
  const pageController = await source("assets/js/contact-page.js");
  const css = await source("assets/css/contact.css");
  for (const field of ["contactName", "contactEmail", "contactSubject", "contactMessage", "formAlert", "formStatus", "contactSubmit"]) {
    assert.match(html, new RegExp(`id="${field}"`), `missing Contact contract field ${field}`);
  }
  for (const question of ["How do I contact an agent", "Can I compare properties", "Can I arrange a visit", "What should I use the contact form for", "How do I start exploring"]) {
    assert.ok(html.includes(question), `missing FAQ: ${question}`);
  }
  assert.match(controller, /apiRequest\("\/contact"/);
  assert.match(controller, /isSubmitting/);
  assert.match(controller, /Your message is still in the form/);
  assert.match(pageController, /prefers-reduced-motion/);
  assert.match(css, /details\[open\]/);
  assert.match(css, /@media \(max-width: 767\.98px\)/);
  assert.match(css, /\.contact-start__intro h1 \{ max-width: 12ch; font-size: clamp\(28px, 12vw, 78px\); \}/);
  assert.match(css, /contact-start__intro \{ display: contents; \}/);
  assert.match(css, /\.contact-form-panel \{ order: 4;/);
  assert.match(css, /\.contact-start__intro figure \{ order: 6;/);
  assert.doesNotMatch(html, /contact-close|Your next move/);
  assert.doesNotMatch(html, /hello@estatevista\.example|\+91 80 4567 1200|14 Meridian Court/);
});
