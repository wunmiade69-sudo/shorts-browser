# iOS CI fix v0.2.2 — CFBundleExecutable

The simulator reported `missing or invalid CFBundleExecutable in its Info.plist` when installing the built app. The iOS target uses a custom Info.plist (`GENERATE_INFOPLIST_FILE: NO`), but that plist omitted `CFBundleExecutable`.

The fix explicitly declares `CFBundleExecutable = $(EXECUTABLE_NAME)` and sets `EXECUTABLE_NAME: ShortsBrowser` to match `PRODUCT_NAME`, the app bundle name and test-host path. A portable Python verifier now inspects the generated app bundle and confirms that the declared executable exists, is executable, and that the bundle ID/package type are correct.

The iOS CI builds and tests using the same DerivedData directory. The Android workflow, Android package identity and version `9.5.57` / `82` are unchanged.

Portable validation: 524 repository tests passed, including 18 iOS integration checks; the app-bundle verifier passed against a generated fixture; browser consistency, JavaScript syntax and shared asset checks passed. Xcode Simulator validation must still be run by GitHub Actions on macOS.
