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
