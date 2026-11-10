# Shorts Browser v9.5.51 — WebView Renderer Recovery

## Upgrade

Android can terminate a WebView renderer under memory pressure or after a renderer crash. Previously, an affected tab could remain backed by a dead WebView. The browser now handles `WebViewClient.onRenderProcessGone` and rebuilds only the affected tab.

## Behaviour

- The renderer callback is consumed and the unusable WebView is removed from the tab container and destroyed.
- A newly configured WebView replaces it at the same index, retaining the tab label and selected-tab position.
- A validated HTTP(S) URL is retained; invalid, overlong or credential-bearing URLs fall back to the bundled browser home page.
- Active tabs reload immediately. Inactive tabs keep their URL as a deferred load and wait until selected, preserving the existing low-memory session strategy.
- Other tabs, bookmarks, history, downloads and settings are not cleared. If the isolated Private Browser renderer exits, that private window closes and its existing `onDestroy` cleanup clears the private WebView data rather than restoring a private session.
- Temporary Reader Mode, loading and WebView-specific references are detached from the dead WebView.
- No new Android permission, external service, SDK or storage format was introduced.

## Validation

Focused source-contract tests confirm the renderer callback is handled, tab replacement keeps its index, URLs are validated, inactive tabs remain deferred, and existing permission/package/version boundaries remain unchanged. `scripts/check_browser_only.py` and `node --check` are also run. This is not a substitute for an Android build or a real-device memory-pressure/renderer-crash test; those still need to be completed through the Android CI build and physical-device verification.
