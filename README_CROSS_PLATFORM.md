# Shorts Browser — one product, Android and iOS builds

Shorts Browser is one product with platform-specific packages:

- **Android:** APK/AAB from the existing `android/` implementation.
- **iOS:** IPA/TestFlight/App Store build from `ios/ShortsBrowseriOS/`.

Both targets share the Shorts Browser HTML/CSS/JavaScript interface and product identity. Native functionality uses platform-specific adapters: Android APIs on Android, SwiftUI/WebKit/AVFoundation/Core Location/PDFKit on iOS.

The current iOS milestone integrates the shared home/search/settings UI, existing local Reading Library and offline Games assets, normal WebKit browsing, basic downloads/library and LAMP Learning Mode foundations. It is not yet feature-for-feature iOS parity: Android-only vault, nearby sharing, cleaner, Media Studio and updater remain explicitly unavailable on iOS until native equivalents are implemented.

The browser core must stay independent of future Shorts Games/Rewards services. A backend outage must never prevent normal browsing, reading, local games, downloads or video playback.

See `ios/ShortsBrowseriOS/INSTALL_IN_EXISTING_REPO.md` for build steps and known limits.


On iOS, shared bundled browser assets are served through a loopback-only HTTP origin (`127.0.0.1:38471`) so shared pages retain normal same-origin `fetch()` and `localStorage` behaviour. The listener is restricted to loopback and is not exposed to the LAN.
