# Shorts Browser Android + iOS — CI test-host fix v0.2.1

## What failed

The first macOS Xcode workflow successfully generated the iOS project and reached `xcodebuild test`, but failed with:

`Could not find test host for ShortsBrowserIOSTests`

XcodeGen target/scheme name: `ShortsBrowseriOS`

Configured host application product name: `ShortsBrowser`

The generated unit test target had inferred a test host path from the Xcode target name (`ShortsBrowseriOS.app/ShortsBrowseriOS`) rather than the app's actual product name (`ShortsBrowser.app/ShortsBrowser`).

## What changed

In `ios/ShortsBrowseriOS/project.yml`, the unit-test target now explicitly sets:

```yaml
TEST_HOST: "$(BUILT_PRODUCTS_DIR)/ShortsBrowser.app/ShortsBrowser"
BUNDLE_LOADER: "$(TEST_HOST)"
```

The iOS GitHub Actions workflow now verifies the generated `TEST_HOST` and `BUNDLE_LOADER` values using `xcodebuild -showBuildSettings` before running the simulator build and tests.

A repository regression test checks that these settings remain aligned with the app product name.

## What did not change

- Android application source and workflow.
- Android package `com.shorts.downloader`.
- Existing Android release version 9.5.57 / versionCode 82.
- iOS app bundle identifier or product/display name.
- Simulator destination or deployment target.
- Application features or permissions.

## Verification

The repository test suite, Swift source parse/sanity script, Android browser consistency checker, shared asset sync check, YAML parsing, and ZIP integrity checks pass in the current Linux workspace.

This workspace does not contain Xcode or an iOS Simulator, so the decisive confirmation is the next macOS GitHub Actions run. The CI step now explicitly checks the resolved host path before `xcodebuild test`.
