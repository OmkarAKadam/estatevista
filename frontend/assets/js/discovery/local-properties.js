const DAY = 86400000;
export const RECENT_TTL = 30 * DAY;
export const COMPARE_LIMIT = 3;
export const RECENT_LIMIT = 12;
const UUID = /^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/i;

export function propertyId(value) {
  return typeof value === "string" && UUID.test(value) ? value.toLowerCase() : null;
}

export function recentEntries(entries, now = Date.now()) {
  const byId = new Map();
  for (const entry of Array.isArray(entries) ? entries : []) {
    const id = propertyId(entry?.id);
    const viewedAt = entry?.viewedAt;
    if (id && Number.isSafeInteger(viewedAt) && viewedAt <= now && viewedAt > now - RECENT_TTL) {
      byId.set(id, Math.max(viewedAt, byId.get(id) ?? 0));
    }
  }
  return [...byId].map(([id, viewedAt]) => ({ id, viewedAt }))
    .sort((a, b) => b.viewedAt - a.viewedAt).slice(0, RECENT_LIMIT);
}

export function comparisonIds(entries) {
  return [...new Set((Array.isArray(entries) ? entries : []).map(propertyId).filter(Boolean))]
    .slice(0, COMPARE_LIMIT);
}

export function compatible(one, two) {
  return ["RESIDENTIAL", "COMMERCIAL"].includes(one?.category) && one.category === two?.category
    && ["SALE", "RENT"].includes(one.listingType) && one.listingType === two?.listingType;
}

export function createPropertyStore(name, normalize, storage = () => globalThis.localStorage) {
  const key = "estatevista.discovery." + name + ".v1";
  let memory = [];
  let storageAvailable = true;
  function write(entries) {
    memory = normalize(entries);
    if (storageAvailable) {
      try {
        storage().setItem(key, JSON.stringify(memory));
      } catch {
        storageAvailable = false;
      }
    }
    return memory;
  }
  function read() {
    if (storageAvailable) {
      try {
        const stored = storage().getItem(key);
        if (stored === null) {
          memory = [];
        } else {
          const parsed = JSON.parse(stored);
          memory = normalize(parsed);
          if (JSON.stringify(memory) !== stored) write(memory);
        }
      } catch (error) {
        if (error instanceof SyntaxError) write([]);
        else storageAvailable = false;
      }
    }
    return normalize(memory);
  }
  return { key, read, write };
}

export const comparison = createPropertyStore("compare", comparisonIds);
export const recent = createPropertyStore("recent", recentEntries);

export function recordView(id, now = Date.now()) {
  id = propertyId(id);
  if (id) recent.write([{ id, viewedAt: now }, ...recent.read().filter((entry) => entry.id !== id)]);
}

export function discardRecent(id) {
  recent.write(recent.read().filter((entry) => entry.id !== id));
}

export const definitivelyUnavailable = (error) => [404, 410].includes(error?.status);

export function detailCard(property) {
  return { ...property, city: property.location?.city, locality: property.location?.locality,
    bedrooms: property.residentialDetails?.bedrooms, bathrooms: property.residentialDetails?.bathrooms };
}

export function pricePerArea(property) {
  const { price, areaValue, areaUnit, currencyCode } = property;
  const unit = { SQ_FT: "sq ft", SQFT: "sq ft", SQ_M: "sq m", SQM: "sq m" }[areaUnit];
  const value = price / areaValue;
  return unit && currencyCode && Number.isFinite(value) && value > 0 && price > 0 && areaValue > 0
    ? { value, unit, currencyCode } : null;
}
