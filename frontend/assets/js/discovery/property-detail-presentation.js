import { createIcon } from "../ui-icons.js";

const amenities = document.querySelector("#detailAmenities");
const agentIdentity = document.querySelector("#propertyAgentIdentity");
const agentHeading = document.querySelector("#propertyAgentHeading");
const agentHeadingFallback = document.querySelector("#propertyAgentHeadingFallback");
const agentAvatar = document.querySelector("#propertyAgentAvatar");
const contactColumn = document.querySelector(".property-detail__aside");
const facts = document.querySelector("#detailFacts");
const factIcons = { Bedrooms: "bed", Bathrooms: "bath", "Built-up area": "area" };

function decorateFacts() {
  if (!facts) return;
  for (const item of facts.querySelectorAll(".property-facts__item")) {
    const label = item.querySelector("dt");
    const icon = factIcons[label?.textContent];
    if (icon) label.prepend(createIcon(icon, { size: 16 }));
  }
}

function syncStickyContact() {
  if (!contactColumn) return;
  const navHeight = Number.parseFloat(getComputedStyle(document.documentElement).getPropertyValue("--app-nav-height")) || 65;
  const available = window.innerHeight - navHeight - 36;
  contactColumn.classList.toggle("is-sticky-eligible", window.innerWidth >= 992 && contactColumn.getBoundingClientRect().height <= available);
}

function render({ property } = {}) {
  if (!property) return;
  decorateFacts();
  if (amenities) {
    amenities.replaceChildren(...(property.amenities ?? []).map((name) => {
      const item = document.createElement("span");
      item.className = "property-amenity";
      item.append(createIcon("check", { size: 17 }), document.createTextNode(name));
      return item;
    }));
  }
  const agent = property.primaryAgent;
  if (agentHeading && agent) {
    const name = [agent.firstName, agent.lastName].filter(Boolean).join(" ").trim();
    if (name) {
      agentIdentity.hidden = false;
      agentHeadingFallback.hidden = true;
      agentHeading.textContent = name;
      agentHeading.setAttribute("aria-label", "Listing agent: " + name);
      agentAvatar.textContent = [agent.firstName, agent.lastName].filter(Boolean).map((part) => part.trim().charAt(0)).join("").toUpperCase();
    }
  }
  syncStickyContact();
}

window.addEventListener("estatevista:property-workflows", (event) => render(event.detail));
render(window.EVActiveProperty);
if (contactColumn && "ResizeObserver" in window) new ResizeObserver(syncStickyContact).observe(contactColumn);
window.addEventListener("resize", syncStickyContact, { passive: true });
