# Shorts Browser — Android + iOS integration guide

This ZIP overlays the integrated source into the existing `shorts-project/shorts_upgraded` folder. It does not contain `.git`, so your existing Git history and remote remain intact. Back up the folder before extracting.

## 1. Download and verify

Download `Shorts_Browser_Android_iOS_Integrated_v0_2_0.zip` and its `.sha256` file into Android Downloads.

In Termux:

```bash
termux-setup-storage
cd ~/storage/downloads
sha256sum -c Shorts_Browser_Android_iOS_Integrated_v0_2_0.zip.sha256
```

Do not continue unless the result is `OK`.

## 2. Back up and overlay into the existing repository

```bash
cd ~/shorts-project
cp -a shorts_upgraded "shorts_backup_before_ios_$(date +%Y%m%d_%H%M%S)"
unzip -o ~/storage/downloads/Shorts_Browser_Android_iOS_Integrated_v0_2_0.zip -d ~/shorts-project
cd ~/shorts-project/shorts_upgraded
```

The ZIP has a top-level `shorts_upgraded/` directory. It overlays the existing source while leaving your `.git/` directory alone.

## 3. Verify shared assets and Android source

```bash
scripts/sync_ios_browser_assets.sh --check
python -m unittest tests.test_ios_product_integration -v
python -m unittest discover -s tests -q
node --check android/app/src/main/assets/browser.js
python scripts/check_browser_only.py
```

The full Python regression suite in this prepared source passed 522 tests (including 16 iOS integration checks). Your Termux environment may not have `swiftc`, Xcode or the iOS SDK; the Swift source parser/Xcode build runs in the macOS GitHub Actions workflow, not in Android Termux.

## 4. Commit and push to the existing GitHub repository

First inspect status and remote:

```bash
git status --short
git remote -v
```

Confirm `origin` still points to:

`https://github.com/wunmiade69-sudo/shorts-browser.git`

Then:

```bash
git add -A
git commit -m "Integrate iOS target into Shorts Browser product"
git push origin HEAD:main
```

Do not use `git push --force`. If Git reports a conflict or rejection, stop and share the full output before changing history.

## 5. Check both CI workflows

After pushing, open GitHub → Actions.

- **Build Android Browser** should continue to build the existing Android APK workflow.
- **Build Shorts Browser iOS** runs on macOS, prepares the shared offline reading assets, syncs the browser assets, generates the Xcode project with XcodeGen, builds the iOS Simulator app and runs XCTest.

A Simulator build is not an installable signed IPA. TestFlight/App Store distribution requires Apple Developer signing and provisioning. The current iOS workflow does not publish an IPA.

## 6. Important status and limits

- This is one Shorts Browser product and one GitHub repository, with Android and iOS build targets. An Android APK cannot be installed on iPhone; Apple requires an IPA.
- Android Java source, package identity `com.shorts.downloader`, version `9.5.57` / versionCode `82`, and the Android workflow are preserved.
- The iOS target reuses the Android-owned browser HTML/CSS/JavaScript assets. Run the asset sync script after changing shared assets. Learning Mode stops outstanding location watches when it closes and restricts embedded frames to HTTPS/about navigation.
- iOS is an initial integration milestone, not yet full feature parity. The iOS README lists remaining native ports.
- The LAMP address in configuration is a candidate only. Confirm the exact LASU portal before using real student credentials.
- Camera, microphone and location are requested only in Learning Mode when the configured portal requests them. Real camera/face verification, microphone/live-class audio, location attendance, file upload, PDF signing and OAuth return must be validated on a physical iPhone with the actual portal.
- iOS WKWebView uses WebKit. It cannot run an Android-only APK or become Android Chrome.
- Local machine checks do not replace macOS Xcode compilation or physical iPhone testing.


## iOS simulator bundle validation (v0.2.2)

The iOS app Info.plist explicitly sets `CFBundleExecutable` to `$(EXECUTABLE_NAME)`, and XcodeGen sets both `PRODUCT_NAME` and `EXECUTABLE_NAME` to `ShortsBrowser`. The macOS workflow verifies that the built `ShortsBrowser.app/Info.plist` names an executable that exists and is executable before launching XCTest. Build and test use the same DerivedData directory so the test host resolves to the app that was just built.

If Simulator reports `missing or invalid CFBundleExecutable`, inspect the build artifact's `Info.plist` and confirm the declared executable exists inside the `.app` bundle. Do not change the bundle identifier or deployment target to work around a missing executable key.


## Downloading the iOS Simulator artifact

The iOS workflow uploads `shorts-browser-ios-simulator` (a ZIP containing the unsigned Simulator `.app`) and `shorts-browser-ios-test-results` (`.xcresult`, when generated). See `IOS_ARTIFACT_DOWNLOAD_GUIDE.md` for download instructions. The Simulator artifact is not installable on a physical iPhone; an IPA requires Apple signing and provisioning.


## Downloading the iOS Simulator artifact

The iOS workflow uploads `shorts-browser-ios-simulator` (a ZIP containing the unsigned Simulator `.app`) and `shorts-browser-ios-test-results` (`.xcresult`, when generated). See `IOS_ARTIFACT_DOWNLOAD_GUIDE.md` for download instructions. The Simulator artifact is not installable on a physical iPhone; an IPA requires Apple signing and provisioning.
