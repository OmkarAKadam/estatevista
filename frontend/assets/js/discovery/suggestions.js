import { subscribe, getAuthState } from "../auth/auth-state.js";
import "../public/property-public-api.js";
import { listFavorites } from "../favorites/favorites-service.js";
import { button, el } from "../dashboard/ui.js";
import { detailCard, discardRecent, definitivelyUnavailable, propertyId, recent } from "./local-properties.js";

const api = window.EVPublicPropertyApi;
const recentHost = document.querySelector("[data-recent-properties]");
const suggestionHost = document.querySelector("[data-suggested-properties]");
const homepage = Boolean(suggestionHost?.querySelector("[data-property-track]"));
let revision = 0;

function renderCards(host, items, remove) {
  const grid = host.querySelector("[data-discovery-grid]");
  grid.replaceChildren();
  for (const property of items) {
    const card = window.EVPropertyCard.buildCardFromApiSummary(property);
    if (!card) continue;
    if (remove) {
      const action = button("Remove from recent history", () => {
        discardRecent(property.id);
        void render();
      });
      action.setAttribute("aria-label", "Remove " + property.title + " from recent history");
      action.classList.add("discovery-compare-action");
      card.querySelector(".card-estate__body").append(action);
    }
    grid.append(card);
  }
}

async function loadRecent() {
  const entries = recent.read();
  const properties = [];
  let partial = false;
  for (let i = 0; i < entries.length; i += 3) {
    const batch = entries.slice(i, i + 3);
    const results = await Promise.allSettled(batch.map((entry) => api.getPublishedDetail(entry.id)));
    results.forEach((result, index) => {
      if (result.status === "fulfilled") properties.push(detailCard(result.value));
      else if (definitivelyUnavailable(result.reason)) discardRecent(batch[index].id);
      else partial = true;
    });
  }
  return { properties, partial };
}

const same = (a, b) => Boolean(a && b && a.trim().toLowerCase() === b.trim().toLowerCase());
const close = (a, b) => Number.isFinite(a) && Number.isFinite(b) && a > 0 && b > 0 && Math.abs(a - b) <= 0.25 * a;
function score(source, match) {
  const city = same(source.city, match.city);
  return 30 * city + 25 * same(source.subtype, match.subtype)
    + 25 * (same(source.currencyCode, match.currencyCode) && close(source.price, match.price))
    + 15 * (city && same(source.locality, match.locality))
    + 5 * (same(source.areaUnit, match.areaUnit) && close(source.areaValue, match.areaValue));
}

async function recommend(viewed, favorites) {
  const fav = favorites?.items?.map((item) => item.property).filter((item) =>
    item?.status === "PUBLISHED" && propertyId(item.id)) ?? [];
  // Use at most three distinct signals. A recent view and a favorite can both contribute.
  const distinct = new Map();
  for (const signal of [viewed[0], ...fav, ...viewed.slice(1)]) {
    if (signal && !distinct.has(signal.id)) distinct.set(signal.id, signal);
    if (distinct.size === 3) break;
  }
  const signals = [...distinct.values()];
  const excluded = new Set([...recent.read().map((entry) => entry.id), ...fav.map((item) => item.id)]);
  if (!signals.length) return homepage ? [] : (await api.listPublishedProperties({ size: 6 })).items;
  const matches = await Promise.allSettled(signals.map((signal) => api.getRelatedProperties(signal.id, { size: 6 })));
  const ranked = new Map();
  matches.forEach((result, i) => {
    if (result.status !== "fulfilled") return;
    for (const item of result.value) {
      if (item.status !== "PUBLISHED" || excluded.has(item.id) || signals[i].listingType !== item.listingType) continue;
      const rank = score(signals[i], item);
      if (rank > (ranked.get(item.id)?.rank ?? 0)) ranked.set(item.id, { item, rank });
    }
  });
  const best = [...ranked.values()].sort((a, b) => b.rank - a.rank || a.item.id.localeCompare(b.item.id))
    .slice(0, 6).map(({ item }) => item);
  if (best.length) return best;
  const fallback = await api.listPublishedProperties({ listingType: signals[0].listingType, size: 18 });
  return fallback.items.filter((item) => !excluded.has(item.id)).slice(0, 6);
}

async function render() {
  const current = ++revision;
  recentHost.querySelector("[data-discovery-grid]").replaceChildren();
  recentHost.hidden = recent.read().length === 0;
  recentHost.querySelector("[role=status]").textContent = "Loading recently viewed properties…";
  if (suggestionHost) {
    suggestionHost.querySelector("[data-discovery-grid]").replaceChildren();
    suggestionHost.hidden = homepage;
    suggestionHost.querySelector("[role=status]").textContent = "Loading recommendations…";
  }
  const favorites = suggestionHost && getAuthState().user?.role === "BUYER" ? listFavorites({ size: 4 }).catch(() => null) : null;
  const history = await loadRecent();
  if (current !== revision) return;
  const clear = recentHost.querySelector("[data-clear-recent]");
  clear.hidden = !recent.read().length;
  recentHost.hidden = !history.properties.length && (homepage || !history.partial);
  recentHost.querySelector("[role=status]").textContent = history.partial
    ? "Some properties could not be loaded. Your history was kept." : "";
  renderCards(recentHost, history.properties, true);
  if (!suggestionHost) return;
  const status = suggestionHost.querySelector("[role=status]");
  try {
    const items = await recommend(history.properties, await favorites);
    if (current !== revision) return;
    suggestionHost.hidden = !items.length;
    status.textContent = "";
    renderCards(suggestionHost, items, false);
  } catch {
    if (current !== revision) return;
    status.replaceChildren(el("span", { text: "Recommendations are temporarily unavailable." }), button("Retry", render));
  }
}
recentHost.querySelector("[data-clear-recent]").addEventListener("click", () => { recent.write([]); void render(); });
window.addEventListener("storage", (event) => { if (event.key === recent.key || event.key === null) void render(); });
if (suggestionHost) subscribe(() => { void render(); });
if (!suggestionHost || getAuthState().status !== "unknown") void render();
