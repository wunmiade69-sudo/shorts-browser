# Shorts Browser — integrated iOS target

This is **not a second product**. It is the iOS platform target for the existing Shorts Browser repository. Android remains under `android/`; iOS is under `ios/ShortsBrowseriOS/`. Both platform builds belong to one Shorts Browser product. They use the same app name, shared browser HTML/CSS/JavaScript and backend contracts, while packaging separate Android APK/AAB and iOS IPA binaries.

## Shared UI asset ownership

The Android asset directory remains the canonical source:

`android/app/src/main/assets/`

The iOS resource copy is generated at:

`ios/ShortsBrowseriOS/BrowserAssets/`

After changing browser HTML, CSS, JavaScript, reading or game assets, run from the repository root:

```bash
scripts/sync_ios_browser_assets.sh
```

CI checks the synced copy. Do not edit the mirrored iOS files directly; edit the Android-owned source, then sync.

## Shared local browser origin on iOS

The iOS target serves app-owned HTML/CSS/JavaScript/JSON through a small HTTP server bound only to `127.0.0.1:38471` using Network.framework. This is intentional: the shared Reading Library uses relative JavaScript `fetch()` calls for offline book data and the browser stores preferences in `localStorage`. A custom URL scheme or independent `file://` pages would not provide the same interoperable HTTP origin behaviour. The listener uses `requiredLocalEndpoint` and `acceptLocalOnly`, serves only files inside the bundled `BrowserAssets` directory, rejects traversal and symlink escapes, allows only GET/HEAD, and is stopped when the WebView is dismantled. It is not advertised with Bonjour or exposed to Wi-Fi/cellular interfaces.

## Current iOS integration

- Loads the same `browser.html`, `browser.css`, `browser.js`, Reading Library and existing offline Games web assets.
- Handles the shared `shorts://` command scheme for home, search, game page, reading page, download/library and supported native routes.
- Opens ordinary HTTP/HTTPS pages in a native `WKWebView` browser shell with address, back, forward, reload and home controls.
- Downloads supported WebKit attachments into `Documents/ShortsDownloads`; exposes local files in an iOS library with PDFKit, Quick Look and AVKit previews.
- Provides Learning Mode as a native sheet with a separate, origin-restricted `WKWebView`.
- Uses on-demand camera/microphone permission prompts for explicitly allowlisted learning portal origins; the class audio session is configured only when that origin requests media capture.
- Uses a narrow Core Location bridge only for explicitly allowlisted learning origins; it requests location only after the portal calls `navigator.geolocation`.
- Includes network diagnostics and the existing native PDF preview.

## Platform parity status

The iOS target is integrated into this same repository and product as a first integration milestone, not yet full feature parity. Android-only features such as Private Vault, nearby file transfer, storage cleaner, Media Studio, Android app update management, and Android default-browser flows are shown as unavailable on iOS instead of silently failing. Dedicated iOS equivalents will be built in later milestones. The Android app code and APK workflow are not replaced by this target.

## LAMP portal configuration warning

The current URL `https://lamp.wususoft.net/student/` is a **candidate only**. It is not confirmed to be the exact LASU portal used by the user. Do not use real student credentials until the institution or portal provider confirms the official domain. The `trustedHosts`, `mediaCaptureHosts`, and `locationHosts` allowlists must be updated only with hostnames verified by the portal operator. Media and location permissions are restricted to exact configured hosts over HTTPS.

WKWebView uses Apple's WebKit engine. It does not become Chrome/Chromium on iPhone. If the LAMP service relies on Android APK-only native APIs or browser behavior unsupported by WebKit, the portal provider must supply an iOS-compatible web implementation or official iOS app integration.

## Web browsing and App Transport Security

The WebView ATS exception is limited to web content (`NSAllowsArbitraryLoadsInWebContent`) so a browser can open user-requested HTTP websites as well as HTTPS websites. It does not turn off ATS for `URLSession` backend/API traffic, and the app does not override TLS certificate validation or permit invalid certificates. App Store submission must include a clear browser-use justification for this web-content exception. The loopback static asset server is separately limited to `127.0.0.1`.

## Build on macOS

Requirements: macOS, Xcode 16 or newer, XcodeGen, and an available iOS Simulator runtime.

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

The GitHub Actions workflow `.github/workflows/ios.yml` runs the simulator build and unit tests on macOS. An installable IPA requires Apple Developer signing, provisioning and distribution setup. This Linux workspace cannot run Xcode or claim a device-tested IPA.

## Required real iPhone validation

1. Confirm the exact LAMP domain with LASU or its portal provider.
2. Test sign-in with an authorised test account.
3. Join a live class and test lecturer audio through speaker and headphones.
4. Test microphone capture and camera face-verification flow.
5. Verify location attendance, approximate/precise accuracy and denial handling.
6. Upload a document or photo through an HTML file input; iOS WebKit uses the system file picker.
7. Download a PDF, preview it through PDFKit and test any required signing flow.
8. Verify Google sign-in only if the portal supports a system-compatible OAuth callback. Do not embed Google OAuth in WKWebView.
9. Test poor network, reconnect, background/foreground, rotation, session expiry and memory pressure.
10. Run the existing Android APK regression suite after shared browser asset changes.


## Downloading the iOS Simulator artifact

The iOS workflow uploads `shorts-browser-ios-simulator` (a ZIP containing the unsigned Simulator `.app`) and `shorts-browser-ios-test-results` (`.xcresult`, when generated). See `IOS_ARTIFACT_DOWNLOAD_GUIDE.md` for download instructions. The Simulator artifact is not installable on a physical iPhone; an IPA requires Apple signing and provisioning.


## Downloading the iOS Simulator artifact

The iOS workflow uploads `shorts-browser-ios-simulator` (a ZIP containing the unsigned Simulator `.app`) and `shorts-browser-ios-test-results` (`.xcresult`, when generated). See `IOS_ARTIFACT_DOWNLOAD_GUIDE.md` for download instructions. The Simulator artifact is not installable on a physical iPhone; an IPA requires Apple signing and provisioning.
