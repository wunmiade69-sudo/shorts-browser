# Shorts Browser Android + iOS integration — CI fix 0.2.1

## Resolved issue

GitHub Actions failed in `xcodebuild test` with:

`Could not find test host for ShortsBrowserIOSTests`

XcodeGen's app target is named `ShortsBrowseriOS`, but its configured `PRODUCT_NAME` is `ShortsBrowser`. The test target was resolving `TEST_HOST` to `ShortsBrowseriOS.app/ShortsBrowseriOS`, which is not the built product path.

## Fix

The unit-test target now explicitly sets:

- `TEST_HOST = $(BUILT_PRODUCTS_DIR)/ShortsBrowser.app/ShortsBrowser`
- `BUNDLE_LOADER = $(TEST_HOST)`

The app's product name, display name, bundle identifier, Android project and release identity are unchanged. The iOS app remains part of the existing Shorts Browser repository; this does not create another product.

## Verification

Repository regression tests verify that the test host matches the app product name. Source-level checks and Swift parsing run locally where available. The decisive confirmation is the next macOS GitHub Actions `xcodebuild test` run.
