import assert from "node:assert/strict";
import test from "node:test";
import { showGoogleFailure, showGoogleSignIn } from "../assets/js/auth/google-sign-in.js";
import { initGoogleLink } from "../assets/js/dashboard/profile-page.js";
import { clearCsrfToken } from "../assets/js/core/api.js";

function json(value, status = 200, headers = {}) {
  return new Response(JSON.stringify(value), { status, headers: { "Content-Type": "application/json", ...headers } });
}

function replaceGlobals(t, overrides) {
  for (const [name, value] of Object.entries(overrides)) {
    const prior = globalThis[name];
    globalThis[name] = value;
    t.after(() => { globalThis[name] = prior; });
  }
}

test("Google entry points are revealed only when the server enables them", async (t) => {
  const location = new URL("http://localhost:8080/register.html");
  let mode = "enabled";
  replaceGlobals(t, {
    window: { location },
    fetch: async (url, request) => {
      assert.equal(new URL(url).pathname, "/api/v1/auth/oauth/google/status");
      assert.equal(request.credentials, "include");
      if (mode === "offline") throw new TypeError("offline");
      return json({ enabled: mode === "enabled" });
    }
  });
  const control = { hidden: true };
  await showGoogleSignIn(control);
  assert.equal(control.hidden, false);
  mode = "disabled";
  await showGoogleSignIn(control);
  assert.equal(control.hidden, true);
  mode = "offline";
  await showGoogleSignIn(control);
  assert.equal(control.hidden, true);
});

test("Google callback errors render fixed text and leave the rest of the URL intact", (t) => {
  const location = new URL("http://localhost:8080/login.html?oauthError=constructor&next=%2Findex.html#section");
  let replacement;
  replaceGlobals(t, {
    window: { location, history: { replaceState: (_state, _title, url) => { replacement = url; } } }
  });
  const alert = { hidden: true, classList: { add() {}, remove() {} }, setAttribute() {} };
  showGoogleFailure(alert, new URLSearchParams(location.search));
  assert.equal(alert.hidden, false);
  assert.match(alert.textContent, /could not be completed/);
  assert.equal(replacement, "/login.html?next=%2Findex.html#section");
});

test("linking sends CSRF and current password, allows retry and only follows the local start URL", async (t) => {
  const controller = new AbortController();
  const location = new URL("http://localhost:8080/dashboard/profile.html");
  const button = { disabled: false };
  const password = { value: "" };
  const message = { textContent: "" };
  const section = { hidden: true };
  const form = {
    hidden: true,
    querySelector: () => button,
    addEventListener: (_event, listener) => { form.submit = () => listener({ preventDefault() {} }); }
  };
  const elements = {
    googleLinkSection: section,
    googleLinkStatus: {},
    googleLinkForm: form,
    googleLinkMessage: message,
    googleLinkPassword: password
  };
  const destinations = [];
  let attempts = 0;
  replaceGlobals(t, {
    window: { location: Object.assign(location, { assign: (path) => destinations.push(path) }) },
    document: { getElementById: (id) => elements[id] },
    fetch: async (url, request) => {
      switch (new URL(url).pathname) {
        case "/api/v1/auth/oauth/google/status":
          return json({ enabled: true, linked: false, linkEligible: true });
        case "/api/v1/auth/csrf":
          return json({}, 200, { "X-CSRF-TOKEN": "fixture-csrf" });
        case "/api/v1/auth/oauth/google/link/start":
          assert.equal(request.method, "POST");
          assert.equal(request.headers.get("X-CSRF-TOKEN"), "fixture-csrf");
          assert.deepEqual(JSON.parse(request.body), { currentPassword: password.value });
          attempts += 1;
          if (attempts === 1) return json({ error: { code: "UNPROCESSABLE_ENTITY" } }, 422);
          return json({ redirectUrl: attempts === 2 ? "//example.test" : "/oauth2/authorization/google?link" });
        default:
          assert.fail("Unexpected request");
      }
    }
  });
  clearCsrfToken();
  t.after(clearCsrfToken);
  await initGoogleLink({ active: () => !controller.signal.aborted, signal: controller.signal, fail: assert.fail });
  assert.equal(section.hidden, false);
  assert.equal(form.hidden, false);
  password.value = "current-password";
  await form.submit();
  assert.match(message.textContent, /confirm/i);
  assert.equal(password.value, "");
  assert.equal(button.disabled, false);
  password.value = "current-password";
  await form.submit();
  assert.deepEqual(destinations, []);
  password.value = "current-password";
  await form.submit();
  assert.deepEqual(destinations, ["/oauth2/authorization/google?link"]);
  controller.abort();
  assert.equal(section.hidden, true);
});
