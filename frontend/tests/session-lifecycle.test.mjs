import assert from "node:assert/strict";
import test from "node:test";
import { apiRequest } from "../assets/js/core/api.js";
import { getAuthState, setAuthenticated, setAnonymous } from "../assets/js/auth/auth-state.js";
import { isProtectedPage } from "../assets/js/auth/session-lifecycle.js";

const account = (id) => ({ id, email: id + "@example.com", role: "BUYER" });
const waitForObserver = () => new Promise((resolve) => setTimeout(resolve, 10));

test("the session guard covers protected dashboards and favorites only", () => {
  for (const path of ["/dashboard/admin/users.html", "/dashboard/profile.html", "/favorites.html"]) {
    assert.equal(isProtectedPage(path), true);
  }
  for (const path of ["/properties.html", "/activate.html", "/login.html"]) {
    assert.equal(isProtectedPage(path), false);
  }
});

test("a stale 401 cannot clear a replacement account and a resource 403 preserves auth", async () => {
  const previousFetch = globalThis.fetch;
  const previousWindow = globalThis.window;
  globalThis.window = { location: new URL("http://localhost:5500/") };
  try {
    setAuthenticated(account("original"));
    let respond;
    globalThis.fetch = () => new Promise((resolve) => { respond = resolve; });
    const inFlight = apiRequest("/users/me").catch((error) => error.status);
    setAuthenticated(account("replacement"));
    respond(new Response(null, { status: 401 }));
    assert.equal(await inFlight, 401);
    await waitForObserver();
    assert.equal(getAuthState().user.id, "replacement");

    globalThis.fetch = async () => new Response(null, { status: 403 });
    assert.equal(await apiRequest("/users/me").catch((error) => error.status), 403);
    await waitForObserver();
    assert.equal(getAuthState().user.id, "replacement");

    globalThis.fetch = async () => new Response(null, { status: 401 });
    assert.equal(await apiRequest("/users/me").catch((error) => error.status), 401);
    await waitForObserver();
    assert.equal(getAuthState().status, "anonymous");
  } finally {
    globalThis.fetch = previousFetch;
    globalThis.window = previousWindow;
    setAnonymous();
  }
});
