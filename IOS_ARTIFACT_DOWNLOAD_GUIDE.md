# Downloading Shorts Browser iOS build artifacts

The iOS workflow uploads two artifacts after the Simulator build/test job runs:

- **`shorts-browser-ios-simulator`** — a ZIP containing `ShortsBrowser.app` built for the iOS Simulator. This is for Simulator testing only. It cannot be installed on a physical iPhone.
- **`shorts-browser-ios-test-results`** — the Xcode `.xcresult` diagnostic bundle, when generated.

## Download from GitHub Actions

1. Open the Shorts Browser repository on GitHub.
2. Select **Actions** and open the successful **Build Shorts Browser iOS** run.
3. Scroll to the bottom of the run summary.
4. Under **Artifacts**, select `shorts-browser-ios-simulator` to download the ZIP.
5. Extract it on a Mac and open `ShortsBrowser.app` in the iOS Simulator, or use the Xcode project to install/run it in Simulator.

The test result bundle can be downloaded separately for diagnostics.

## Important: Simulator build vs. iPhone IPA

The Simulator ZIP is not an IPA and cannot be installed on an ordinary iPhone. A physical-device IPA requires an iOS device build, an Apple Developer Team, signing certificate, provisioning profile and an export step. Those signing secrets must be stored in GitHub Actions secrets; never commit certificates, private keys, provisioning profiles or API secrets to the repository.

The workflow intentionally does not generate a fake or unsigned IPA. Until signing is configured, it only uploads the unsigned Simulator build and XCTest diagnostics.
