# HA TV Local — security work in progress

This fork of [Kite AOS](https://github.com/andrew-malitchuk/kite-aos) retains its Apache-2.0 license and attribution. Baseline upstream commit: 998b43ecadd88b1163237058ebb89c851b0f31d7.

## Phase 1 (source only, not a verified APK)

- Android TV FOSS variant only; application ID: `de.bdcinside.hatvlocal`, debug suffix `.debug`.
- Firebase/GMS build variants, crash reporting and GeckoView removed from the build. Console analytics implementation does not emit events.
- MQTT protocol client removed; compatibility adapter has no connections or publications. Built-in MJPEG HTTP server disabled.
- Android system WebView: numeric RFC 1918 IPv4 server, same scheme/host/port for intercepted requests; reject TLS errors, third-party cookies, automatic new windows, file/content access and WebView permission requests.
- Local HTTP is allowed for development; use trusted HTTPS in production where possible. HTTP does not protect passwords or tokens from LAN interception. Self-signed/untrusted TLS certificates are not accepted.
- No Home Assistant credentials, tokens, server URLs or private network configuration are committed.

## Remaining work / threat model

This is **not** a guarantee of zero outbound traffic. WebView request interception is not a network firewall. WebSockets, redirected subresources, service workers, the Chromium provider and native dependencies need dedicated runtime testing. The inherited WebView Safe Browsing setting is disabled; this reduces reliance on external checks but also removes that protection. External cards, OAuth and resources hosted at a different origin may not work.

Phase 2 removes the onboarding permissions page and only accepts a local numeric IPv4 dashboard URL. Camera, microphone, overlay, notification, write-settings, and foreground-service permissions are explicitly removed from the application manifest, and the camera and MQTT services and device-admin receiver are no longer declared or started. The TV settings no longer show camera, streaming, MQTT, TLS bypass, alternate engine, or forced auto-return controls. Camera/motion libraries, legacy models and mobile UI code, boot/recovery features and some normal permissions remain for a later reduction pass. CI inspects the final APK manifest for these prohibited permissions and components before uploading the artifact. Verify this during the next manual build and test onboarding and remote-control focus on the actual device.

Use a separate non-admin Home Assistant test account, do not grant camera/microphone/overlay/device-admin privileges, and test with dummy credentials before entering a real password. Enforce an independent LAN egress allowlist (only the HA server; block Internet) if strict network isolation is required. Capture allowed/blocked connection attempts during first boot, login, dashboard use and restart. OS/Google system traffic must be distinguished from app traffic.

Test target: Android TV / Android 11 (API 30), 32-bit ARM (armeabi-v7a); actual installation and compatibility not yet verified.

### Build policy

No build on push, pull request or schedule. Any APK build must be started manually after approval. A debug APK, not a release-signed APK, is intended for the first test.

## Phase 3 — TV dashboard playlist (source; manual APK verification pending)

- Setup takes a local IPv4 address or explicitly local hostname (single label, .local, .lan, .home.arpa or .fritz.box) and a separate port, default 8123. HTTP is the default; HTTPS is optional and still requires a trusted certificate. A name is resolved once on an I/O thread and pinned to a private IPv4 address; name resolution on a specific Android TV is not guaranteed. A hostname-only HTTPS certificate will not validate against a pinned numeric IP.
- The same simplified server form is available under TV Settings → Web Kiosk. Existing numeric dashboard URLs remain usable. No hardcoded host, dashboard path or authentication credentials.
- Home Assistant handles the usual login and its default view. Once signed in, the app reads accessible Lovelace panel names and paths from the existing HA frontend in memory. It does not read tokens, invoke HA services, create a second WebSocket or add a JavaScript bridge. This relies on Home Assistant frontend metadata; compatibility with the actual installed HA version must be verified.
- A native TV dialog opens automatically on first discovery (unless a saved playlist is available) and via BACK on an authenticated dashboard, MENU when Android delivers it, or the original Up Up Down Down Left Right Left Right D-pad sequence. Select dashboards, change order, show one, pause/resume, or configure a 10/15/30/60/120/300 second rotation (30 seconds default); selected paths and settings are stored in app-private preferences per origin. Only currently discovered paths are used. A missing panel is shown as unavailable.
- The rotation starts after the HA frontend is ready, waits a full interval after remote input or a page load, and stops during login, errors, backgrounds, screensavers and the native menu. It uses one WebView and existing auth state. Navigating to the dashboard's root path lets HA resolve its default view. Switching reloads the destination in this version; it is not seamless preloading. HA dashboard layout continues to be managed server-side.
- A WebView update no longer reloads merely because an auth redirect or HA internal navigation differs from the last requested URL. Existing origin and TLS policy remains; arbitrary navigate commands are checked against the configured origin.
- Static smoke test: `node tests/dashboard-discovery.mjs` (synthetic frontend data only). Android compilation, HA compatibility, remote focus, live dashboard rotation and network behavior still need a user-approved manual build and device test. Existing manual build policy remains in effect; no new dependencies or permissions are introduced.

### Phase 3.1 — Shield keyboard / onboarding repair

The old animated welcome, server page and final confirmation pager are replaced by one server form. The same form is used under TV Settings → Web Kiosk. D-pad focus moves between ordinary buttons; OK opens one native Android EditText dialog independently of Compose recompositions. The typed draft is immediately retained, including when BACK closes the editor. The keyboard's Done/checkmark, hardware Enter, dialog "Fertig", and BACK are explicit exit paths. After dismissal the focus moves to Connect if the server/port is valid, otherwise to the field that needs correction. Port 8123 remains the default; no new permission, library, token extraction, or network policy change. Delayed saved configuration loading no longer overwrites a user's draft; both onboarding preference writes must succeed before navigation.

Device acceptance test (not yet run): install; verify direct server form without welcome; press OK on the host row; enter a private IPv4 address with Shield remote; move the caret; verify the text survives; finish with keyboard checkmark; confirm focus on Connect and port 8123 unchanged; repeat using BACK and verify draft is retained; edit port and toggle HTTPS; connect to the HA login screen; verify playlist discovery. Also test the same server editor in TV settings. This is a source-only fix until the next approved manual build and device test.

### Phase 3.2 — In-app dashboard switching and TV display option

- Normal manual and cyclic changes use the HA frontend's internal route event in the same WebView document instead of loading the complete page again. The app replaces the current history entry, validates the requested accessible Lovelace panel, and waits for HA's own panel route acknowledgement. If the event was sent but the router does not acknowledge it within a short timeout, a same-origin normal navigation is kept as a compatibility fallback. Selecting the dashboard already showing is a no-op. Individual Lovelace cards can still rebuild or fetch their own data when changing dashboards.
- The checklist option **HA-Navigation ausblenden** (off by default) hides the sidebar on Lovelace dashboards and expands the content area, retaining the top app bar. It uses reversible, app-local shadow-root CSS, not a crop, HA profile change, HACS plugin or system kiosk mode. Saved per HA origin; reapplied on navigation and page reload. Layout selectors and the route event were checked against HA frontend 20261028.8; future frontend changes may require adjustments.
- BACK opens the native playlist dialog as before. **Aktualisieren** explicitly reloads the current HA page behind the still-open menu to re-fetch the dashboard registry, in the existing authenticated WebView session; automatic metadata polling continues. The app retains the playlist, ordering, interval and display preference, and suspends rotation during the refresh or a switch. This explicit refresh and the compatibility fallback are the only new paths that may reload the whole HA document.
- Tests: `node tests/dashboard-discovery.mjs` exercises the embedded scripts with mock frontend state, checks accessible panel restrictions, route acknowledgement, no-op for the current panel, and reversible sidebar styling. No new dependencies, permissions, credential access, or network endpoints. Android build and real Shield rendering/focus/network verification remain pending explicit build approval.

### Phase 3.3 — Full TV dashboard area

The existing saved **HA-Navigation ausblenden** option is renamed **Nur Dashboard anzeigen** and now hides both the Lovelace header (including its view padding) and the left HA sidebar. It uses reversible scoped CSS in the HA frontend 20261028.8 shadow roots. No dashboard editing, HA profile changes, external dependencies or additional permissions are needed. Uncheck the native option via BACK to restore both bars; the HA edit-mode header remains available. The option remains off by default and the existing preference is preserved. An oversized dashboard may still require appropriate card heights; this is not an automatic fit-to-screen or a system screensaver. Node smoke tests cover the added header and padding removal and restoration; APK and real Shield rendering require a separately approved manual build.
