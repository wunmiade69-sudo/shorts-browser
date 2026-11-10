# Shorts Browser Android + iOS v0.2.2 — iOS app executable bundle fix

This update fixes the iOS Simulator installation error:

`missing or invalid CFBundleExecutable in its Info.plist`

## What changed

- Added `CFBundleExecutable = $(EXECUTABLE_NAME)` to the custom iOS app Info.plist.
- Set `PRODUCT_NAME` and `EXECUTABLE_NAME` explicitly to `ShortsBrowser` in XcodeGen.
- Added `Scripts/verify_app_bundle.py` to inspect the built `.app` Info.plist and confirm the declared executable exists and has executable permissions.
- Added a CI verification step between the simulator build and XCTest.
- Build and tests now share the same DerivedData directory, so the unit-test host uses the app just built.
- Android source, package ID, version `9.5.57` / code `82`, and Android workflow remain unchanged.

## Install into the existing Termux repository

Download the ZIP and checksum to Android Downloads, then:

```bash
termux-setup-storage
cd ~/storage/downloads
sha256sum -c Shorts_Browser_Android_iOS_Integrated_v0_2_2_APP_EXECUTABLE_FIX.zip.sha256
cd ~/shorts-project
cp -a shorts_upgraded "shorts_backup_ios_bundlefix_$(date +%Y%m%d_%H%M%S)"
unzip -o ~/storage/downloads/Shorts_Browser_Android_iOS_Integrated_v0_2_2_APP_EXECUTABLE_FIX.zip -d ~/shorts-project
cd ~/shorts-project/shorts_upgraded
```

## Validate and push

```bash
python -m unittest tests.test_ios_product_integration -v
python -m unittest discover -s tests -q
node --check android/app/src/main/assets/browser.js
python scripts/check_browser_only.py
scripts/sync_ios_browser_assets.sh --check
git status --short
git add -A
git commit -m "Fix iOS app executable metadata for simulator installation"
git push origin HEAD:main
```

Do not force-push. The full suite in the prepared source passed 524 tests.

## Verify on GitHub Actions

Open the `Build Shorts Browser iOS` workflow. It should:

1. Generate the Xcode project.
2. Confirm `TEST_HOST` and `BUNDLE_LOADER` resolve to `ShortsBrowser.app/ShortsBrowser`.
3. Build the Simulator app.
4. Run `verify_app_bundle.py` against the built `.app` to confirm `CFBundleExecutable` resolves to an executable file.
5. Run XCTest using the same DerivedData path.

This source package is not itself a signed IPA. The final simulator installation and XCTest must be confirmed by the macOS GitHub Actions run. TestFlight/App Store distribution still requires Apple signing and provisioning.
