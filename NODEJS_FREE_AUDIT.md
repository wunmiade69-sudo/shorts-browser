# Node.js-free build audit — Shorts Browser 8.2.0

Build verification: 2026-10-18. The app uses Android Java and bundled HTML/CSS/JavaScript. Browser JavaScript runs in Android WebView, **not** in Node.js. The app and its CI instructions require no Node.js, npm, npx, or local server.

The Android build uses JDK 17, Gradle 8.9, Android Gradle Plugin 8.5.2, Android SDK 34, AndroidX WebKit and AndroidX DocumentFile. Android SDK command-line tools are installed by `scripts/install_android_sdk.sh` with an absolute `sdkmanager` path; no runner-installed `sdkmanager` assumption remains.

Validation: Python regression tests, mock Android SDK command-line bootstrap, Java playback-math tests, browser document ID checks, SVG/XML parsing, manifest checks, Bash syntax. A real Gradle APK build still needs GitHub Actions / an Android SDK environment. External GitHub Actions themselves may execute their own JavaScript internals, but the application project does not depend on Node.js.
