# Shorts Browser v8.5.0 — Rotation & Direct Download Compatibility Report

Date: 2026-10-19

## What has been checked

- 20 of 20 Python offline regression tests pass (`python -m unittest discover -s tests -v`).
- Java playback math checks execute through `javac` and `java`; no Node.js dependency is required for these project tests.
- Browser assets, markup IDs, launcher SVG, AndroidX settings, Android SDK installation script, Android manifest and CI workflow checks pass.
- The webpage media scanner was exercised against a simulated page with one .mp4 URL, one extensionless `download` URL, one extensionless HTML video `currentSrc`, a normal watch-page link and a playlist. It found the three candidate direct-media URLs, skipping the other two. This simulation does not verify any remote website.
- The downloader now has multiple file selection, a tracked download list, unique destination names and reported Android `DownloadManager.COLUMN_REASON` failure values.
- Local video rotation remeasures layouts after orientation changes; fullscreen web-video orientation requests are restored after exit.

## What still requires a real Android device / GitHub CI

- **Full Gradle Android APK compilation was not available in this environment.** A successful CI build is required before installation.
- Android device rotation and controls must be tested on portrait (9:16), landscape (16:9), and varied screen sizes.
- Real downloads must be tested using ordinary direct media URLs on a site that permits downloads. A DOM scan cannot access cross-origin iframes, media loaded only into inaccessible script state, blob URLs, DRM, or segmented streaming playlists.
- Some sites may reject Android Download Manager because of session/authentication rules; this version displays errors rather than claiming the file is available.
- CI tests are not a guarantee that the app is production-ready.
