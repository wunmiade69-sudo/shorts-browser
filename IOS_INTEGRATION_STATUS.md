# Shorts Browser — iOS integration status

## Product decision

Shorts Browser is one product in one GitHub repository with platform-specific packages: Android APK/AAB and iOS IPA. The iOS target is integrated under `ios/ShortsBrowseriOS/`; it is not a separate companion product. Android source and workflow remain in place.

## Current foundation

- Shared home/search/settings/Reading Library/offline Games HTML/CSS/JS assets copied from Android.
- Stable loopback-only HTTP server for iOS local assets (`127.0.0.1:38471`) to support relative `fetch()` and `localStorage` with same-origin semantics.
- Native iOS SwiftUI shell, WKWebView browser, shared `shorts://` command routing, browsing controls, download/file library, PDFKit, Quick Look and AVKit previews.
- Learning Mode with narrow HTTPS origin allowlists, on-demand camera/microphone permission, Core Location bridge, iOS audio routing, PDF downloads and network diagnostics.
- Separate GitHub Actions macOS Xcode Simulator build/test workflow.

## Not yet full parity

iOS still needs native implementations and device validation for tab/session restoration, private browsing/Vault, nearby transfer, storage cleaner, tracker-filter parity, Wi-Fi-only/resumable download policies, update/default-browser handling, native Media Studio/Video Studio, and provider-approved OAuth callback integration. No unsupported feature is silently presented as active.

## LAMP status

`https://lamp.wususoft.net/student/` remains an unconfirmed candidate, not verified as the exact LASU system. No real student credentials should be entered until the institution/provider confirms the URL. Actual face verification, WebRTC microphone/live-class audio, speaker routing, attendance location, PDF signing and Google OAuth callback require tests with the exact portal and a physical iPhone.

## Validation performed in the preparation workspace

- Full existing Python regression suite plus iOS integration tests: 522 tests passed, including 16 iOS integration checks.
- iOS source syntax parsing and local LAMP host/permission policy sanity checks passed. HTTPS-only subframe navigation policy and location-watch cleanup on close are covered by integration checks.
- Android/iOS shared browser asset parity passed.
- Android JavaScript syntax and browser consistency checks passed.

No Xcode build or physical iPhone test has been run in this Linux workspace. GitHub Actions on macOS must confirm actual iOS SDK compilation. A signed IPA requires Apple Developer signing and provisioning.
