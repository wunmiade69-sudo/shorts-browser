# Shorts Browser cross-platform integration and CI

This is one Shorts Browser product with two native platform builds in the same repository. Android remains under `android/`; the iOS target lives under `ios/ShortsBrowseriOS/`. Do not create or publish a separate Learning Mode product.

## Shared UI assets

Android's existing `android/app/src/main/assets/` remains the canonical source for shared HTML, CSS, JavaScript and static browser content. After changing those files, run:

```bash
scripts/sync_ios_browser_assets.sh
scripts/sync_ios_browser_assets.sh --check
```

The iOS host serves bundled shared assets from a loopback-only HTTP origin at `127.0.0.1:38471`. This gives HTML pages a stable same-origin context for relative JSON `fetch()` calls and `localStorage` while preventing the listener from binding to Wi-Fi or cellular interfaces.

## iOS build

Requirements: macOS, Xcode 16 or newer, XcodeGen and an iOS Simulator runtime.

```bash
cd ios/ShortsBrowseriOS
xcodegen generate
xcodebuild -project ShortsBrowseriOS.xcodeproj -scheme ShortsBrowseriOS -sdk iphonesimulator CODE_SIGNING_ALLOWED=NO build
xcodebuild test -project ShortsBrowseriOS.xcodeproj -scheme ShortsBrowseriOS -destination 'platform=iOS Simulator,name=iPhone 16' CODE_SIGNING_ALLOWED=NO
```

The GitHub Actions workflow builds and tests the iOS Simulator target on macOS. The unit-test target explicitly uses `$(BUILT_PRODUCTS_DIR)/ShortsBrowser.app/ShortsBrowser` as `TEST_HOST`, matching the app target's `PRODUCT_NAME: ShortsBrowser`; the Xcode target and scheme name (`ShortsBrowseriOS`) are not the built app executable name. `BUNDLE_LOADER` is set to `$(TEST_HOST)`. CI runs `xcodebuild -showBuildSettings` and checks that both values resolve to the same built app executable before running unit tests. This prevents Xcode from looking for a non-existent `ShortsBrowseriOS.app/ShortsBrowseriOS` test host.

A signed IPA for TestFlight or the App Store additionally requires an Apple Developer account, a registered App ID, signing certificates and provisioning.

## Current iOS parity status

The iOS target shares the home, search, settings, Reading Library and offline-game web assets and includes native browser navigation, downloads/file previews and the first Learning Mode bridge. Android-only native features are not silently simulated; the app marks features not yet ported. Full parity is still a staged effort and requires device testing.

## LAMP caution

`https://lamp.wususoft.net/student/` is only a candidate portal address discovered from public pages; it is not confirmed as the exact LASU portal used by the app owner. Do not enter real credentials until the domain is confirmed. iOS WKWebView uses WebKit, not Android Chromium. Native camera, microphone, audio, location and PDF handling cannot make an Android-only APK or WebKit-incompatible web page work on iPhone without support from the portal operator.
