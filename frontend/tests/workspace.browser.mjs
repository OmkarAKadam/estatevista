import assert from "node:assert/strict";
import { mkdir } from "node:fs/promises";
import { join } from "node:path";
import { pathToFileURL } from "node:url";

// Use only isolated test accounts. This scenario creates a conversation and
// sends a message, reads notifications and exercises temporary property edits.
const env = process.env;
const base = new URL(env.EV_QA_URL ?? "http://localhost:8080");
assert.ok(["localhost", "127.0.0.1"].includes(base.hostname), "Use a local isolated application.");
assert.equal(env.EV_QA_ALLOW_WRITES, "1", "Explicitly enable writes against an isolated test database.");
const { chromium } = env.EV_QA_PLAYWRIGHT
  ? await import(pathToFileURL(env.EV_QA_PLAYWRIGHT).href)
  : await import("playwright");
const screenshots = env.EV_QA_SCREENSHOTS;
if (screenshots) await mkdir(screenshots, { recursive: true });
const property = env.EV_QA_PROPERTY;
assert.ok(property, "Set EV_QA_PROPERTY to a published, assigned test property ID.");
const propertyTitle = env.EV_QA_PROPERTY_TITLE || "The Courtyard House";
const widths = [320, 375, 390, 480, 576, 768, 1024, 1280, 1440, 1920];
const roles = ["buyer", "agent", "admin"];
const browser = await chromium.launch({
  headless: true,
  ...(env.EV_QA_CHROMIUM ? { executablePath: env.EV_QA_CHROMIUM } : {})
});
const contexts = {};
const issues = [];
const expectedRequestFailures = new Set();
const inquiryMessage = "Is a Saturday viewing available? " + Date.now();

async function visit(page, path) {
  const response = await page.goto(new URL(path, base).href);
  assert.equal(response.status(), 200, path);
}

async function login(role) {
  const email = env["EV_QA_" + role.toUpperCase() + "_EMAIL"];
  const password = env["EV_QA_" + role.toUpperCase() + "_PASSWORD"];
  assert.ok(email && password, "Supply authorized isolated " + role + " credentials.");
  const context = await browser.newContext({ viewport: { width: 1440, height: 960 } });
  const page = await context.newPage();
  contexts[role] = page;
  page.on("pageerror", (error) => issues.push(role + " script error: " + error.message));
  page.on("console", (entry) => {
    if (entry.type() === "error" &&
        /violates the following Content Security Policy/i.test(entry.text())) {
      issues.push(role + " " + new URL(page.url()).pathname + " " + entry.text());
    }
  });
  page.on("response", (response) => {
    const url = new URL(response.url());
    if (url.origin !== base.origin || response.status() < 400) return;
    if (url.pathname === "/api/v1/auth/me" && response.status() === 401) return;
    if (expectedRequestFailures.has(response.status() + " " + url.pathname)) return;
    issues.push(role + " " + response.status() + " " + url.pathname);
  });
  page.on("requestfailed", (request) => {
    const url = new URL(request.url());
    const failure = request.failure()?.errorText;
    if (url.origin === base.origin && !/ERR_ABORTED|ERR_FAILED/.test(failure ?? "")) {
      issues.push(role + " " + failure + " " + url.pathname);
    }
  });
  await visit(page, "/login.html");
  await page.locator("#loginEmail").fill(email);
  await page.locator("#loginPassword").fill(password);
  await page.locator("#loginForm button[type=submit]").click();
  await page.waitForURL("**/dashboard/" + role + "/index.html");
  return page;
}

async function sidebar(page, path) {
  const nav = page.getByRole("navigation", { name: "Workspace", exact: true });
  await nav.getByRole("link").first().waitFor({ state: "attached" });
  const active = page.locator("[data-dash-sidebar] [aria-current=page], [data-site-header] .site-nav__list [aria-current=page], [data-site-header] .site-auth [aria-current=page]");
  await active.first().waitFor({ state: "attached" });
  assert.ok(await active.count() >= 1, path);
  return active;
}

function isStandalone(path) {
  return /\/(?:conversations?|profile|notifications)\.html(?:\?|$)/.test(path);
}

async function assertNavigation(page, path) {
  if (!isStandalone(path)) {
    await sidebar(page, path);
    return;
  }
  const primary = page.getByRole("navigation", { name: "Primary", exact: true });
  const active = primary.locator("[aria-current=page]");
  await active.waitFor();
  assert.equal(await page.locator("[data-dash-sidebar]").count(), 0, path);
  await page.setViewportSize({ width: 390, height: 844 });
  const toggle = primary.getByRole("button", { name: "Open navigation menu" });
  await toggle.click();
  await active.waitFor();
  assert.ok(await page.locator("[data-mobile-workspace]").isHidden(), path);
  await page.keyboard.press("Escape");
  await page.setViewportSize({ width: 1440, height: 960 });
}

async function inspectSessionLayout(page) {
  const session = "**/api/v1/auth/me";
  let releaseSession;
  const pending = new Promise((resolve) => { releaseSession = resolve; });
  await page.route(session, async (request) => {
    await pending;
    await request.continue();
  });
  try {
    await visit(page, "/dashboard/agent/index.html");
    const header = page.locator("[data-site-header]");
    const home = header.getByRole("link", { name: "Home", exact: true });
    const main = page.locator(".mgmt-main");
    await home.waitFor();
    const initial = [await home.boundingBox(), await main.boundingBox(), await header.boundingBox()];
    releaseSession();
    await page.locator(".workspace-kpis").waitFor();
    const ready = [await home.boundingBox(), await main.boundingBox(), await header.boundingBox()];
    assert.deepEqual(ready.map(({ x }) => Math.round(x)), initial.map(({ x }) => Math.round(x)));
    assert.equal(Math.round(ready[2].height), Math.round(initial[2].height));
  } finally {
    releaseSession();
    await page.unroute(session);
  }
}

async function inspect(page, role, path, ready) {
  await page.setViewportSize({ width: 1440, height: 960 });
  await visit(page, path);
  await page.locator(ready).first().waitFor();
  await assertNavigation(page, path);
  await page.reload();
  await page.locator(ready).first().waitFor();
  await assertNavigation(page, path);
  await page.evaluate(() => document.fonts.ready);
  for (const width of widths) {
    await page.setViewportSize({ width, height: 960 });
    assert.equal(await page.locator("[data-dash-sidebar]:visible").count(),
      !isStandalone(path) && width >= 992 ? 1 : 0, role + " " + path + " sidebar at " + width + "px");
    const overflow = await page.evaluate(() => {
      if (document.documentElement.scrollWidth - window.innerWidth <= 1) return [];
      return Array.from(document.querySelectorAll("body *")).filter((node) =>
        node.getBoundingClientRect().right > window.innerWidth + 1 && node.getClientRects().length
      ).slice(0, 8).map((node) => node.id || node.className || node.tagName);
    });
    assert.deepEqual(overflow, [], role + " " + path + " horizontal overflow at " + width + "px");
    if (screenshots && [390, 1440].includes(width)) {
      await page.screenshot({ animations: "disabled", path: join(screenshots, role + "-" + new URL(path, base).pathname.replaceAll("/", "-") + "-" + width + ".png") });
    }
  }
  await page.setViewportSize({ width: 1440, height: 960 });
  console.log(role, path, "direct load, refresh and", widths.length, "viewport widths");
}

async function openInquiry(page, title) {
  const rows = page.locator("[data-inquiry-table]:visible tr").filter({ hasText: title });
  await rows.getByRole("button", { name: "View inquiry" }).click();
  const dialog = page.getByRole("dialog", { name: "Inquiry details" });
  await dialog.getByText("Inquiry message", { exact: true }).waitFor();
  return dialog;
}

try {
  for (const role of roles) await login(role);
  const { buyer, agent, admin } = contexts;
  await inspectSessionLayout(agent);
  const propertyQuery = "?id=" + encodeURIComponent(property);

  const inquiryPage = "/dashboard/buyer/inquiries.html";
  const agentInquiries = "/dashboard/agent/inquiries.html";
  const inquiryModule = "**/assets/js/inquiries/inquiry-property.js";
  await buyer.route(inquiryModule, async (request) => {
    await new Promise((resolve) => setTimeout(resolve, 750));
    await request.continue();
  });
  await visit(buyer, "/property-details.html" + propertyQuery);
  await buyer.unroute(inquiryModule);
  const form = buyer.locator("#inquiryForm");
  await form.locator("#inquirySubject").fill("Saturday viewing");
  await form.locator("#inquiryMessage").fill(inquiryMessage);
  const submission = buyer.waitForResponse((response) =>
    response.request().method() === "POST" && response.url().endsWith("/properties/" + property + "/inquiries")
  );
  await form.locator("button[type=submit]").click();
  const submitted = await submission;
  assert.equal(submitted.status(), 201);
  const { data: { id: inquiryId } } = await submitted.json();
  await visit(agent, agentInquiries);
  let dialog = await openInquiry(agent, propertyTitle);
  await dialog.getByText(inquiryMessage, { exact: true }).waitFor();
  assert.match(await dialog.locator(".inquiry-detail__grid").innerText(), new RegExp(env.EV_QA_BUYER_NAME || "Anika Shah"));
  if (screenshots) await agent.screenshot({ path: join(screenshots, "agent-reply-to-inquiry.png") });

  async function initiate() {
    const responsePromise = agent.waitForResponse((response) =>
      response.request().method() === "POST" && response.url().endsWith("/inquiries/" + inquiryId + "/conversation")
    );
    await dialog.getByRole("button", { name: "Reply to inquiry", exact: true }).click();
    const response = await responsePromise;
    await agent.waitForURL("**/dashboard/agent/conversation.html?id=*");
    return { status: response.status(), id: new URL(agent.url()).searchParams.get("id") };
  }
  const opened = await initiate();
  assert.equal(opened.status, 201);
  const threadId = "?id=" + opened.id;
  const agentMessage = "I can arrange a Saturday viewing. " + Date.now();
  const buyerMessage = "Saturday works for me. " + Date.now();
  async function send(page, message, keyboard) {
    await page.getByText("Live messages connected", { exact: true }).waitFor();
    assert.ok(await page.locator("[data-chat-send]").isDisabled());
    await page.locator("[data-chat-input]").fill(message);
    if (keyboard) await page.locator("[data-chat-input]").press("Enter");
    else await page.getByRole("button", { name: "Send", exact: true }).click();
    await page.locator(".msg--own").filter({ hasText: message }).getByText("Sent at", { exact: false }).waitFor();
  }
  await send(agent, agentMessage, false);

  await visit(buyer, "/dashboard/notifications.html");
  const alertRow = buyer.locator(".workspace-notifications li").filter({
    has: buyer.locator("a[href*='conversation.html" + threadId + "']")
  }).first();
  await alertRow.getByRole("button", { name: "Mark as read" }).click();
  await alertRow.getByRole("button", { name: "Mark as read" }).waitFor({ state: "hidden" });
  await alertRow.getByRole("link", { name: "New message" }).click();
  await buyer.locator(".msg--other").getByText(agentMessage, { exact: true }).waitFor();
  await send(buyer, buyerMessage, true);

  await visit(agent, agentInquiries);
  dialog = await openInquiry(agent, propertyTitle);
  await dialog.locator(".inquiry-detail__grid").getByText("New", { exact: true }).waitFor();
  assert.deepEqual(await initiate(), { status: 200, id: opened.id });
  await agent.locator(".msg--other").getByText(buyerMessage, { exact: true }).waitFor();

  await inspect(buyer, "buyer", "/dashboard/buyer/index.html", ".workspace-kpis");
  await inspect(buyer, "buyer", "/favorites.html", "#favoritesGrid img");
  await inspect(buyer, "buyer", inquiryPage, "[data-inquiry-table] tr");

  for (const role of ["buyer", "agent"]) {
    const page = contexts[role];
    await inspect(page, role, "/dashboard/" + role + "/conversations.html", ".conversation-row");
    await inspect(page, role, "/dashboard/" + role + "/conversation.html" + threadId, "[data-chat-input]");
  }
  await inspect(agent, "agent", "/dashboard/agent/index.html", ".workspace-kpis");
  await inspect(agent, "agent", "/dashboard/agent/properties.html", "[data-list-body] tr");
  await inspect(agent, "agent", "/dashboard/agent/property-edit.html" + propertyQuery, "[data-property-form]");
  const description = agent.locator("#description");
  const originalDescription = await description.inputValue();
  for (const text of [originalDescription + " Workspace QA edit.", originalDescription]) {
    await description.fill(text);
    const saved = agent.waitForResponse((response) =>
      response.request().method() === "PATCH" && new URL(response.url()).pathname.endsWith("/properties/" + property)
    );
    await agent.getByRole("button", { name: "Save changes" }).click();
    assert.equal((await saved).status(), 200);
    await agent.getByRole("button", { name: "Save changes" }).waitFor();
    assert.equal(await description.inputValue(), text);
  }
  await inspect(agent, "agent", "/dashboard/agent/property-images.html" + propertyQuery, ".mgmt-image-card");
  await inspect(agent, "agent", "/dashboard/agent/inquiries.html", "[data-inquiry-table] tr");

  await inspect(admin, "admin", "/dashboard/admin/index.html", ".workspace-kpis");
  await admin.getByRole("link", { name: "Inquiry oversight", exact: true }).click();
  await sidebar(admin, "oversight via sidebar");
  await admin.goBack();
  await sidebar(admin, "admin back");
  await admin.goForward();
  await sidebar(admin, "admin forward");
  await inspect(admin, "admin", "/dashboard/admin/inquiries.html", "[data-inquiry-table] tr");
  dialog = await openInquiry(admin, propertyTitle);
  assert.equal(await dialog.getByRole("button", { name: "Reply to inquiry" }).count(), 0);
  expectedRequestFailures.add("403 /api/v1/conversations/" + opened.id);
  assert.equal(await admin.evaluate(async (id) => (await fetch("/api/v1/conversations/" + id)).status, opened.id), 403);
  await dialog.press("Escape");
  await dialog.waitFor({ state: "hidden" });
  await inspect(admin, "admin", "/dashboard/admin/properties.html", "[data-list-body] tr");
  await inspect(admin, "admin", "/dashboard/admin/property-assignments.html", "[data-list-body] tr");
  await admin.locator("[data-list-body] tr").filter({ hasText: propertyTitle }).getByRole("button", { name: /assign/i }).click();
  const assignment = admin.getByRole("dialog", { name: "Assign primary agent" });
  await assignment.getByLabel("Choose an active agent").waitFor();
  await assignment.getByRole("button", { name: "Cancel" }).click();
  await inspect(admin, "admin", "/dashboard/admin/property-create.html", "[data-property-form]");
  await admin.getByRole("button", { name: "Create draft" }).click();
  await admin.locator("#title-error").waitFor();
  await admin.locator("#categoryId").selectOption({ label: "RESIDENTIAL" });
  await admin.locator("[data-category-kind=RESIDENTIAL]").waitFor();
  assert.ok(await admin.locator("[data-category-kind=COMMERCIAL]").isHidden());
  await inspect(admin, "admin", "/dashboard/admin/property-edit.html" + propertyQuery, "[data-property-form]");
  await inspect(admin, "admin", "/dashboard/admin/property-images.html" + propertyQuery, ".mgmt-image-card");
  await inspect(admin, "admin", "/dashboard/admin/users.html", "[data-stage-view] .stage-panel");

  for (const role of roles) {
    const page = contexts[role];
    await inspect(page, role, "/dashboard/profile.html", "input[name=firstName]");
    await inspect(page, role, "/dashboard/notifications.html", ".workspace-notifications");
    const nav = page.getByRole("navigation", { name: "Primary", exact: true });
    const appSessionRequests = [];
    const observeSession = (request) => {
      if (new URL(request.url()).pathname === "/api/v1/auth/me") appSessionRequests.push(request);
    };
    page.on("request", observeSession);
    await nav.getByRole("link", { name: "Home", exact: true }).click();
    await page.waitForURL("**/index.html");
    await nav.getByRole("link", { name: "Dashboard", exact: true }).waitFor();
    page.off("request", observeSession);
    assert.equal(appSessionRequests.length, 1);
    assert.equal(await nav.getByRole("link", { name: "Messages", exact: true }).count(), role === "admin" ? 0 : 1);
    await nav.getByRole("link", { name: /^Notifications/ }).waitFor();
    await nav.getByRole("link", { name: "Dashboard", exact: true }).click();
    await page.waitForURL("**/dashboard/" + role + "/index.html");
    await nav.getByRole("link", { name: "Browse Properties", exact: true }).click();
    await page.waitForURL((url) => url.pathname === "/properties.html");
    await page.goBack();
    await page.waitForURL("**/dashboard/" + role + "/index.html");
    await page.goForward();
    await page.waitForURL((url) => url.pathname === "/properties.html");
    await nav.getByRole("link", { name: "Dashboard", exact: true }).click();
    await page.waitForURL("**/dashboard/" + role + "/index.html");
    await page.setViewportSize({ width: 390, height: 844 });
    const toggle = nav.getByRole("button", { name: "Open navigation menu" });
    await toggle.click();
    await page.locator("[data-mobile-workspace]").getByRole("link").first().waitFor();
    await nav.getByRole("link", { name: "Home", exact: true }).waitFor();
    if (screenshots) await page.screenshot({ path: join(screenshots, role + "-unified-mobile-menu.png") });
    await page.keyboard.press("Escape");
    await toggle.waitFor();
    assert.ok(await toggle.evaluate((node) => node === document.activeElement));
    await toggle.click();
    const workspaceLink = page.locator("[data-mobile-workspace]").getByRole("link").first();
    const workspaceHref = await workspaceLink.getAttribute("href");
    await workspaceLink.click();
    await page.waitForURL(new URL(workspaceHref, base).href);
    await toggle.click();
    await nav.getByRole("link", { name: "Profile", exact: true }).click();
    await page.waitForURL("**/dashboard/profile.html");
  }

  await visit(buyer, "/dashboard/profile.html");
  const name = buyer.locator("input[name=firstName]");
  const savedName = await name.inputValue();
  await name.fill(savedName + " QA");
  await buyer.getByRole("button", { name: "Cancel changes" }).click();
  assert.equal(await name.inputValue(), savedName);

  await visit(buyer, "/dashboard/admin/inquiries.html");
  await buyer.getByText("You do not have access to this management area", { exact: false }).waitFor();
  assert.equal(await buyer.locator("[data-dash-sidebar] a").count(), 0);
  expectedRequestFailures.add("403 /api/v1/admin/inquiries");
  assert.equal(await buyer.evaluate(async () => (await fetch("/api/v1/admin/inquiries")).status), 403);

  expectedRequestFailures.add("500 /api/v1/inquiries/me");
  const route = "**/api/v1/inquiries/me?*";
  await buyer.route(route, (intercepted) => intercepted.fulfill({
    status: 500, contentType: "application/json", body: '{"success":false}'
  }));
  await visit(buyer, inquiryPage);
  await buyer.locator("[data-inquiry-error]").waitFor();
  await buyer.unroute(route);
  await buyer.getByRole("button", { name: "Try again" }).click();
  await buyer.locator("[data-inquiry-cards] .inquiry-card").first().waitFor();

  await visit(buyer, "/index.html");
  await visit(buyer, "/properties.html");
  await visit(buyer, "/property-details.html" + propertyQuery);
  await buyer.locator("[data-chat-message-agent]").waitFor();

  for (const role of roles) {
    const page = contexts[role];
    await page.setViewportSize({ width: 1440, height: 960 });
    const nav = page.getByRole("navigation", { name: "Primary", exact: true });
    await nav.getByRole("button", { name: "Log out", exact: true }).click();
    await page.waitForURL("**/index.html");
    await nav.getByRole("link", { name: "Log in", exact: true }).waitFor();
    assert.equal(await nav.getByRole("link", { name: "Dashboard", exact: true }).count(), 0);
  }
  assert.deepEqual(issues, []);
  console.log("Workspace browser acceptance passed.");
} catch (error) {
  for (const [role, page] of Object.entries(contexts)) {
    console.error(role, new URL(page.url()).pathname);
    if (screenshots) {
      await page.screenshot({ path: join(screenshots, role + "-failure.png") }).catch(() => {});
    }
  }
  if (issues.length) console.error(issues);
  throw error;
} finally {
  await browser.close();
}
