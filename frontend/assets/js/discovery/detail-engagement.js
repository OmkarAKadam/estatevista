import { el, field, button, link } from "../dashboard/ui.js";
import { propertyId, recordView } from "./local-properties.js";
import { estimateEmi, inr, MAX_PRICE, MAX_RATE, MAX_YEARS } from "./emi.js";
import { publicPropertyUrl, shareLinks, shareNative } from "./sharing.js";
import { galleryUrl } from "./gallery-media.js";

const calculator = document.querySelector("[data-emi]");
const sharingHost = document.querySelector("[data-share-property]");
const shareDisclosure = document.querySelector("#propertyShare");
let current = null;

shareDisclosure.addEventListener("keydown", (event) => {
  if (event.key === "Escape" && shareDisclosure.open) {
    event.preventDefault();
    shareDisclosure.open = false;
    shareDisclosure.querySelector("summary").focus();
  }
});
document.addEventListener("click", (event) => {
  if (shareDisclosure.open && !shareDisclosure.contains(event.target)) shareDisclosure.open = false;
});

function mountCalculator(property) {
  calculator.replaceChildren();
  calculator.hidden = property.listingType !== "SALE" || property.currencyCode !== "INR"
    || !(property.price > 0 && property.price <= MAX_PRICE);
  if (calculator.hidden) return;
  const numeric = (label, name, value, min, max, step) => field(label, name, {
    type: "number", value, min, max, step, required: ""
  });
  const controls = el("form", { className: "property-emi__inputs" }, [
    numeric("Property price (INR)", "price", property.price, 1, MAX_PRICE, "any"),
    numeric("Down payment (INR)", "amount", property.price / 5, 0, MAX_PRICE, "any"),
    numeric("Down payment (%)", "percent", 20, 0, 100, "any"),
    numeric("Illustrative annual interest rate (%)", "rate", 8.5, 0, MAX_RATE, "any"),
    numeric("Loan tenure (years)", "years", 20, 1, MAX_YEARS, 1)
  ]);
  const results = el("dl", { className: "property-emi__results" });
  const notice = el("p", { attributes: { role: "status" } });
  const labels = { monthly: "Monthly EMI", principal: "Loan principal", interest: "Total interest", repayment: "Total repayment" };
  const chart = el("meter", { attributes: { min: 0, max: 1, "aria-label": "Principal share of total repayment" } });
  let downPaymentSource = "percent";
  function update(event) {
    const { price, amount, percent, rate, years } = controls.elements;
    if (event?.target.name === "amount" || event?.target.name === "percent") downPaymentSource = event.target.name;
    const value = price.valueAsNumber;
    const down = downPaymentSource === "percent" ? value * (percent.valueAsNumber / 100) : amount.valueAsNumber;
    const estimate = estimateEmi({ price: value, downPayment: down, rate: rate.valueAsNumber, years: years.valueAsNumber });
    const correct = downPaymentSource === "percent" ? amount : percent;
    if (Number.isFinite(down) && value > 0) {
      correct.value = String(Number((downPaymentSource === "percent" ? down : down / value * 100).toFixed(4)));
    } else correct.value = "";
    results.replaceChildren();
    chart.hidden = !estimate;
    notice.textContent = estimate ? "" : "Enter valid amounts, a down payment within the price and a tenure from 1 to 30 years.";
    if (!estimate) return;
    for (const [key, label] of Object.entries(labels)) {
      results.append(el("div", {}, [el("dt", { text: label }), el("dd", { text: inr.format(estimate[key]) })]));
    }
    chart.value = estimate.repayment ? estimate.principal / estimate.repayment : 0;
    chart.setAttribute("aria-valuetext", Math.round(chart.value * 100) + "% principal");
  }
  controls.addEventListener("submit", (event) => event.preventDefault());
  controls.addEventListener("input", update);
  calculator.classList.add("property-emi");
  calculator.append(el("p", { className: "ev-eyebrow", text: "Plan the numbers" }),
    el("h2", { text: "Estimate your EMI" }),
    el("p", { className: "property-emi__intro", text: "Explore an illustrative monthly repayment based on the asking price." }),
    el("div", { className: "property-emi__layout" }, [controls, el("div", { className: "property-emi__outcome" }, [results, chart])]),
    notice,
    el("p", { className: "property-emi__disclaimer", text: "Illustrative estimate only. Excludes processing fees, taxes, insurance and other charges." }));
  update();
}

function mountShare(property) {
  const url = publicPropertyUrl(location.origin, property.id);
  const title = property.title;
  const { email, whatsapp } = shareLinks(title, url);
  const status = el("span", { attributes: { role: "status" } });
  const manual = el("input", { attributes: { readonly: "", "aria-label": "Public property link" } });
  manual.value = url;
  manual.hidden = true;
  const copy = button("Copy property link", async () => {
    try {
      await navigator.clipboard.writeText(url);
      status.textContent = "Link copied.";
      manual.hidden = true;
    } catch {
      manual.hidden = false;
      manual.focus();
      manual.select();
      status.textContent = "Copy the selected link.";
    }
  });
  const native = typeof navigator.share === "function" ? button("Share property", async () => {
    const result = await shareNative(navigator, title, url);
    status.textContent = result === "failed" ? "Sharing failed. Try copying the link." : "";
  }) : null;
  sharingHost.replaceChildren(...[native, copy,
    el("a", { text: "Share via WhatsApp", attributes: { href: whatsapp, target: "_blank", rel: "noopener noreferrer" } }),
    link("Share via email", email), manual, status].filter(Boolean));
  sharingHost.hidden = false;
  shareDisclosure.hidden = false;
  metadata(property, url);
}

function metadata(property, url) {
  function write(key, value) {
    const meta = el("meta", { attributes: { property: key, content: value, "data-property-preview": "" } });
    document.head.append(meta);
  }
  write("og:title", property.title);
  write("og:description", (property.description || "View this property on EstateVista.").slice(0, 180));
  write("og:url", url);
  const photo = window.EVPropertyCard.resolveImagePath(property.images[0]?.url);
  const image = galleryUrl(photo, location.origin);
  write("og:image", new URL(image, location.origin).href);
  document.head.append(el("link", { attributes: { rel: "canonical", href: url, "data-property-preview": "" } }));
}

function show({ property } = {}) {
  if (property === current) return;
  current = property;
  document.querySelectorAll("[data-property-preview]").forEach((node) => node.remove());
  calculator.hidden = true;
  sharingHost.hidden = true;
  shareDisclosure.hidden = true;
  shareDisclosure.open = false;
  if (property?.status !== "published" || !propertyId(property.id)) return;
  recordView(property.id);
  mountCalculator(property);
  mountShare(property);
}
window.addEventListener("estatevista:property-workflows", (event) => show(event.detail));
show(window.EVActiveProperty);
