import test, { afterEach } from "node:test";
import assert from "node:assert/strict";
import {
  getApiBaseUrl, getPublicRequestConfig, getWebSocketUrl
} from "../assets/js/core/config.js";

const hosted = "https://showcase-example.onrender.com";
const configError = { name: "EstateVistaConfigurationError" };

function openPage(origin, config) {
  globalThis.window = { location: new URL(origin + "/dashboard/profile.html?tab=1#details") };
  if (config !== undefined) window.ESTATEVISTA_CONFIG = config;
}

afterEach(() => { delete globalThis.window; });

for (const [label, config] of [
  ["no runtime object", undefined],
  ["empty runtime object", {}],
  ["blank API override", { apiBaseUrl: "" }],
  ["whitespace API override", { apiBaseUrl: "  " }]
]) {
  test("hosted HTTPS uses the page origin with " + label, () => {
    openPage(hosted, config);
    assert.equal(getApiBaseUrl(), hosted + "/api/v1");
    assert.equal(getWebSocketUrl(), "wss://showcase-example.onrender.com/ws");
  });
}

test("a custom HTTPS domain retains its port even with timing-only configuration", () => {
  openPage("https://homes.example.org:8443", { publicRequestTimeoutMs: 20000 });
  assert.equal(getApiBaseUrl(), "https://homes.example.org:8443/api/v1");
  assert.equal(getWebSocketUrl(), "wss://homes.example.org:8443/ws");
});

for (const host of ["localhost", "127.0.0.1"]) {
  for (const port of [5500, 8080]) {
    test(host + ":" + port + " keeps the local hostname on port 8080", () => {
      for (const config of [undefined, { apiBaseUrl: "" }]) {
        openPage("http://" + host + ":" + port, config);
        assert.equal(getApiBaseUrl(), "http://" + host + ":8080/api/v1");
        assert.equal(getWebSocketUrl(), "ws://" + host + ":8080/ws");
      }
    });
  }
}

test("explicit API overrides determine the socket origin unless overridden independently", () => {
  openPage(hosted, { apiBaseUrl: " https://api.example.org:9443/api/v1/ " });
  assert.equal(getApiBaseUrl(), "https://api.example.org:9443/api/v1");
  assert.equal(getWebSocketUrl(), "wss://api.example.org:9443/ws");
  window.ESTATEVISTA_CONFIG.webSocketUrl = "wss://events.example.org/live";
  assert.equal(getWebSocketUrl(), "wss://events.example.org/live");

  openPage("http://localhost:5500", {
    apiBaseUrl: "http://localhost:8087/api/v1", webSocketUrl: "ws://localhost:8088/ws"
  });
  assert.equal(getApiBaseUrl(), "http://localhost:8087/api/v1");
  assert.equal(getWebSocketUrl(), "ws://localhost:8088/ws");
});

test("insecure or opaque hosted origins cannot supply a default endpoint", () => {
  for (const page of ["http://homes.example.org", "file://", "ftp://homes.example.org"]) {
    for (const config of [undefined, { apiBaseUrl: "" }]) {
      openPage(page, config);
      assert.throws(getApiBaseUrl, configError);
      assert.throws(getWebSocketUrl, configError);
    }
  }
});

test("invalid explicit API settings never fall back to a working default", () => {
  for (const apiBaseUrl of [
    null, false, 0, {}, [], "bad url", "/api/v1", "https:/example.org/api/v1",
    "https://user:pass@example.org/api/v1", "https://@example.org/api/v1",
    "https://example.org:/api/v1", "https://example.org/api/v1?key=value",
    "https://example.org/api/v1#", "https://example.org/api/v1?", "https://example.org/api/v1#top",
    "https://example.org/api/v2", "https://example.org/other/api/v1",
    "https://example.org/other/../api/v1", "ftp://example.org/api/v1", "http://example.org/api/v1"
  ]) {
    for (const page of [hosted, "http://localhost:5500"]) {
      openPage(page, { apiBaseUrl });
      assert.throws(getApiBaseUrl, configError);
      assert.throws(getWebSocketUrl, configError);
    }
  }
});

test("malformed runtime objects and unsafe socket overrides fail closed", () => {
  for (const config of [false, "bad config", []]) {
    openPage(hosted, config);
    assert.throws(getApiBaseUrl, configError);
  }
  for (const webSocketUrl of [
    false, 0, {}, "ws://example.org/ws", "wss://user@example.org/ws",
    "wss://example.org/ws?token=invalid", "wss://example.org/ws#part", "ftp://example.org/ws"
  ]) {
    openPage(hosted, { webSocketUrl });
    assert.throws(getWebSocketUrl, configError);
  }
});

test("public request timing retains defaults, bounds and the overall deadline", () => {
  openPage(hosted);
  assert.deepEqual(getPublicRequestConfig(), { timeoutMs: 15000, deadlineMs: 30000 });
  openPage(hosted, { publicRequestTimeoutMs: 45000 });
  assert.deepEqual(getPublicRequestConfig(), { timeoutMs: 45000, deadlineMs: 45000 });
  openPage(hosted, { publicRequestTimeoutMs: 1000, publicRequestDeadlineMs: 60000 });
  assert.deepEqual(getPublicRequestConfig(), { timeoutMs: 1000, deadlineMs: 60000 });
  for (const config of [
    { publicRequestTimeoutMs: 999 }, { publicRequestDeadlineMs: 60001 },
    { publicRequestTimeoutMs: 20000, publicRequestDeadlineMs: 19999 }
  ]) {
    openPage(hosted, config);
    assert.throws(getPublicRequestConfig, configError);
  }
});
