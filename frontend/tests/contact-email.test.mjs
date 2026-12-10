import assert from "node:assert/strict";
import test from "node:test";
import { clearCsrfToken } from "../assets/js/core/api.js";

test("Contact posts one CSRF-protected request and keeps the message when acceptance is uncertain", async (t) => {
  const elements = Object.fromEntries([
    "contactName", "contactNameError", "contactEmail", "contactEmailError", "contactSubject",
    "contactSubjectError", "contactMessage", "contactMessageError", "contactSubmit", "formStatus", "formAlert"
  ].map((key) => [key, {
    value: "", hidden: false, textContent: "", disabled: false,
    setAttribute() {}, removeAttribute() {}, addEventListener() {}, focus() {}
  }]));
  elements.contactName.value = "Fixture Buyer";
  elements.contactEmail.value = "buyer@example.test";
  elements.contactSubject.value = "general";
  elements.contactMessage.value = "A sufficiently long buyer message for verification.";
  let onSubmit;
  let resets = 0;
  elements.contactForm = {
    addEventListener(_event, handler) { onSubmit = handler; },
    reset() { resets++; elements.contactMessage.value = ""; }
  };
  const previous = { window: globalThis.window, document: globalThis.document, fetch: globalThis.fetch };
  globalThis.window = { location: new URL("http://localhost:8080/contact.html") };
  globalThis.document = { getElementById: (id) => elements[id] };
  let requests = 0;
  let resolveResponse;
  let accepted = false;
  const headers = { "Content-Type": "application/json" };
  globalThis.fetch = async (url, options) => {
    if (new URL(url).pathname === "/api/v1/auth/csrf") {
      return new Response("{}", { headers: { ...headers, "X-CSRF-TOKEN": "csrf-fixture" } });
    }
    assert.equal(new URL(url).pathname, "/api/v1/contact");
    assert.equal(options.headers.get("X-CSRF-TOKEN"), "csrf-fixture");
    assert.deepEqual(JSON.parse(options.body), {
      name: "Fixture Buyer", email: "buyer@example.test", subject: "general",
      message: "A sufficiently long buyer message for verification."
    });
    requests++;
    if (accepted) return new Response("{}", { status: 202, headers });
    return new Promise((resolve) => { resolveResponse = resolve; });
  };
  clearCsrfToken();
  t.after(() => { Object.assign(globalThis, previous); clearCsrfToken(); });
  await import("../assets/js/contact.js");
  const event = { preventDefault() {} };
  const pending = onSubmit(event);
  await onSubmit(event);
  await new Promise((resolve) => setImmediate(resolve));
  assert.equal(requests, 1);
  resolveResponse(new Response("{}", { status: 503, headers }));
  await pending;
  assert.equal(resets, 0);
  assert.match(elements.formAlert.textContent, /could not be confirmed/);
  accepted = true;
  await onSubmit(event);
  assert.equal(requests, 2);
  assert.equal(resets, 1);
  assert.match(elements.formStatus.textContent, /accepted for delivery/);
});
