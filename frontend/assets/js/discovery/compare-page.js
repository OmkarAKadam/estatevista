import "../public/property-public-api.js";
import { initAuthNavigation } from "../auth/auth-ui.js";
import { comparison, compatible, definitivelyUnavailable, pricePerArea } from "./local-properties.js";
import { el, button, link } from "../dashboard/ui.js";
import { createIcon } from "../ui-icons.js";
import { syncCollection } from "../favorites/favorites-service.js";

const host = document.querySelector("[data-comparison]");
const status = document.querySelector("[data-comparison-status]");
const count = document.querySelector("[data-comparison-count]");
const clear = document.querySelector("[data-clear-comparison]");
const browse = document.querySelector("[data-browse-properties]");
const money = (price, currency) => {
  if (!Number.isFinite(price) || !/^[A-Z]{3}$/.test(currency ?? "")) return "Not provided";
    try { return new Intl.NumberFormat("en-IN", { style: "currency", currency,
      maximumFractionDigits: Number.isInteger(price) ? 0 : 2 }).format(price); }
  catch { return "Not provided"; }
};
const display = value => {
  if (typeof value === "boolean") return value ? "Yes" : "No";
  if (value == null || value === "" || (typeof value === "number" && !Number.isFinite(value))) return "Not provided";
  if (Array.isArray(value)) return value.length ? value.join(", ") : "Not provided";
  return String(value);
};
const location = property => [property.location?.locality, property.location?.city, property.location?.state]
  .filter(value => typeof value === "string" && value.trim()).join(", ");
const label = value => {
  const raw = String(value ?? "").trim().replace(/[_-]+/g, " ");
  if (!raw) return "Not provided";
  const normalized = /^[A-Z0-9 ]+$/.test(raw) ? raw.toLowerCase() : raw;
  return normalized.replace(/\b\w/g, letter => letter.toUpperCase());
};
const amount = (value, unit) => {
  const units = { SQ_FT: "sq ft", SQFT: "sq ft", SQ_M: "sq m", SQM: "sq m", ACRE: "acre" };
  return Number.isFinite(value) && unit ? `${value.toLocaleString("en-IN")} ${units[String(unit).toUpperCase()] ?? label(unit)}` : null;
};
const missing = Symbol("missing");

function attributes(property) {
  const residential = property.residentialDetails ?? {};
  const commercial = property.commercialDetails ?? {};
  const detail = property.category === "COMMERCIAL" ? commercial : residential;
  const rows = [
    { group: "Property", name: "Listing purpose", value: property.listingType === "SALE" ? "For sale" : "For rent" },
    { group: "Property", name: "Property type", value: label(property.subtype) },
    { group: "Property", name: "Built-up area", value: amount(property.areaValue, property.areaUnit) },
    ...(property.category === "RESIDENTIAL" ? [
      { group: "Home details", name: "Bedrooms", value: residential.bedrooms },
      { group: "Home details", name: "Bathrooms", value: residential.bathrooms },
      { group: "Home details", name: "Furnishing", value: label(residential.furnishingStatus) === "Not provided" ? null : label(residential.furnishingStatus) },
      { group: "Home details", name: "Balconies", value: residential.balconies }
    ] : [
      { group: "Commercial details", name: "Washrooms", value: commercial.washrooms },
      { group: "Commercial details", name: "Suitable for", value: commercial.suitableFor },
      { group: "Commercial details", name: "Power backup", value: commercial.powerBackup }
    ]),
    { group: property.category === "COMMERCIAL" ? "Commercial details" : "Home details", name: "Parking spaces", value: detail.parkingSpaces },
    { group: property.category === "COMMERCIAL" ? "Commercial details" : "Home details", name: "Floor", value: detail.floorNumber },
    { group: property.category === "COMMERCIAL" ? "Commercial details" : "Home details", name: "Total floors", value: detail.totalFloors },
    { group: "Pricing", name: "Price per area", value: pricePerArea(property)
      ? `${money(pricePerArea(property).value, pricePerArea(property).currencyCode)} / ${pricePerArea(property).unit}` : null },
    { group: "Features", name: "Amenities", value: property.amenities?.map(item => item?.name)
      .filter(value => typeof value === "string" && value.trim()).sort((a, b) => a.localeCompare(b)) ?? [] }
  ];
  return rows;
}

function renderEmpty() {
  const empty = el("section", { className: "compare-empty", attributes: { "aria-labelledby": "compareEmptyTitle" } }, [
    el("div", { className: "compare-empty__icon", attributes: { "aria-hidden": "true" } }, [createIcon("properties", { size: 26 })]),
    el("p", { className: "public-page-eyebrow", text: "A clearer way to choose" }),
    el("h2", { attributes: { id: "compareEmptyTitle" }, text: "Your shortlist starts here." }),
    el("p", { text: "Save up to three properties with the Compare control, then review their details side by side." }),
    link("Browse properties", "/properties.html", "btn btn-primary")
  ]);
  host.replaceChildren(empty);
}

function propertyHeading(property) {
  const card = window.EVPropertyCard;
  const photo = el("img", { attributes: {
    src: card.resolveImagePath(property.primaryImageUrl),
    alt: property.title ? `Photograph of ${property.title}` : "Property photograph",
    width: 640, height: 480, loading: "lazy", decoding: "async"
  } });
  photo.addEventListener("error", () => { photo.src = card.PLACEHOLDER_IMAGE; photo.alt = "Property photograph unavailable"; }, { once: true });
  const statusLabel = card.statusBadge(property.status)?.label ?? "Published";
  const image = el("figure", { className: "compare-property__photo" }, [photo,
    el("span", { className: "compare-property__status", text: statusLabel })]);
  const title = link(property.title || "View property details", "/property-details.html?id=" + encodeURIComponent(property.id));
  title.className = "compare-property__title";
  const pin = el("p", { className: "compare-property__location" });
  pin.append(createIcon("pin", { size: 16 }), document.createTextNode(location(property) || "Location not provided"));
  const price = el("p", { className: "compare-property__price", text: money(property.price, property.currencyCode) });
  const category = el("span", { className: "compare-property__type", text: label(property.subtype || property.category) });
  const favorite = card.createFavoriteButton(property);
  favorite.classList.add("compare-property__favorite");
  const remove = button("Remove", () => {
    comparison.write(comparison.read().filter(id => id !== property.id));
    void render();
  }, { });
  remove.classList.add("compare-property__remove", "btn", "btn-outline-secondary");
  remove.setAttribute("aria-label", `Remove ${property.title || "this property"} from comparison`);
  return el("th", { className: "compare-property-cell", attributes: { scope: "col" } }, [
    el("article", { className: "compare-property" }, [
      image,
      el("div", { className: "compare-property__content" }, [
        category, title, pin, price,
        el("div", { className: "compare-property__actions" }, [
          link("View details", "/property-details.html?id=" + encodeURIComponent(property.id), "btn btn-primary"),
          favorite, remove
        ])
      ])
    ])
  ]);
}

function renderTable(properties) {
  compareResizeObserver?.disconnect();
  const values = properties.map(attributes);
  const all = values.flat();
  const groups = [];
  for (const row of all) if (!groups.includes(row.group)) groups.push(row.group);
  const table = el("table", { className: `compare-table compare-table--count-${properties.length}` });
  table.append(el("caption", { className: "visually-hidden", text: "Comparison of selected properties" }));
  const colgroup = el("colgroup");
  colgroup.append(el("col", { className: "compare-table__label-column" }));
  properties.forEach(() => colgroup.append(el("col", { className: "compare-table__property-column" })));
  table.append(colgroup);
  table.append(el("thead", {}, [el("tr", {}, [
    el("th", { className: "compare-table__corner", text: "Property", attributes: { scope: "col" } }),
    ...properties.map(propertyHeading)
  ])]));
  const body = el("tbody");
  const uniqueRows = [...new Map(all.map(row => [`${row.group}:${row.name}`, row])).values()];
  for (const group of groups) {
    const rows = uniqueRows.filter(row => row.group === group && row.value != null && !(Array.isArray(row.value) && !row.value.length));
    if (!rows.length) continue;
    const groupLabels = { PROPERTY: "Property overview", "HOME DETAILS": "Residential details", "COMMERCIAL DETAILS": "Commercial details", FEATURES: "Features & amenities" };
    const heading = groupLabels[group.toUpperCase()] || label(group);
    body.append(el("tr", { className: "compare-table__group-row" }, [
      el("th", { text: heading, attributes: { colspan: String(properties.length + 1), scope: "colgroup" } })
    ]));
    for (const row of rows) {
      const cells = values.map(items => items.find(item => item.group === group && item.name === row.name));
      const keys = cells.map(item => item?.value == null ? missing : JSON.stringify(item.value));
      const differs = new Set(keys).size > 1;
      body.append(el("tr", { className: "compare-table__row" }, [
        el("th", { className: "compare-table__attribute", text: row.name, attributes: { scope: "row" } }),
        ...cells.map(item => el("td", { className: differs ? "compare-table__value is-different" : "compare-table__value",
          text: item?.value == null ? "Not provided" : display(item.value) }))
      ]));
    }
  }
  table.append(body);
  const scroll = el("div", { className: "compare-scroll", attributes: {
    tabindex: "0", role: "region", "aria-label": "Side-by-side property comparison"
  } }, [table]);
  const hint = el("p", { className: "compare-scroll-hint", attributes: { id: "compareScrollHint", hidden: "" }, text: "Scroll horizontally to view each property." });
  host.replaceChildren(hint, scroll);
  const updateHint = () => {
    const needed = scroll.scrollWidth > scroll.clientWidth + 1;
    hint.hidden = !needed;
    if (needed) scroll.setAttribute("aria-describedby", hint.id);
    else scroll.removeAttribute("aria-describedby");
  };
  requestAnimationFrame(updateHint);
  window.addEventListener("resize", updateHint, { passive: true });
  compareResizeObserver = new ResizeObserver(updateHint);
  compareResizeObserver.observe(scroll);
}

let revision = 0;
let compareResizeObserver;
async function render() {
  const current = ++revision;
  const ids = comparison.read();
  host.replaceChildren();
  count.replaceChildren(document.createTextNode(`${ids.length} ${ids.length === 1 ? "property" : "properties"} selected `),
    el("span", { text: "· up to 3" }));
  clear.hidden = ids.length === 0;
  browse.hidden = ids.length === 0;
  if (!ids.length) {
    status.textContent = "Choose properties to compare on the listings page.";
    renderEmpty();
    return;
  }
  status.textContent = ids.length === 1
    ? "Add another compatible property from the catalogue to compare side by side."
    : "Compare the published details below. Differences are lightly highlighted.";
  const results = await Promise.allSettled(ids.map(id => window.EVPublicPropertyApi.getPublishedDetail(id)));
  if (current !== revision) return;
  const active = [];
  const retained = [];
  let unavailable = false, incompatible = false, retry = false;
  results.forEach((result, index) => {
    if (result.status === "rejected") {
      if (definitivelyUnavailable(result.reason)) unavailable = true;
      else { retained.push(ids[index]); retry = true; }
      return;
    }
    if (!compatible(result.value, result.value) || active.some(item => !compatible(item, result.value))) {
      incompatible = true;
      return;
    }
    retained.push(ids[index]);
    active.push(result.value);
  });
  comparison.write(retained);
  clear.hidden = retained.length === 0;
  const messages = [unavailable && "Unavailable properties were removed from your shortlist.",
    incompatible && "Properties that no longer match your comparison were removed.",
    retry && "Some properties could not be loaded. Your selection was kept; try again."]
    .filter(Boolean);
  if (messages.length) status.textContent = messages.join(" ");
  count.firstChild.textContent = `${retained.length} ${retained.length === 1 ? "property" : "properties"} selected `;
  browse.hidden = retained.length === 0;
  if (!active.length) {
    if (retry) host.append(button("Retry", render, { primary: true }));
    else renderEmpty();
    return;
  }
  renderTable(active);
  if (retry) host.append(button("Retry", render, { primary: true }));
  void syncCollection(active.map(property => property.id)).catch(() => {});
}

clear.addEventListener("click", () => { comparison.write([]); void render(); });
window.addEventListener("storage", event => { if (event.key === comparison.key || event.key === null) void render(); });
initAuthNavigation();
void render();
