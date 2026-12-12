import { propertyId } from "./local-properties.js";

export function publicPropertyUrl(origin, id) {
  const normalized = propertyId(id);
  if (!normalized) throw new TypeError("A public property ID is required");
  const url = new URL("/property-details.html", origin);
  url.searchParams.set("id", normalized);
  return url.href;
}

export function shareLinks(title, url) {
  return {
    email: "mailto:?subject=" + encodeURIComponent(title) + "&body=" + encodeURIComponent(url),
    whatsapp: "https://wa.me/?text=" + encodeURIComponent(title + "\n" + url)
  };
}

export async function shareNative(navigator, title, url) {
  if (typeof navigator.share !== "function") return "unsupported";
  try {
    await navigator.share({ title, url });
    return "shared";
  } catch (error) {
    return error?.name === "AbortError" ? "cancelled" : "failed";
  }
}
