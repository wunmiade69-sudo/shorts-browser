# Install the iOS test-host CI fix v0.2.1

This is a build-configuration correction inside the existing Shorts Browser repository. It does not create a second app and does not change Android package/version metadata.

## Android / Termux

Download `Shorts_Browser_Android_iOS_Integrated_v0_2_1_TEST_HOST_FIX.zip` and its `.sha256` file into Android Downloads, then run:

```bash
cd ~/storage/downloads
sha256sum -c Shorts_Browser_Android_iOS_Integrated_v0_2_1_TEST_HOST_FIX.zip.sha256
cd ~/shorts-project
cp -a shorts_upgraded "shorts_backup_test_host_fix_$(date +%Y%m%d_%H%M%S)"
unzip -o ~/storage/downloads/Shorts_Browser_Android_iOS_Integrated_v0_2_1_TEST_HOST_FIX.zip -d ~/shorts-project
cd ~/shorts-project/shorts_upgraded
python -m unittest tests.test_ios_product_integration -v
python -m unittest discover -s tests -q
node --check android/app/src/main/assets/browser.js
python scripts/check_browser_only.py
bash ios/ShortsBrowseriOS/Scripts/validate-source.sh
git add -A
git commit -m "Fix iOS unit test host product path"
git push origin HEAD:main
```

Do not force-push. If the commit command says there is nothing to commit, inspect `git status` and the current branch before proceeding.

## What the fix changes

The iOS app target is called `ShortsBrowseriOS`, but its `PRODUCT_NAME` is `ShortsBrowser`. The unit-test target now explicitly uses:

- `TEST_HOST = $(BUILT_PRODUCTS_DIR)/ShortsBrowser.app/ShortsBrowser`
- `BUNDLE_LOADER = $(TEST_HOST)`

The macOS iOS workflow verifies these resolved settings with `xcodebuild -showBuildSettings` before invoking `xcodebuild test`.

## Expected next check

Open GitHub Actions and inspect **Build Shorts Browser iOS**. The new “Verify unit-test host resolves to the app executable” step should pass, then Xcode should continue into the simulator build and tests. This Linux workspace cannot execute Xcode itself; the macOS Actions run is the final confirmation.
