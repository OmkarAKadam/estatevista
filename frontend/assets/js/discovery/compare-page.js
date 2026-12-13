import "../public/property-public-api.js";
import { initAuthNavigation } from "../auth/auth-ui.js";
import { comparison, compatible, definitivelyUnavailable, pricePerArea } from "./local-properties.js";
import { el, button, link } from "../dashboard/ui.js";
import { syncCollection } from "../favorites/favorites-service.js";

const host = document.querySelector("[data-comparison]");
const status = document.querySelector("[data-comparison-status]");
const clear = document.querySelector("[data-clear-comparison]");
const money = (price, currency) => {
  if (!Number.isFinite(price) || !/^[A-Z]{3}$/.test(currency ?? "")) return "N/A";
  return new Intl.NumberFormat("en-IN", { style: "currency", currency, maximumFractionDigits: 2 }).format(price);
};
const display = (value) => typeof value === "boolean" ? (value ? "Yes" : "No")
  : value == null || value === "" || (typeof value === "number" && !Number.isFinite(value)) ? "N/A" : String(value);
const dimensions = (property) => {
  const residential = property.residentialDetails ?? {};
  const commercial = property.commercialDetails ?? {};
  const details = property.category === "COMMERCIAL" ? commercial : residential;
  const area = pricePerArea(property);
  return {
    Price: money(property.price, property.currencyCode),
    "Listing purpose": property.listingType === "SALE" ? "For sale" : "For rent",
    "Property type": property.subtype,
    Location: [property.location?.locality, property.location?.city, property.location?.state].filter(Boolean).join(", "),
    Area: property.areaValue > 0 && property.areaUnit ? property.areaValue + " " + property.areaUnit : null,
    Bedrooms: residential.bedrooms, Bathrooms: residential.bathrooms, Furnishing: residential.furnishingStatus,
    Parking: details.parkingSpaces, Floor: details.floorNumber, "Total floors": details.totalFloors,
    Washrooms: commercial.washrooms, "Power backup": commercial.powerBackup, "Suitable for": commercial.suitableFor,
    Amenities: property.amenities?.map((amenity) => amenity.name).filter(Boolean).join(", "),
    "Price per area": area ? money(area.value, area.currencyCode) + " / " + area.unit : null
  };
};
let revision = 0;

async function render() {
  const current = ++revision;
  const ids = comparison.read();
  host.replaceChildren();
  clear.hidden = ids.length === 0;
  status.textContent = ids.length ? "Loading current property information…" : "Choose properties to compare on the listings page.";
  if (!ids.length) return;
  const results = await Promise.allSettled(ids.map((id) => window.EVPublicPropertyApi.getPublishedDetail(id)));
  if (current !== revision) return;
  const active = [];
  const retained = [];
  let unavailable = false;
  let incompatible = false;
  let retry = false;
  results.forEach((result, index) => {
    if (result.status === "rejected") {
      if (definitivelyUnavailable(result.reason)) unavailable = true;
      else {
        retained.push(ids[index]);
        retry = true;
      }
      return;
    }
    if (!compatible(result.value, result.value) || active.some((item) => !compatible(item, result.value))) {
      incompatible = true;
      return;
    }
    retained.push(ids[index]);
    active.push(result.value);
  });
  comparison.write(retained);
  clear.hidden = retained.length === 0;
  status.textContent = [unavailable && "Unavailable properties were removed.",
    incompatible && "Properties that no longer match the comparison were removed.",
    retry && "Some properties could not be loaded. Your selections were kept.",
    !active.length && !retained.length && "Choose properties on the listings page."].filter(Boolean).join(" ");
  if (retry) host.append(button("Retry", render));
  if (!active.length) return;
  const table = el("table", { className: "table discovery-comparison" });
  const card = window.EVPropertyCard;
  const columns = active.map((property) => {
    const image = el("img", { attributes: { src: card.resolveImagePath(property.primaryImageUrl),
      alt: "", width: 240, height: 180, loading: "lazy" } });
    image.addEventListener("error", () => { image.src = card.PLACEHOLDER_IMAGE; }, { once: true });
    const favorite = card.createFavoriteButton(property);
    favorite.classList.add("ev-favorite--inline");
    return el("th", { attributes: { scope: "col" } }, [image,
      link(property.title || "View property", "/property-details.html?id=" + encodeURIComponent(property.id)),
      favorite,
      button("Remove", () => {
        comparison.write(comparison.read().filter((id) => id !== property.id));
        void render();
      })
    ]);
  });
  table.append(el("thead", {}, [el("tr", {}, [el("th", { text: "Property", attributes: { scope: "col" } }), ...columns])]));
  void syncCollection(active.map((property) => property.id)).catch(() => {});
  const values = active.map(dimensions);
  const rows = Object.keys(values[0]).filter((label) => values.some((row) => row[label] != null))
    .map((label) => el("tr", {}, [
      el("th", { text: label, attributes: { scope: "row" } }),
      ...values.map((row) => el("td", { text: display(row[label]) }))
    ]));
  table.append(el("tbody", {}, rows));
  host.append(el("div", { className: "discovery-scroll", attributes: {
    tabindex: "0", role: "region", "aria-label": "Property comparison table"
  } }, [table]));
}
clear.addEventListener("click", () => { comparison.write([]); void render(); });
window.addEventListener("storage", (event) => { if (event.key === comparison.key || event.key === null) void render(); });
initAuthNavigation();
void render();
