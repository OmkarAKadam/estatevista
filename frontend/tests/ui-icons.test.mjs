import assert from "node:assert/strict";
import test from "node:test";
import { createIcon } from "../assets/js/ui-icons.js";
import { navigationIcon } from "../assets/js/dashboard/navigation.js";

test("the icon registry distinguishes decorative and labelled SVGs", (t) => {
  const stubDocument = {
    createElementNS(namespaceURI, tagName) {
      const attributes = new Map();
      return {
        namespaceURI,
        tagName,
        attributes,
        children: [],
        setAttribute(key, value) { attributes.set(key, value); },
        append(child) { this.children.push(child); }
      };
    }
  };
  globalThis.document = stubDocument;
  t.after(() => { delete globalThis.document; });

  const decorative = createIcon("check");
  assert.equal(decorative.tagName, "svg");
  assert.equal(decorative.attributes.get("aria-hidden"), "true");
  assert.equal(decorative.attributes.get("stroke"), "currentColor");
  assert.equal(decorative.attributes.get("width"), "24");
  assert.equal(decorative.attributes.get("focusable"), "false");
  assert.equal(decorative.children[0].tagName, "path");

  const meaningful = createIcon("pin", { label: "Property location" });
  assert.equal(meaningful.attributes.get("role"), "img");
  assert.equal(meaningful.attributes.get("aria-label"), "Property location");
  assert.equal(meaningful.attributes.has("aria-hidden"), false);

  const navigation = navigationIcon("properties");
  assert.equal(navigation.attributes.get("width"), "18");
  assert.equal(navigation.attributes.get("stroke-width"), "1.6");
  assert.throws(() => createIcon("constructor"), RangeError);
});
