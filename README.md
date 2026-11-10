# Shorts Browser v9.5.54 — Privacy Shield & Animated UX

- **v9.5.54 — Privacy Shield:** local third-party tracker filtering with first-party checks, explicit per-user control, invalid-certificate cancellation and Android 8+ Safe Browsing warnings retained.
- **Visual UX:** animated privacy status card, live blocked-request count, accessible custom toggle and refined motion across launcher/settings actions. All motion respects reduced-motion accessibility settings.
- Previous data/battery saver, renderer recovery, memory management, download reliability, Reader Mode, local search suggestions, bookmarks, tabs and private browsing are retained.

The current source release is **9.5.54** (`versionCode 79`), targeting **Android 16 / API 36**. Tracker filtering runs locally on a conservative list of known third-party domains, only for subresource requests, and fails open when the top-level site cannot be identified. The feature can be switched off if a site breaks.

**Validation status:** focused regression tests and browser source checks are included. A complete Android Gradle build and physical-device test are still required before publishing. The source package still omits the 66 full KJV book files; the CI preparation step must supply them before packaging.

The legacy short-link extraction workflow has been removed from the Android browser shell; the app uses normal browser navigation and supported direct file downloads instead.
