import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import vm from "node:vm";

const source = name => readFile(new URL("../assets/js/" + name, import.meta.url), "utf8");

test("the rail follows native scroll position, resizing and data replacement", async () => {
  const listeners = {};
  let resize, mutation, controls, delta;
  const track = {
    clientWidth: 600, scrollWidth: 1130, scrollLeft: 0, firstElementChild: { offsetWidth: 280 },
    closest: () => ({ querySelector: () => ({ textContent: "Latest properties" }) }),
    setAttribute() {}, after(node) { controls = node.children; },
    addEventListener(event, callback) { listeners[event] = callback; },
    scrollBy(options) { delta = options.left; }
  };
  const document = {
    querySelectorAll: () => [track],
    createElement: () => ({
      children: [], append(child) { this.children.push(child); },
      setAttribute() {}, addEventListener(event, callback) { this[event] = callback; }
    })
  };
  vm.runInNewContext((await source("property-carousel.js")).replace("export function", "function"), {
    document, getComputedStyle: () => ({ columnGap: "16px" }), matchMedia: () => ({ matches: true }),
    ResizeObserver: class { constructor(fn) { resize = fn; } observe() {} },
    MutationObserver: class { constructor(fn) { mutation = fn; } observe() {} }
  });
  const [prev, next] = controls;
  assert.ok(prev.disabled);
  assert.equal(next.disabled, false);
  next.click();
  assert.equal(delta, 296);
  track.scrollLeft = 530;
  listeners.scroll();
  assert.ok(next.disabled);
  assert.equal(prev.disabled, false);
  track.clientWidth = 1130;
  track.scrollLeft = 0;
  resize();
  assert.ok(prev.disabled && next.disabled);
  track.scrollWidth = 1500;
  mutation();
  assert.equal(next.disabled, false);
});

test("hero scheduling respects visibility, focus, explicit pause and reduced motion", async () => {
  const node = () => ({
    events: {}, children: [], dataset: {}, classList: { toggle() {} },
    addEventListener(k, fn) { this.events[k] = fn; }, setAttribute(k, v) { this[k] = v; },
    append(v) { this.children.push(v); }, before() {}
  });
  const hero = node(), controls = node(), play = node(), document = node(), motion = node();
  const elements = new Map();
  controls.querySelector = k => {
    if (!elements.has(k)) elements.set(k, node());
    return elements.get(k);
  };
  elements.set("[data-play]", play);
  const slides = Array.from({length: 4}, () => ({...node(), querySelector: () => ({dataset:{}, decode: async () => {}})}));
  hero.querySelectorAll = () => slides;
  hero.querySelector = () => controls;
  hero.contains = active => active === play;
  document.querySelector = () => hero;
  document.createElement = node;
  let observe, timer;
  vm.runInNewContext(await source("home-scenes.js"), {
    document, matchMedia: () => motion, queueMicrotask,
    setTimeout: fn => { timer = fn; return 1; }, clearTimeout: () => { timer = null; },
    IntersectionObserver: class {constructor(fn) { observe = fn; } observe() {} }
  });
  observe([{isIntersecting:true}]);
  assert.equal(typeof timer, "function");
  await timer();
  assert.equal(slides[1].inert, false);
  assert.ok(slides[0].inert);
  document.activeElement = play;
  hero.events.focusin();
  assert.equal(timer, null);
  document.activeElement = null;
  document.hidden = true;
  document.events.visibilitychange();
  assert.equal(timer, null);
  document.hidden = false;
  observe([{isIntersecting:false}]);
  assert.equal(timer, null);
  observe([{isIntersecting:true}]);
  play.onclick();
  assert.equal(timer, null);
  document.events.visibilitychange();
  assert.equal(timer, null);
  play.onclick();
  assert.equal(typeof timer, "function");
  motion.matches = true;
  motion.events.change();
  assert.equal(timer,null);
  await elements.get("[data-prev]").onclick();
  assert.equal(slides[0].inert,false);
});

test("the homepage exposes one initial scene and groups conditional collections before categories", async () => {
  const html = await readFile(new URL("../index.html", import.meta.url), "utf8");
  assert.equal((html.match(/<h1>/g) || []).length, 1);
  assert.equal((html.match(/class="home-slide" inert aria-hidden="true"/g) || []).length, 3);
  assert.equal((html.match(/data-property-track/g) || []).length, 3);
  const hooks = ['id="latestGrid"', "data-suggested-properties hidden", "data-recent-properties hidden", 'class="category-grid"'];
  const positions = hooks.map(h => html.indexOf(h));
  assert.ok(positions.every((value,i) => value >= 0 && (!i || value > positions[i-1])));
  assert.match(html, /fetchpriority="high"/);
});
