/**
 * EstateVista V3 frontend runtime configuration.
 *
 * Hosted HTTPS pages use their own origin for /api/v1 and WSS /ws.
 * localhost and 127.0.0.1 use the page hostname on port 8080.
 * window.ESTATEVISTA_CONFIG is optional. An omitted or blank apiBaseUrl
 * selects these defaults. An absolute API override also determines the
 * socket origin unless webSocketUrl is supplied separately.
 *
 * Optional public-read resilience settings (bounded here):
 *   publicRequestTimeoutMs: 15000
 *   publicRequestDeadlineMs: 30000
 */

const LOCAL_HOSTNAMES = new Set(["localhost", "127.0.0.1"]);
const LOCAL_API_PORT = "8080";
const API_BASE_PATH = "/api/v1";
const WEBSOCKET_PATH = "/ws";

const DEFAULT_PUBLIC_REQUEST_TIMEOUT_MS = 15000;
const MIN_PUBLIC_REQUEST_TIMEOUT_MS = 1000;
const MAX_PUBLIC_REQUEST_TIMEOUT_MS = 60000;
const DEFAULT_PUBLIC_REQUEST_DEADLINE_MS = 30000;
const MAX_PUBLIC_REQUEST_DEADLINE_MS = 60000;

function runtimeConfig() {
  const config = window.ESTATEVISTA_CONFIG;
  if (config === undefined) return {};
  if (!config || typeof config !== "object" || Array.isArray(config)) {
    throw configurationError("EstateVista runtime configuration must be an object.");
  }
  return config;
}

function trimTrailingSlash(value) {
  return value.replace(/\/+$/, "");
}

function configurationError(message) {
  const error = new Error(message);
  error.name = "EstateVistaConfigurationError";
  return error;
}

function parseEndpoint(value, label) {
  const raw = typeof value === "string" ? value.trim() : "";
  // URL normalizes missing slashes, backslashes and dot segments, and its
  // search/hash getters hide empty delimiters. Reject those inputs up front.
  const authority = raw.match(/^[a-z]+:\/\/([^/]+)/i)?.[1];
  if (!authority || authority.endsWith(":") || authority.includes("@") ||
      /[\\\s?#]/.test(raw) || /\/(?:\.|%2e){1,2}(?:\/|$)/i.test(raw)) {
    throw configurationError(`Invalid EstateVista ${label} URL.`);
  }

  let url;
  try {
    url = new URL(raw);
  } catch {
    throw configurationError(`Invalid EstateVista ${label} URL.`);
  }
  return url;
}

function validateApiBaseUrl(value) {
  const url = parseEndpoint(value, "API");
  if (url.protocol !== "http:" && url.protocol !== "https:") {
    throw configurationError("The configured EstateVista API base URL must use http or https.");
  }
  if (trimTrailingSlash(url.pathname) !== API_BASE_PATH) {
    throw configurationError(
      "The configured EstateVista API base URL must end in /api/v1."
    );
  }
  if (url.protocol === "http:" && !LOCAL_HOSTNAMES.has(url.hostname)) {
    throw configurationError(
      "The configured EstateVista API base URL must use https outside local development."
    );
  }

  return `${url.origin}${API_BASE_PATH}`;
}

/**
 * Keep the local API on the same hostname as the page. Using `localhost` for
 * the page and `127.0.0.1` for the API makes the session cookie cross-site, and
 * a `SameSite=Lax` cookie is then not sent on credentialed fetches.
 */
function localApiBaseUrl() {
  return `http://${window.location.hostname}:${LOCAL_API_PORT}${API_BASE_PATH}`;
}

function boundedInteger(value, fallback, minimum, maximum, label) {
  if (value === undefined || value === null || value === "") {
    return fallback;
  }
  const number = Number(value);
  if (!Number.isFinite(number) || !Number.isInteger(number) || number < minimum || number > maximum) {
    throw configurationError(
      `${label} must be a whole number between ${minimum} and ${maximum} milliseconds.`
    );
  }
  return number;
}

export function getApiBaseUrl() {
  const { apiBaseUrl = "" } = runtimeConfig();
  if (typeof apiBaseUrl !== "string" || apiBaseUrl.trim() !== "") {
    return validateApiBaseUrl(apiBaseUrl);
  }
  if (isLocalDevelopment()) return localApiBaseUrl();
  return validateApiBaseUrl(`${window.location.origin}${API_BASE_PATH}`);
}

/**
 * Bounded public-read request timing. A per-attempt timeout covers fetch and
 * body parsing; the deadline covers all automatic retries for one call.
 */
export function getPublicRequestConfig() {
  const configured = runtimeConfig();
  const timeoutMs = boundedInteger(
    configured.publicRequestTimeoutMs,
    DEFAULT_PUBLIC_REQUEST_TIMEOUT_MS,
    MIN_PUBLIC_REQUEST_TIMEOUT_MS,
    MAX_PUBLIC_REQUEST_TIMEOUT_MS,
    "publicRequestTimeoutMs"
  );
  const deadlineMs = boundedInteger(
    configured.publicRequestDeadlineMs,
    Math.max(DEFAULT_PUBLIC_REQUEST_DEADLINE_MS, timeoutMs),
    timeoutMs,
    MAX_PUBLIC_REQUEST_DEADLINE_MS,
    "publicRequestDeadlineMs"
  );
  return { timeoutMs, deadlineMs };
}

export function getWebSocketUrl() {
  const { webSocketUrl = "" } = runtimeConfig();
  if (typeof webSocketUrl !== "string" || webSocketUrl.trim() !== "") {
    const override = parseEndpoint(webSocketUrl, "WebSocket");
    if (override.protocol !== "wss:" &&
        !(override.protocol === "ws:" && LOCAL_HOSTNAMES.has(override.hostname))) {
      throw configurationError("EstateVista WebSocket URLs require WSS outside local development.");
    }
    return webSocketUrl.trim();
  }

  const url = new URL(getApiBaseUrl());
  url.protocol = url.protocol === "https:" ? "wss:" : "ws:";
  url.pathname = WEBSOCKET_PATH;
  url.search = "";
  url.hash = "";
  return url.toString();
}

export function isLocalDevelopment() {
  return LOCAL_HOSTNAMES.has(window.location.hostname);
}

/** Safe, deployment-oriented message for configuration failures. */
export function describeConfigurationError() {
  return (
    "Property services could not start. Open the site over HTTPS. " +
    "If the problem persists, ask the site administrator to check the API configuration."
  );
}
