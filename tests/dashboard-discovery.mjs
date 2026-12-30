// Run with Node.js. Exercises exactly the JavaScript embedded in the Android app;
// this is not an Android build or a substitute for testing on Home Assistant.
import assert from "node:assert/strict";
import fs from "node:fs";
import vm from "node:vm";

const source = fs.readFileSync(new URL("../presentation-feature-main/src/main/kotlin/presentation/feature/main/source/playlist/TvPlaylistPresentation.kt", import.meta.url), "utf8");
const script = source.match(/DISCOVER_DASHBOARDS = """([\s\S]*?)"""/)[1];
const run = (hass) => JSON.parse(JSON.stringify(vm.runInNewContext(script, {
  document: { querySelector: () => hass ? { hass } : null },
})));
const panels = {
  lovelace: { component_name: "lovelace", title: "Overview", url_path: "lovelace" },
  "dashboard-tv-climate": { component_name: "lovelace", title: "Klima" },
  "dashboard-admin": { component_name: "lovelace", require_admin: true, title: "Admin" },
  "dashboard-no-sidebar": { component_name: "lovelace" },
  config: { component_name: "config", title: "Settings" },
};
assert.strictEqual(run(null), null);
assert.strictEqual(run({ panels, user: null }), null);
assert.strictEqual(run({ connected: false, user: {}, panels }), null);
assert.deepStrictEqual(run({ user: { is_admin: false }, panels }), {
  panels: [
    { path: "/lovelace", title: "Overview" },
    { path: "/dashboard-tv-climate", title: "Klima" },
    { path: "/dashboard-no-sidebar", title: "dashboard-no-sidebar" },
  ],
});
assert.equal(run({ user: { is_admin: true }, panels }).panels.length, 4);
assert.ok(!/localStorage|access_token|fetch\(|WebSocket|XMLHttpRequest/.test(script));
console.log("PASS: login state, Lovelace panel selection, administrator filtering, hidden panel fallback and no network/credential API");

// Validate the exact navigation and display snippets, including authorization,
// idempotence, route acknowledgement and reversibility.
const getScript = (name) => source.match(new RegExp(name + ' = """([\\s\\S]*?)"""'))[1];
const navigate = getScript("NAVIGATE_DASHBOARD");
const checkRoute = getScript("CHECK_DASHBOARD_ROUTE");
const sidebar = getScript("SET_DASHBOARD_CHROME");
const hass = { user: { is_admin: false }, connected: true, panels, panelUrl: "lovelace" };
const location = { pathname: "/lovelace/0" };
const changes = [];
const app = { hass };
const context = {
  document: { querySelector: () => app },
  location,
  history: {
    state: { root: true },
    replaceState: (state, title, path) => {
      assert.equal(state.root, true);
      location.pathname = path;
      changes.push(path);
    },
  },
  window: {
    dispatchEvent: (event) => {
      assert.equal(event.type, "location-changed");
      assert.equal(event.detail.replace, true);
      hass.panelUrl = location.pathname.split("/")[1];
    },
  },
  CustomEvent: class { constructor(type, options) { this.type = type; this.detail = options.detail; } },
};
function invoke(code, value) {
  return vm.runInNewContext(code + "(" + JSON.stringify(value) + ")", context);
}
assert.equal(invoke(navigate, "/lovelace"), true);
assert.equal(changes.length, 0, "no same-panel reload/navigation");
for (const bad of ["/dashboard-admin", "/config", "/missing", "https://evil.example", "//evil.example", "/lovelace?x=1", "/lovelace/0"]) {
  assert.equal(invoke(navigate, bad), false);
}
assert.equal(changes.length, 0, "no unauthorized route changes");
assert.equal(invoke(navigate, "/dashboard-tv-climate"), true);
assert.deepEqual(changes, ["/dashboard-tv-climate"]);
assert.equal(invoke(checkRoute, "/dashboard-tv-climate"), true);
assert.equal(invoke(checkRoute, "/lovelace"), false);
hass.panelUrl = "lovelace"; // URL alone is insufficient to confirm router acknowledgement.
assert.equal(invoke(checkRoute, "/dashboard-tv-climate"), false);
hass.connected = false;
assert.equal(invoke(navigate, "/lovelace"), false);
hass.connected = true;
assert.equal(invoke(navigate, "/dashboard-no-sidebar"), true);

function mockRoot(children = {}) {
  const styles = new Map();
  return {
    styles,
    querySelector(selector) {
      return selector.startsWith("#") ? styles.get(selector.slice(1)) : children[selector];
    },
    appendChild(node) {
      styles.set(node.id, node);
      node.remove = () => styles.delete(node.id);
    },
  };
}
const drawer = mockRoot();
const dashboard = mockRoot();
const lovelace = { shadowRoot: mockRoot({ "hui-root": { shadowRoot: dashboard } }) };
const resolver = mockRoot({ "ha-panel-lovelace": lovelace });
const root = mockRoot({ "ha-drawer": { shadowRoot: drawer }, "partial-panel-resolver": resolver });
app.shadowRoot = mockRoot({ "home-assistant-main": { shadowRoot: root } });
context.document.createElement = tag => { assert.equal(tag, "style"); return {}; };
assert.equal(invoke(sidebar, true), true);
assert.match(root.styles.get("ha-tv-local-sidebar").textContent, /--ha-sidebar-width: 0px/);
assert.match(drawer.styles.get("ha-tv-local-drawer").textContent, /padding-inline-start: 0/);
assert.match(dashboard.styles.get("ha-tv-local-header").textContent, /div:not\(\.edit-mode\) > \.header \{ display: none/);
assert.match(dashboard.styles.get("ha-tv-local-header").textContent, /hui-view-container \{ padding-top: 0/);
const style = root.styles.get("ha-tv-local-sidebar");
assert.equal(invoke(sidebar, true), true);
assert.equal(root.styles.size, 1);
assert.equal(root.styles.get("ha-tv-local-sidebar"), style);
assert.equal(invoke(sidebar, false), true);
assert.equal(root.styles.size, 0);
assert.equal(drawer.styles.size, 0);
assert.equal(dashboard.styles.size, 0);
invoke(sidebar, true);
location.pathname = "/config";
invoke(sidebar, true);
assert.equal(root.styles.size, 0, "never hide navigation on settings");
assert.equal(drawer.styles.size, 0);
assert.equal(dashboard.styles.size, 0);
for (const js of [navigate, checkRoute, sidebar]) {
  assert.ok(!/localStorage|access_token|fetch\(|WebSocket|XMLHttpRequest/.test(js));
}
console.log("PASS: internal route, no repeated same-panel navigation, path and permission checks, router acknowledgement, reversible sidebar and header CSS, no network/credential API");
