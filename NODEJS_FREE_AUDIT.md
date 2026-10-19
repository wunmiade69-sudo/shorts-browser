# Node.js-free build audit — Shorts Browser 8.8.0

The app uses Android Java, Android WebView, and bundled HTML/CSS/JavaScript. WebView JavaScript executes in the app's browser engine, **not** in Node.js. APK compilation runs on JDK 17, Gradle 8.9 and Android SDK 34 with AndroidX WebKit/DocumentFile.

The project's GitHub Actions workflow does not invoke node/npm/npx, require a package manifest, or start a local Node.js server. The Android command-line tools are provisioned by `scripts/install_android_sdk.sh`. GitHub and Gradle third-party actions may use their own runtimes internally; the application does not require a Node.js development toolchain.

The obsolete migration helper that could delete tests has been removed. Static dependency checks run in `python scripts/check_browser_only.py` and the unit-test suite.

**Pending:** The full Android APK build and real-device tests are performed through GitHub Actions and on the target phone, not by these offline tests.
