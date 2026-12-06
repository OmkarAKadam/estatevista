import assert from "node:assert/strict";
import test from "node:test";
import { renderItems } from "../assets/js/inquiries/inquiry-view.js";

class TestNode {
  constructor(tagName, text = "") {
    this.tagName = tagName;
    this.textContent = text;
    this.children = [];
    this.dataset = {};
  }

  append(...children) {
    this.children.push(...children.map((child) =>
      child instanceof TestNode ? child : new TestNode("#text", String(child))
    ));
  }

  addEventListener() {}
}

test("inquiry rows contain only the cells for their role and omit missing subjects", (t) => {
  globalThis.Node = TestNode;
  globalThis.document = { createElement: (tagName) => new TestNode(tagName) };
  t.after(() => {
    delete globalThis.Node;
    delete globalThis.document;
  });

  const populated = {
    id: "first", propertyTitle: "Lakeview Apartment", subject: "Viewing times",
    buyerName: "Aarav Mehta", assignedAgentName: "Rohan Shah",
    status: "NEW", createdAt: "2026-12-05T10:00:00Z"
  };
  const nullable = { id: "second", propertyTitle: "Garden Villa", subject: null, createdAt: null };

  for (const [scope, columnCount] of [["buyer", 4], ["agent", 5], ["admin", 6]]) {
    const { rows, cards } = renderItems([populated, nullable], { scope });
    for (const row of rows) {
      assert.deepEqual(row.children.map((child) => child.tagName), Array(columnCount).fill("td"), scope);
      assert.equal(row.children.at(-1).children[0].textContent, "View inquiry");
    }
    assert.equal(rows[0].children[0].children[1].textContent, populated.subject);
    assert.equal(rows[1].children[0].children.length, 1);
    assert.equal(cards[1].children.filter((child) => child.tagName === "p").length, columnCount - 3);
    assert.equal(rows[1].children.at(-2).textContent, "—");
    if (scope === "admin") assert.equal(rows[1].children[2].textContent, "Unassigned");
  }
});
