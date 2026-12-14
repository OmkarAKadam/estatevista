import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import vm from "node:vm";

const source = name => readFile(new URL("../assets/js/" + name, import.meta.url), "utf8");

async function collection(reduced = false) {
  const timers = new Map(), frames = new Map();
  const node = () => ({
    listeners: {}, children: [], classList: { add() {}, remove() {} },
    contains: () => false, getAttribute: () => null, setAttribute() {}, remove() {},
    addEventListener(k, fn) { this.listeners[k] = fn; },
    append(child) { this.children.push(child); }
  });
  const section = node(), track = node(), document = node(), motion = node();
  const callbacks = {};
  let controls, delta, sequence = 0;
  section.querySelector = () => ({ textContent: "Latest properties" });
  Object.assign(track, {
    clientWidth: 600, scrollWidth: 1130, scrollLeft: 0, firstElementChild: { offsetWidth: 280 },
    closest: () => section, after(el) { controls = el.children; }, scrollBy(options) { delta = options.left; }
  });
  document.querySelectorAll = () => [track];
  document.createElement = node;
  motion.matches = reduced;
  const observer = key => class {
    constructor(fn) { callbacks[key] = fn; } observe() {} disconnect() {}
  };
  const context = {
    document, window: node(), getComputedStyle: () => ({ columnGap: "16px" }), matchMedia: () => motion,
    AbortController, queueMicrotask, performance: { now: () => 0 },
    setTimeout(fn, delay) { timers.set(++sequence, { fn, delay }); return sequence; },
    clearTimeout(id) { timers.delete(id); },
    requestAnimationFrame(fn) { frames.set(++sequence,fn); return sequence; },
    cancelAnimationFrame(id) { frames.delete(id); },
    IntersectionObserver: observer("visible"), ResizeObserver: observer("resize"), MutationObserver: observer("mutation")
  };
  vm.runInNewContext((await source("property-carousel.js")).replace("export function", "function"), context);
  function fire(map, time) {
    const [id, task] = map.entries().next().value;
    map.delete(id);
    (task.fn || task)(time);
  }
  return { track, section, document, motion, timers, frames, callbacks, controls,
    step: () => { fire(timers); fire(frames,800); track.listeners.scroll(); },
    delta: () => delta, dispose: context.mountPropertyCarousel(track) };
}

test("the rail follows native scroll position, resizing and data replacement", async () => {
  const { track, controls, delta, callbacks } = await collection(true);
  const [prev, next] = controls;
  assert.ok(prev.disabled);
  assert.equal(next.disabled, false);
  next.listeners.click();
  assert.equal(delta(), 296);
  track.scrollLeft = 530;
  track.listeners.scroll();
  assert.ok(next.disabled);
  assert.equal(prev.disabled, false);
  track.clientWidth = 1130;
  track.scrollLeft = 0;
  callbacks.resize();
  assert.ok(prev.disabled && next.disabled);
  track.scrollWidth = 1500;
  callbacks.mutation();
  assert.equal(next.disabled, false);
});

test("visible collections advance a card at a time and smoothly return to the first", async () => {
  const rail = await collection();
  assert.equal(rail.timers.size,0);
  rail.callbacks.visible([{isIntersecting:true}]);
  rail.callbacks.resize();
  rail.callbacks.mutation();
  assert.equal(rail.timers.size,1);
  assert.equal([...rail.timers.values()][0].delay,3500);
  rail.step();
  assert.equal(rail.track.scrollLeft,296);
  rail.step();
  assert.equal(rail.track.scrollLeft,530);
  rail.step();
  assert.equal(rail.track.scrollLeft,0);
  rail.dispose();
  assert.equal(rail.timers.size,0);
  assert.equal(rail.frames.size,0);
});

test("collection motion waits for interaction, visibility and user preferences", async () => {
  const { section, track, timers, motion, document, callbacks, controls } = await collection();
  callbacks.visible([{isIntersecting:true}]);
  section.listeners.pointerenter({pointerType:"mouse"});
  assert.equal(timers.size,0);
  section.listeners.pointerleave();
  section.listeners.touchstart();
  assert.equal(timers.size,0);
  section.listeners.touchend({touches:[]});
  assert.equal([...timers.values()][0].delay,3500);
  controls[2].listeners.click();
  track.listeners.wheel();
  assert.equal(timers.size,0);
  controls[2].listeners.click();
  document.hidden = true;
  document.listeners.visibilitychange();
  assert.equal(timers.size,0);
  document.hidden = false;
  motion.matches = true;
  motion.listeners.change();
  assert.equal(timers.size,0);
  motion.matches = false;
  track.scrollWidth = track.clientWidth;
  callbacks.resize();
  assert.equal(timers.size,0);
});
test("hero advances under a resting pointer and respects focus, explicit pause and reduced motion", async () => {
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
  document.createElement = tag => tag === "button" && !play.type ? Object.assign(play, {type:"button"}) : node();
  let observe, timer, timerDelay;
  vm.runInNewContext(await source("home-scenes.js"), {
    document, matchMedia: () => motion, queueMicrotask,
    setTimeout: (fn, delay) => { timer = fn; timerDelay = delay; return 1; }, clearTimeout: () => { timer = null; },
    IntersectionObserver: class {constructor(fn) { observe = fn; } observe() {} }
  });
  observe([{isIntersecting:true}]);
  assert.equal(typeof timer, "function");
  assert.equal(timerDelay, 7000);
  hero.events.pointerenter?.({ pointerType: "mouse" });
  assert.equal(typeof timer, "function");
  await elements.get("[data-next]").onclick();
  assert.equal(slides[1].inert, false);
  assert.equal(timerDelay, 7000, "manual navigation must begin a fresh autoplay interval");
  assert.equal(typeof timer, "function");
  await timer();
  assert.equal(slides[2].inert, false);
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
  play.onclick();
  assert.equal(timer, null, "reduced motion must not schedule autoplay after an explicit Play action");
  await elements.get("[data-prev]").onclick();
  assert.equal(slides[1].inert,false, "manual navigation remains available under reduced motion");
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
