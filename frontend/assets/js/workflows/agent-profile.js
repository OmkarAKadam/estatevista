import { apiRequest } from "../core/api.js";
import { initAuthNavigation } from "../auth/auth-ui.js";
import { el, pagination, labelKey } from "../dashboard/ui.js";
import { formatIst, uuid, workflowError } from "./common.js";
import { syncCollection } from "../favorites/favorites-service.js";

const id = new URLSearchParams(location.search).get("id");
const status = document.querySelector("[data-agent-status]");
const profile = document.querySelector("[data-agent-profile]");
const listings = document.querySelector("[data-agent-listings]");
const pages = document.querySelector("[data-agent-pagination]");
const retry = document.querySelector("[data-agent-retry]");
let sequence = 0;

function detail(label, value) {
  return value == null || value === "" ? null : el("p", { text: label + " · " + value });
}

async function load(page = 0) {
  const request = ++sequence;
  retry.hidden = true;
  status.textContent = "Loading agent profile…";
  listings.replaceChildren();
  pages.replaceChildren();
  if (!uuid.test(id ?? "")) {
    status.textContent = "Agent profile unavailable.";
    return;
  }
  try {
    const [{ data }, properties] = await Promise.all([
      apiRequest("/agents/" + id),
      apiRequest("/agents/" + id + "/properties?page=" + page)
    ]);
    if (request !== sequence) return;
    const since = formatIst(data.memberSince);
    profile.replaceChildren(el("h1", { text: data.displayName || "Agent profile" }),
      ...(data.photoUrl?.startsWith("https://") ? [
        el("img", { className: "rounded-circle", attributes: { src: data.photoUrl, width: 96, height: 96, alt: "" } })
      ] : []),
      ...[detail("Agency", data.agencyName), detail("Service area", data.serviceArea),
        detail("Specialization", data.specialization && labelKey(data.specialization)),
        detail("Years of experience", data.experienceYears), detail("Member since", since),
        data.biography && el("p", { text: data.biography }),
        data.businessPhone && el("p", {}, [el("a", {
          text: data.businessPhone, attributes: { href: "tel:" + data.businessPhone.replace(/[^+0-9]/g, "") }
        })]),
        data.businessEmail && el("p", {}, [el("a", {
          text: data.businessEmail, attributes: { href: "mailto:" + encodeURIComponent(data.businessEmail) }
        })])].filter(Boolean));
    listings.append(...properties.data.map((item) => window.EVPropertyCard.buildCardFromApiSummary(item)).filter(Boolean));
    void syncCollection(properties.data.map((item) => item.id)).catch(() => {});
    const navigation = pagination(properties.meta, load);
    if (navigation) pages.append(navigation);
    status.textContent = data.publishedPropertyCount
      ? "Published listings · " + data.publishedPropertyCount
      : "This agent has no published listings.";
  } catch (error) {
    if (request !== sequence) return;
    profile.replaceChildren();
    status.textContent = error.status === 404 ? "Agent profile unavailable." : workflowError(error);
    retry.hidden = error.status === 404;
  }
}
initAuthNavigation();
retry.addEventListener("click", () => load());
void load();
