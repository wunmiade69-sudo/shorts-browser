# Shorts Browser — integrated iOS platform target

**Product:** Shorts Browser (same product as the Android APK/AAB)  
**Current shared release identity:** 9.5.57 / build 82  
**Minimum iOS:** 16.0  
**Architecture:** SwiftUI native host + shared Android-owned HTML/CSS/JavaScript + native iOS adapters  
**Status:** Integrated source foundation. Xcode/macOS build and physical iPhone validation are still required.

This is **not a second app or a separate Learning Mode product**. It is the iOS build target inside the existing Shorts Browser repository. Android remains under `android/`; iOS remains under `ios/ShortsBrowseriOS/`. Both builds keep the same product name, app identity string and shared browser experience, but Apple and Android require different installable binaries (IPA versus APK/AAB).

## Shared interface

The Android assets in `android/app/src/main/assets/` remain the canonical shared UI source. The iOS resource copy is `BrowserAssets/` and is updated with:

```bash
scripts/sync_ios_browser_assets.sh
scripts/sync_ios_browser_assets.sh --check
```

The iOS host uses the same browser home, search/settings panels, Reading Library pages and bundled offline Games pages. The native Swift adapter handles the shared `shorts://` actions supported in this milestone.

## Local asset origin

The iOS host serves bundled assets from `http://127.0.0.1:38471/` using Network.framework. The server binds only to loopback, sets `acceptLocalOnly`, serves files strictly inside the bundled `BrowserAssets` folder, rejects traversal/symlink escapes and only accepts GET/HEAD. This stable same-origin HTTP endpoint preserves the shared Reading Library's relative JSON `fetch()` calls and the browser UI's `localStorage` across local pages. It is not advertised on the LAN, and it is stopped when the browser WebView is removed.

## Initial iOS capability coverage

- Shared browser home/search/settings/Reading Library/offline-game web assets.
- Basic external HTTP/HTTPS browsing in WKWebView, browser controls and the shared `shorts://` native command adapter.
- Supported downloads to `Documents/ShortsDownloads`, with PDFKit, Quick Look and AVKit previews.
- Learning Mode in a separate WebKit view, with HTTPS origin allowlisting.
- Camera/microphone permission requests only when an allowlisted learning origin requests media capture.
- Core Location bridge only after an allowlisted learning origin calls browser geolocation; no background location.
- Native speaker/headphone audio routing, network diagnostics and website data controls.

## Known iOS parity gaps

This is the first integration milestone, not complete Android/iOS feature parity. Native iOS implementations are still needed for the full multi-tab/session manager, private browsing and Private Vault, nearby sharing, storage cleaner, Android update management, default-browser handoff, tracker-filter controls, full download resume/retry manager, Media Studio/Video Studio parity, and fully integrated native OAuth callback. Buttons that do not have a real iOS implementation report that status rather than pretending the feature is active. Existing Android functionality and its build workflow are preserved.

## LAMP compatibility gate

`https://lamp.wususoft.net/student/` is a **candidate only**, not a confirmed LASU endpoint. Do not enter real student credentials until LASU or the portal provider confirms the exact domain. Add camera/media/location hosts to the allowlist only after confirming the actual hosts used by live classes and face verification.

WKWebView uses Apple's WebKit engine; it is not Chrome/Chromium. The iPhone implementation can provide native camera, microphone, speaker audio, location and PDF/file integration to an iOS-compatible web portal. It cannot run an Android-only APK or repair a web portal that is fundamentally incompatible with WebKit. The portal owner may need to provide an iOS-compatible website or supported authentication/media integration.

## Build and test on macOS

Requirements: macOS, Xcode 16 or newer, XcodeGen and an iOS Simulator runtime.

```bash
scripts/sync_ios_browser_assets.sh
cd ios/ShortsBrowseriOS
brew install xcodegen
xcodegen generate
xcodebuild -project ShortsBrowseriOS.xcodeproj \
  -scheme ShortsBrowseriOS \
  -sdk iphonesimulator \
  -configuration Debug CODE_SIGNING_ALLOWED=NO build
xcodebuild test -project ShortsBrowseriOS.xcodeproj \
  -scheme ShortsBrowseriOS \
  -destination 'platform=iOS Simulator,name=iPhone 16' \
  CODE_SIGNING_ALLOWED=NO
```

GitHub Actions runs a separate macOS iOS Simulator build/test workflow in `.github/workflows/ios.yml`. A signed IPA for TestFlight/App Store distribution additionally requires an Apple Developer Team, registered App ID, signing certificates and provisioning. This Linux build workspace cannot compile with Xcode or claim a physical-device-tested iOS app.


## iOS Simulator test host configuration

The app target is named `ShortsBrowseriOS` in XcodeGen but builds an application product named `ShortsBrowser` (`PRODUCT_NAME`). The unit-test target therefore sets `TEST_HOST` to `$(BUILT_PRODUCTS_DIR)/ShortsBrowser.app/ShortsBrowser` and `BUNDLE_LOADER` to `$(TEST_HOST)`. Do not change this to the Xcode target name unless the app `PRODUCT_NAME` is changed at the same time.


## CI test-host guard

The macOS workflow checks the generated Xcode build settings for `TEST_HOST` and `BUNDLE_LOADER` before compiling and testing. Both must resolve to `ShortsBrowser.app/ShortsBrowser`, which matches the app target's configured product name. This turns a future target/product-name mismatch into an explicit CI configuration failure before `xcodebuild test`.


## Downloading the iOS Simulator artifact

The iOS workflow uploads `shorts-browser-ios-simulator` (a ZIP containing the unsigned Simulator `.app`) and `shorts-browser-ios-test-results` (`.xcresult`, when generated). See `IOS_ARTIFACT_DOWNLOAD_GUIDE.md` for download instructions. The Simulator artifact is not installable on a physical iPhone; an IPA requires Apple signing and provisioning.


## Downloading the iOS Simulator artifact

The iOS workflow uploads `shorts-browser-ios-simulator` (a ZIP containing the unsigned Simulator `.app`) and `shorts-browser-ios-test-results` (`.xcresult`, when generated). See `IOS_ARTIFACT_DOWNLOAD_GUIDE.md` for download instructions. The Simulator artifact is not installable on a physical iPhone; an IPA requires Apple signing and provisioning.
