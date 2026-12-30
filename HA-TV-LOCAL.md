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

Legacy settings, camera/motion libraries, foreground services, boot/recovery features and broad Android manifest permissions remain for now; MQTT and MJPEG controls may still be visible but cannot perform their original network operations. Reduce these in a later phase and inspect the merged APK manifest and all resolved dependencies. Review onboarding and remote-control focus on the actual device.

Use a separate non-admin Home Assistant test account, do not grant optional camera/microphone/overlay/device-admin permissions without a specific need, and test with dummy credentials before entering a real password. Enforce an independent LAN egress allowlist (only the HA server; block Internet) if strict network isolation is required. Capture allowed/blocked connection attempts during first boot, login, dashboard use and restart. OS/Google system traffic must be distinguished from app traffic.

Test target: Android TV / Android 11 (API 30), 32-bit ARM (armeabi-v7a); actual installation and compatibility not yet verified.

### Build policy

No build on push, pull request or schedule. Any APK build must be started manually after approval. A debug APK, not a release-signed APK, is intended for the first test.
