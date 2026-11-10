# Shorts Browser v9.5.53 — Data & Battery Saver

This release adds opt-in controls under **Browser menu → Data & battery saver**. All controls are off by default, so existing browsing behavior is preserved until the user enables them.

- **Data Saver:** blocks network-hosted images while preserving inline/data images and local bundled assets; prefers cached pages before using the network.
- **Battery Saver:** pauses website audio and video when a tab is left or the browser goes to the background. Media does not auto-resume; tap Play when ready.
- **Background network restriction:** blocks all WebView network requests while the app is in the background. Because Android WebView does not automatically retry blocked subresources after unblocking, affected tabs prompt before reloading when selected again. The setting warns that unsent form entries can be lost and some sites may repeat an action.

The background restriction saves network activity only while the app is in the background. If a main-frame page was still loading, its safe HTTP(S) address is saved and restored as a normal navigation. For an already displayed page, reloading is user-confirmed rather than automatic to avoid silently repeating form submissions. Private browsing uses the same settings but still clears its isolated session when closed.

No new Android permissions, dependencies, storage migrations, or package-ID changes were introduced. Existing bookmarks, history, downloads, cookies, tabs, Reader Mode, search suggestions, renderer recovery and media tools are retained.

## Validation

- **52 focused regression tests passed** across v9.5.53 saver controls and the v9.5.52 through v9.5.44 upgrade regression groups.
- `python scripts/check_browser_only.py` — PASS.
- `node --check android/app/src/main/assets/browser.js` — PASS.
- Android manifest XML parse — PASS.
- `python scripts/check_scripture_assets.py` confirms the Quran and hymn data are present, but reports **0/66 full KJV book files**. The GitHub Actions preparation step must supply and validate those assets before packaging.

## Release limitation

This is a **source ZIP, not a verified APK**. There is no Android SDK, `android.jar`, Gradle executable or Gradle wrapper in this workspace, so an Android build and physical-device test were not possible here. Before publishing, build through the project's configured Android CI/SDK path and test normal browsing, image blocking, private browsing, app background/foreground transitions, page reload prompts, and form behavior with background network restriction both off and on.
