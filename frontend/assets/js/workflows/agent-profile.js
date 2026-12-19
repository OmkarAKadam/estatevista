import { apiRequest } from "../core/api.js";
import { initAuthNavigation } from "../auth/auth-ui.js";
import { el, pagination, labelKey } from "../dashboard/ui.js";
import { createIcon } from "../ui-icons.js";
import { formatIst, uuid, workflowError } from "./common.js";
import { syncCollection } from "../favorites/favorites-service.js";

const id = new URLSearchParams(location.search).get("id");
const status = document.querySelector("[data-agent-status]");
const profile = document.querySelector("[data-agent-profile]");
const listings = document.querySelector("[data-agent-listings]");
const pages = document.querySelector("[data-agent-pagination]");
const retry = document.querySelector("[data-agent-retry]");
const listingCount = document.querySelector("[data-agent-listing-count]");
const emptyListings = document.querySelector("[data-agent-empty]");
let sequence = 0;

function initials(name) {
  return String(name ?? "").trim().split(/\s+/).filter(Boolean).slice(0, 2).map(part => part[0].toLocaleUpperCase()).join("") || "EV";
}

function info(label, value, icon) {
  if (value == null || value === "") return null;
  const row = el("div", { className: "agent-profile__detail" });
  const term = el("dt", { className: "agent-profile__detail-label" });
  if (icon) term.append(el("span", { className: "agent-profile__detail-icon", attributes: { "aria-hidden": "true" } }, [createIcon(icon, { size: 17 })]));
  term.append(label);
  row.append(term, el("dd", { className: "agent-profile__detail-value", text: String(value) }));
  return row;
}

function contact(label, value, href, icon) {
  if (typeof value !== "string" || !value.trim()) return null;
  const action = el("a", { className: "agent-profile__contact", attributes: { href } }, [createIcon(icon, { size: 18 }),
    el("span", {}, [el("small", { text: label }), el("strong", { text: value })])]);
  return action;
}

function renderProfile(data) {
  const name = typeof data.displayName === "string" && data.displayName.trim() ? data.displayName.trim() : "Agent profile";
  const portrait = el("div", { className: "agent-profile__portrait" });
  const monogram = el("span", { className: "agent-profile__monogram", text: initials(name), attributes: { "aria-hidden": "true" } });
  portrait.append(monogram);
  if (typeof data.photoUrl === "string" && data.photoUrl.startsWith("https://")) {
    const image = el("img", { attributes: { src: data.photoUrl, width: 560, height: 700, alt: `Portrait of ${name}`, loading: "eager", decoding: "async" } });
    image.addEventListener("error", () => { image.remove(); portrait.classList.add("has-fallback"); }, { once: true });
    portrait.append(image);
  } else portrait.classList.add("has-fallback");

  const designation = data.specialization ? labelKey(data.specialization) : null;
  const facts = [
    info("Agency", data.agencyName, "properties"),
    info("Service area", data.serviceArea, "pin"),
    info("Specialization", designation, "overview"),
    info("Years in real estate", Number.isFinite(data.experienceYears) ? data.experienceYears : null, "professional"),
    info("EstateVista member since", formatIst(data.memberSince), "profile")
  ].filter(Boolean);
  const bio = typeof data.biography === "string" && data.biography.trim()
    ? el("p", { className: "agent-profile__biography", text: data.biography.trim() }) : null;
  const contacts = [
    contact("Call the agent", data.businessPhone, "tel:" + String(data.businessPhone ?? "").replace(/[^+0-9]/g, ""), "conversations"),
    contact("Email the agent", data.businessEmail, "mailto:" + encodeURIComponent(data.businessEmail ?? ""), "inquiries")
  ].filter(Boolean);
  const content = el("div", { className: "agent-profile__content" }, [
    el("p", { className: "public-page-eyebrow", text: "Your local property professional" }),
    el("h1", { text: name }),
    designation ? el("p", { className: "agent-profile__role", text: designation }) : null,
    bio,
    facts.length ? el("dl", { className: "agent-profile__facts" }, facts) : null,
    contacts.length ? el("div", { className: "agent-profile__contacts", attributes: { "aria-label": "Public contact methods" } }, contacts) : null
  ].filter(Boolean));
  profile.replaceChildren(el("article", { className: "agent-profile" }, [portrait, content]));
}

async function load(page = 0) {
  const request = ++sequence;
  retry.hidden = true;
  status.textContent = "Loading agent profile…";
  listings.setAttribute("aria-busy", "true");
  pages.replaceChildren();
  listingCount.textContent = "";
  emptyListings.hidden = true;
  if (!uuid.test(id ?? "")) {
    status.textContent = "This agent profile is unavailable.";
    profile.replaceChildren();
    listings.replaceChildren();
    listings.setAttribute("aria-busy", "false");
    return;
  }
  try {
    const [{ data }, properties] = await Promise.all([
      apiRequest("/agents/" + id),
      apiRequest("/agents/" + id + "/properties?page=" + page)
    ]);
    if (request !== sequence) return;
    renderProfile(data);
    const cards = properties.data.map(item => window.EVPropertyCard.buildCardFromApiSummary(item)).filter(Boolean);
    listings.replaceChildren(...cards);
    listings.setAttribute("aria-busy", "false");
    emptyListings.hidden = cards.length > 0 || Number(data.publishedPropertyCount) > 0;
    if (Number.isFinite(data.publishedPropertyCount) && data.publishedPropertyCount > 0) {
      listingCount.textContent = `${data.publishedPropertyCount} published ${data.publishedPropertyCount === 1 ? "property" : "properties"}`;
      status.textContent = "Public agent profile loaded.";
    } else {
      status.textContent = "Public agent profile";
      emptyListings.hidden = false;
    }
    void syncCollection(properties.data.map(item => item.id)).catch(() => {});
    const navigation = pagination(properties.meta, load);
    if (navigation) pages.append(navigation);
  } catch (error) {
    if (request !== sequence) return;
    profile.replaceChildren();
    listings.replaceChildren();
    listings.setAttribute("aria-busy", "false");
    status.textContent = error.status === 404 ? "This agent profile is unavailable." : workflowError(error);
    retry.hidden = error.status === 404;
    emptyListings.hidden = true;
  }
}

initAuthNavigation();
retry.addEventListener("click", () => load());
void load();
