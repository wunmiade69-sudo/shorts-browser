# Shorts Browser v9.5.44 — Android 16 readiness and edge-to-edge update

## Changes applied

- Advanced release metadata to **versionName 9.5.44 / versionCode 69**.
- Raised `compileSdk` and `targetSdk` to **36 (Android 16)**.
- Upgraded Android Gradle Plugin to **8.13.2** and the CI Gradle distribution to **8.13**.
- Updated Android SDK provisioning to install Platform 36 and Build Tools 35.0.0; release signature verification uses the installed `apksigner`.
- Added shared `EdgeToEdgeActivity` and `EdgeToEdgeCaptureActivity` base classes. All native screens, including the ZXing QR camera screen, inherit safe system-bar and display-cutout insets on Android 15/16 while retaining existing layouts on older Android versions. App backgrounds continue to draw behind system bars; interactive content is padded into the safe area.
- Hardened the direct-download foreground service for Android 15+: active and queued partial downloads are atomically moved to a resumable paused state on the six-hour `dataSync` timeout, then the service stops immediately. Stale or empty service start requests now clean up their temporary foreground notification.
- Refreshed browser and reading-library asset cache keys to 9.5.44.
- Added a Gradle `preBuild` guard that blocks APK packaging unless all 66 KJV book files are present, preventing an incomplete offline Bible from being shipped by a local build.

## Validation performed on the source ZIP

- `python -m unittest discover -s tests -q` — 401 tests passed
- `python scripts/check_browser_only.py`
- Java syntax audit using `tests/java/JavaSyntaxAudit.java` — 62 source files, zero syntax errors
- XML/HTML/asset integrity checks bundled in the unit suite.

A local Android SDK/Gradle installation is not available in this workspace, so the complete APK build is not claimed as successful. GitHub Actions must pass the Android 16 APK build. Then test the app on Android 15/16 phones and at least one tablet/foldable, including the browser shell, tab switcher, QR scanner, media players, studios, vault, dialogs and keyboard navigation. Confirm the same production signing key is used for release updates.

## Existing content pipeline note

The source ZIP intentionally excludes the full KJV text files. The GitHub Actions workflow downloads and validates all 66 books before building the APK. A local build must first run `python scripts/prepare_kjv.py` with internet access and then `python scripts/check_scripture_assets.py --complete-kjv`; do not distribute an APK if that stage fails.
