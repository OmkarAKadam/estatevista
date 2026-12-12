const PLACEHOLDER = "/assets/images/brand/property-placeholder.svg";

export function galleryUrl(value, origin) {
  if (!value) return PLACEHOLDER;
  try {
    const url = new URL(value, origin);
    if (url.username || url.password) return PLACEHOLDER;
    if (url.origin === origin && url.pathname.startsWith("/assets/")) return url.href;
    if (url.protocol === "https:" && url.hostname === "res.cloudinary.com" && !url.port) return url.href;
  } catch {
    // Malformed media uses the local fallback.
  }
  return PLACEHOLDER;
}

export function optimizedImage(value, width) {
  try {
    const url = new URL(value);
    const directUpload = /^(\/[^/]+\/image\/upload\/)(v\d+\/[^/].*)$/;
    if (url.hostname === "res.cloudinary.com" && !url.search && !url.hash && directUpload.test(url.pathname)) {
      url.pathname = url.pathname.replace(directUpload, "$1f_auto,q_auto,w_" + width + "/$2");
      return url.href;
    }
  } catch {
    // Relative fallback assets require no transformation.
  }
  return value;
}

export function nextImage(index, delta, count) {
  return count > 0 ? (index + delta % count + count) % count : 0;
}
