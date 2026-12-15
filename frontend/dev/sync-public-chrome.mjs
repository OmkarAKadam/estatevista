import { readFile, writeFile } from "node:fs/promises";
import { pathToFileURL } from "node:url";

export const publicPages = [
  "index", "properties", "property-details", "about", "contact", "agent-profile", "compare",
  "login", "register", "account-email", "activate", "404"
];
const compactPages = new Set(["login", "register", "account-email", "activate", "404"]);
const logo = "/assets/images/brand/estatevista-wordmark.svg";
const footerLogo = "/assets/images/brand/estatevista-wordmark-on-dark.svg";
const publicLinks = [["Home", "index"], ["Properties", "properties"], ["About", "about"], ["Contact", "contact"]];

function link(label, page, current) {
  return '<a href="/' + page + '.html"' + (current === page ? ' aria-current="page"' : '') + '>' + label + '</a>';
}

function wordmark(className, sourceOverride = null) {
  const source = sourceOverride || (className.includes("footer") ? footerLogo : logo);
  return '      <a class="' + className + '" href="/index.html"><img class="site-' +
    (className === "site-brand" ? 'brand' : 'footer') + '__wordmark" src="' + source +
    '" alt="EstateVista" width="1063" height="266"></a>';
}

export function publicHeader(page) {
  const compact = compactPages.has(page);
  const variant = compact ? "compact" : page === "index" ? "home" : "standard";
  const current = page === "property-details" ? "properties" : page;
  const links = (compact ? publicLinks.slice(0, 2) : publicLinks)
    .map(([label, target]) => '          <li>' + link(label, target, current) + '</li>').join("\n");
  return [
    '  <header class="site-header public-header" data-site-header data-public-header="' + variant + '">',
    '    <nav class="site-nav public-nav ev-container ev-container--wide" aria-label="Primary">',
    wordmark("site-brand"),
    '      <div class="public-nav__toolbar"></div>',
    '      <a class="public-nav__fallback" href="#primaryNav">Menu</a>',
    '      <button class="public-nav__toggle site-nav__toggle" type="button" aria-label="Open navigation menu" aria-controls="primaryNav" aria-expanded="false">',
    '        <span class="site-nav__bar" aria-hidden="true"></span>',
    '      </button>',
    '      <div class="public-nav__panel" id="primaryNav">',
    '        <ul class="public-nav__links">',
    links,
    '        </ul>',
    '        <div class="public-nav__account" data-auth-nav>',
    '          <a href="/login.html"' + (page === "login" ? ' aria-current="page"' : '') + '>Log in</a>',
    '          <a class="btn btn-primary btn-sm" href="/register.html"' + (page === "register" ? ' aria-current="page"' : '') + '>Register</a>',
    '        </div>',
    '        <a class="public-nav__fallback public-nav__fallback--close" href="#page-top">Close menu</a>',
    '      </div>',
    '    </nav>',
    '  </header>'
  ].join("\n");
}

export function publicFooter(page) {
  const copyright = '      <p>© <span data-current-year>2026</span> EstateVista</p>';
  if (compactPages.has(page)) return [
    '  <footer class="site-footer site-footer--compact" data-public-footer>',
    '    <div class="ev-container site-footer__compact-row">',
    wordmark("site-footer__brand", logo),
    copyright,
    '      <nav aria-label="Footer">',
    '        <ul class="site-footer__links"><li>' + link("Home", "index", page) + '</li><li>' + link("Browse properties", "properties", page) + '</li></ul>',
    '      </nav>',
    '    </div>',
    '  </footer>'
  ].join("\n");

  return [
    '  <footer class="site-footer ev-focus-on-dark" data-public-footer data-footer-reveal>',
    '    <div class="ev-container">',
    '      <div class="site-footer__main">',
    '        <div class="site-footer__identity">',
    '          <h2 class="site-footer__statement">Good places.<br><em>Better beginnings.</em></h2>',
    '          <p>Discover spaces that fit the way you live and work.</p>',
    '        </div>',
    '        <nav class="site-footer__navigation" aria-label="Footer navigation">',
    '          <div>',
    '            <h2 class="site-footer__heading">Explore</h2>',
    '            <ul class="site-footer__links"><li>' + link("Home", "index", page) + '</li><li>' + link("Properties", "properties", page) + '</li><li>' + link("Compare", "compare", page) + '</li></ul>',
    '          </div>',
    '          <div>',
    '            <h2 class="site-footer__heading">Company</h2>',
    '            <ul class="site-footer__links"><li>' + link("About us", "about", page) + '</li><li>' + link("Contact", "contact", page) + '</li></ul>',
    '          </div>',
    '          <div>',
    '            <h2 class="site-footer__heading">Account</h2>',
    '            <ul class="site-footer__links" data-footer-account><li>' + link("Log in", "login", page) + '</li><li>' + link("Register", "register", page) + '</li></ul>',
    '          </div>',
    '        </nav>',
    '      </div>',
    '      <div class="site-footer__signature">',
    "  " + wordmark("site-footer__brand"),
    '      </div>',
    '      <div class="site-footer__bottom">',
    "  " + copyright,
    '        <a class="site-footer__top" href="#page-top" data-footer-top>Back to top <span aria-hidden="true">↑</span></a>',
    '      </div>',
    '    </div>',
    '  </footer>'
  ].join("\n");
}

async function sync() {
  for (const page of publicPages) {
    const file = new URL("../" + page + ".html", import.meta.url);
    const source = (await readFile(file, "utf8")).replaceAll("\r\n", "\n");
    const style = '  <link rel="stylesheet" href="/assets/css/public-chrome.css">';
    const header = /  <header class="site-header[^\n]*data-site-header[\s\S]*?<\/header>/;
    const footer = /  <footer class="site-footer(?:[" ][^\n]*)[\s\S]*?<\/footer>/;
    let result = source.replace(header, publicHeader(page)).replace(footer, publicFooter(page));
    if (!footer.test(source)) result = result.replace(/  <\/main>/, "  </main>\n\n" + publicFooter(page));
    if (!source.includes(style)) {
      result = result.replace(/(^  <link rel="stylesheet" href="[^"]*components\.css">)/m, "$1\n" + style);
    }
    result = result.replace(/<body(?=[ >])(?![^>]*\bid=)/, '<body id="page-top"');
    if (!result.includes('class="ev-skip-link"')) {
      result = result.replace(/<body[^>]*>/, '$&\n  <a class="ev-skip-link" href="#main">Skip to main content</a>');
    }
    result = result.replace(/<main\b[^>]*>/, (opening) => opening.includes('tabindex=') ? opening : opening.replace(/>$/, ' tabindex="-1">'));
    // The two discovery modules initialize navigation. Load the common bootstrap
    // as well so session initialization is consistent with the other public pages.
    if (!result.includes("auth/auth-init.js")) {
      result = result.replace(/<\/body>/, '  <script type="module" src="/assets/js/auth/auth-init.js"></script>\n</body>');
    }
    if (!result.includes("assets/js/public-footer.js")) {
      result = result.replace(/<\/body>/, '  <script type="module" src="/assets/js/public-footer.js"></script>\n</body>');
    }
    if (result !== source) await writeFile(file, result);
  }
}

if (process.argv[1] && pathToFileURL(process.argv[1]).href === import.meta.url) await sync();
