import test from "node:test";
import assert from "node:assert/strict";
import { comparisonIds, compatible, createPropertyStore, pricePerArea, recentEntries, RECENT_TTL } from "../assets/js/discovery/local-properties.js";
import { estimateEmi, inr } from "../assets/js/discovery/emi.js";
import { publicPropertyUrl, shareLinks, shareNative } from "../assets/js/discovery/sharing.js";
import { galleryUrl, optimizedImage, nextImage } from "../assets/js/discovery/gallery-media.js";

const ids = Array.from({ length: 15 }, (_, i) => "00000000-0000-0000-0000-" + String(i + 1).padStart(12, "0"));
const now = Date.UTC(2026, 11, 12);

test("recent history retains newest unique IDs, expires entries and caps results", () => {
  const records = ids.map((id, i) => ({ id, viewedAt: now - 100 - i }));
  records.push({ id: ids[14], viewedAt: now - 1 }, { id: "invalid", viewedAt: now });
  records[0].viewedAt = now - RECENT_TTL;
  assert.deepEqual(recentEntries(records, now).map((entry) => entry.id), [ids[14], ...ids.slice(1, 12)]);
  assert.deepEqual(recentEntries([{ id: ids[0], viewedAt: now + 1 }], now), []);
});

test("comparison canonicalizes UUIDs and enforces listing purpose and category", () => {
  assert.deepEqual(comparisonIds([null, ids[0], ids[0], "bad", ...ids]), ids.slice(0, 3));
  const flat = { listingType: "SALE", category: "RESIDENTIAL", subtype: "Apartment" };
  assert.equal(compatible(flat, { ...flat, subtype: "Villa" }), true);
  assert.equal(compatible(flat, { ...flat, listingType: "RENT" }), false);
  assert.equal(compatible(flat, { ...flat, category: "COMMERCIAL" }), false);
  assert.equal(compatible(flat, null), false);
});

test("local store repairs corrupt JSON, persists selection and handles storage failure", () => {
  let value = "{broken";
  const storage = () => ({ getItem: () => value, setItem: (_, data) => { value = data; } });
  const first = createPropertyStore("compare", comparisonIds, storage);
  assert.deepEqual(first.read(), []);
  first.write(ids);
  assert.deepEqual(createPropertyStore("compare", comparisonIds, storage).read(), ids.slice(0, 3));
  first.write([]);
  assert.equal(value, "[]");

  const blocked = createPropertyStore("compare", comparisonIds, () => { throw Error("blocked"); });
  blocked.write(ids.slice(0, 2));
  assert.deepEqual(blocked.read(), ids.slice(0, 2));
  blocked.write([ids[1]]);
  assert.deepEqual(blocked.read(), [ids[1]]);
});

test("price per area is finite and labelled only for known units", () => {
  const property = { price: 5000000, areaValue: 1000, areaUnit: "SQ_FT", currencyCode: "INR" };
  assert.deepEqual(pricePerArea(property), { unit: "sq ft", value: 5000, currencyCode: "INR" });
  assert.equal(pricePerArea({ ...property, areaValue: 0 }), null);
  assert.equal(pricePerArea({ ...property, areaValue: Number.MIN_VALUE }), null);
  assert.equal(pricePerArea({ ...property, areaUnit: "UNKNOWN" }), null);
});

test("EMI matches the illustrative default and keeps repayment and interest consistent", () => {
  const result = estimateEmi({ price: 5000000, downPayment: 1000000, rate: 8.5, years: 20 });
  assert.equal(result.monthly.toFixed(2), "34712.93");
  assert.equal(result.principal, 4000000);
  assert.equal(result.repayment, result.monthly * 240);
  assert.equal(result.interest, result.repayment - result.principal);
  assert.match(inr.format(5000000), /50,00,000/);
});

test("EMI handles zero-interest and zero-principal, rejects invalid values and bounds", () => {
  const input = { price: 120000, downPayment: 0, rate: 0, years: 1 };
  assert.equal(estimateEmi(input).monthly, 10000);
  assert.equal(estimateEmi({ ...input, pay: 0, downPayment: 120000, rate: 8.5 }).repayment, 0);
  for (const invalid of [{ price: Infinity }, { downPayment: -1 }, { downPayment: 120001 },
    { rate: NaN }, { rate: -1 }, { years: 0 }, { years: 30.1 }, { years: 31 }]) {
    assert.equal(estimateEmi({ ...input, ...invalid }), null);
  }
  assert.equal(Number.isFinite(estimateEmi({ ...input, price: 1e12, rate: 40, years: 30 }).monthly), true);
});

test("sharing uses a canonical ID-only URL, encoded text and native cancellation handling", async () => {
  const url = publicPropertyUrl("https://estatevista.example", ids[0]);
  assert.equal(url, "https://estatevista.example/property-details.html?id=" + ids[0]);
  assert.throws(() => publicPropertyUrl("https://estatevista.example", ids[0] + "&token=secret"));
  const links = shareLinks("Home & garden", url);
  assert.equal(new URL(links.whatsapp).searchParams.get("text"), "Home & garden\n" + url);
  assert.equal(new URL(links.email).searchParams.get("subject"), "Home & garden");
  assert.equal(await shareNative({}, "Title", url), "unsupported");
  assert.equal(await shareNative({ share: async () => { throw new DOMException("Cancelled", "AbortError"); } }, "Title", url), "cancelled");
  assert.equal(await shareNative({ share: async () => { throw Error(); } }, "Title", url), "failed");
});

test("gallery optimizes only unsigned direct uploads and wraps valid indexes", () => {
  const origin = "https://estatevista.example";
  const cloud = "https://res.cloudinary.com/example/image/upload/";
  assert.equal(optimizedImage(cloud + "v123/photo.jpg", 240), cloud + "f_auto,q_auto,w_240/v123/photo.jpg");
  for (const value of [cloud + "s--sig--/v123/photo.jpg", cloud + "w_90/v123/photo.jpg", cloud + "v123/photo.jpg?token=x"]) {
    assert.equal(optimizedImage(value, 240), value);
  }
  assert.equal(galleryUrl("/assets/images/test.svg", origin), origin + "/assets/images/test.svg");
  assert.match(galleryUrl("https://evil.example/image.jpg", origin), /property-placeholder/);
  assert.match(galleryUrl("javascript:invalid", origin), /property-placeholder/);
  assert.equal(nextImage(2, 1, 3), 0);
  assert.equal(nextImage(0, -1, 3), 2);
  assert.equal(nextImage(0, 1, 0), 0);
});
