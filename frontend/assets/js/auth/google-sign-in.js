import { apiRequest } from "../core/api.js";
import { showAlert } from "./auth-ui.js";

const GOOGLE_STATUS = "/auth/oauth/google/status";
const CALLBACK_ERRORS = {
  failed: "Google sign-in could not be completed. Please try again.",
  conflict: "This Google account could not be used. Sign in with your existing method or contact support.",
  not_allowed: "Google sign-in is not available for this account."
};

export function showGoogleFailure(alert, params) {
  const code = params.get("oauthError");
  if (code === null) return;
  showAlert(alert, Object.hasOwn(CALLBACK_ERRORS, code) ? CALLBACK_ERRORS[code] : CALLBACK_ERRORS.failed, "error");
  params.delete("oauthError");
  const query = params.toString();
  window.history.replaceState(null, "", `${window.location.pathname}${query ? `?${query}` : ""}${window.location.hash}`);
}

export async function showGoogleSignIn(section) {
  if (!section) return;
  try {
    const status = await apiRequest(GOOGLE_STATUS);
    section.hidden = status?.enabled !== true;
  } catch {
    section.hidden = true;
  }
}
