import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { publicFooter, publicHeader } from "../dev/sync-public-chrome.mjs";

const source = (path) => readFile(new URL(path, import.meta.url), "utf8");
const pages = ["login", "register", "account-email", "activate"];

test("the four account pages share the responsive authentication shell and preserve synchronized chrome", async () => {
  for (const page of pages) {
    const html = await source(`../${page}.html`);
    assert.match(html, /class="auth-document" data-auth-view=/, page);
    assert.match(html, /class="ev-container auth-layout"/, page);
    assert.match(html, /class="auth-main"/, page);
    assert.match(html, /class="auth-visual" aria-label="EstateVista homes"/, page);
    assert.match(html, /src="\/assets\/images\/heroes\/studio-court\.webp" alt=""/, page);
    assert.match(html, /assets\/css\/auth\.css/, page);
    assert.ok(html.includes(publicHeader(page)), `${page} header differs from the shared public chrome`);
    assert.ok(html.includes(publicFooter(page)), `${page} compact footer differs from the approved shared variant`);
  }
});

test("login and registration keep their existing controller IDs, field contracts and navigation", async () => {
  const login = await source("../login.html");
  const register = await source("../register.html");
  for (const id of ["loginForm", "loginEmail", "loginPassword", "loginSubmit", "loginAlert", "googleAuthSection", "googleSignInLink", "loginRegisterLink"]) {
    assert.match(login, new RegExp(`id="${id}"`));
  }
  for (const id of ["registerForm", "registerFirstName", "registerLastName", "registerEmail", "registerPhone", "registerPassword", "registerConfirmPassword", "registerSubmit", "registerSuccess", "registerLoginLink", "registerResendLink"]) {
    assert.match(register, new RegExp(`id="${id}"`));
  }
  assert.match(login, /href="\/oauth2\/authorization\/google"/);
  assert.match(register, /href="\/oauth2\/authorization\/google"/);
  assert.match(login, /href="\/account-email\.html\?mode=activation"/);
  assert.match(login, /href="\/activate\.html"/);
  assert.match(register, /Agent and administrator accounts use the existing managed process/);
});

test("Google sign-in uses a local multicolor brand mark and retains the real OAuth route", async () => {
  const [login, register, mark] = await Promise.all([
    source("../login.html"), source("../register.html"), source("../assets/images/brand/google-g.svg")
  ]);
  assert.equal((login.match(/brand\/google-g\.svg/g) || []).length, 1);
  assert.equal((register.match(/brand\/google-g\.svg/g) || []).length, 1);
  assert.match(mark, /#4285F4/);
  assert.match(mark, /#34A853/);
  assert.match(mark, /#FBBC05/);
  assert.match(mark, /#EA4335/);
  assert.doesNotMatch(mark, /<script|on\w+\s*=|javascript:/i);
});

test("account email keeps privacy-preserving recovery and buyer activation request modes", async () => {
  const html = await source("../account-email.html");
  const controller = await source("../assets/js/auth/account-email.js");
  assert.match(html, /id="accountEmailForm"/);
  assert.match(html, /id="accountEmailStatus"[^>]*role="status"[^>]*aria-live="polite"/);
  assert.match(controller, /get\("mode"\) === "activation"/);
  assert.match(controller, /\/auth\/activation\/resend/);
  assert.match(controller, /\/auth\/recovery\/request/);
  assert.match(controller, /If the account is eligible, check your inbox for an email/);
  assert.doesNotMatch(controller, /account exists|email is registered/i);
});

test("activation retains buyer, invitation, recovery and managed-account endpoint contracts", async () => {
  const html = await source("../activate.html");
  const controller = await source("../assets/js/dashboard/activation-page.js");
  for (const id of ["activationToken", "activationPassword", "activationConfirm", "activationFormHeading"]) {
    assert.match(html, new RegExp(`id="${id}"`));
  }
  assert.match(controller, /\["buyer", "invite", "recovery"\]/);
  assert.match(controller, /"\/auth\/activation\/confirm"/);
  assert.match(controller, /"\/auth\/recovery\/complete"/);
  assert.match(controller, /"\/auth\/reset-password"/);
  assert.match(controller, /window\.history\.replaceState/);
  assert.match(controller, /invalid, expired or no longer usable/);
  assert.match(controller, /showStatus\(status, .*?, "loading"\)/);
  assert.match(controller, /showStatus\(status, success, "success"\)/);
});

test("authentication CSS covers keyboard focus, reduced motion and narrow reflow", async () => {
  const css = await source("../assets/css/auth.css");
  assert.match(css, /:focus-visible/);
  assert.match(css, /prefers-reduced-motion: reduce/);
  assert.match(css, /max-width: 767\.98px/);
  assert.match(css, /max-width: 420px/);
  assert.match(css, /min-height: 48px/);
  assert.match(css, /@media \(max-height: 700px\)/);
});

test("Warm Sand documentation matches the existing design token", async () => {
  const [theme, decision] = await Promise.all([
    source("../assets/css/theme.css"),
    source("../../docs/v3/V3_DECISION_RECORD.md")
  ]);
  assert.match(theme, /--ev-sand-100:\s*#f0eae0/i);
  assert.match(decision, /Warm Sand `--ev-sand-100` `#F0EAE0`/);
});
