# iOS CI artifact upload — v0.2.3

The iOS GitHub Actions workflow previously built and tested the Simulator target but did not upload a build artifact. It now packages and uploads the built `ShortsBrowser.app` as `shorts-browser-ios-simulator` and uploads the XCTest `.xcresult` bundle as `shorts-browser-ios-test-results` when available.

The Simulator app archive is unsigned and is only for iOS Simulator use. A physical iPhone IPA is not produced until Apple signing and provisioning are configured.
