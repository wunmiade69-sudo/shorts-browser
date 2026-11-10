# Shorts Browser iOS CI — app executable bundle fix v0.2.2

## Cause

The iOS app used a custom Info.plist (`GENERATE_INFOPLIST_FILE: NO`) but the plist did not declare `CFBundleExecutable`. Simulator installation therefore rejected the built `.app` bundle even though Xcode had completed the compile/link stage.

## Fix

- Added `CFBundleExecutable = $(EXECUTABLE_NAME)` to the app Info.plist.
- Set XcodeGen `EXECUTABLE_NAME: ShortsBrowser` to match `PRODUCT_NAME` and the test host.
- Added a portable Python CI bundle verifier that checks the resolved executable exists and is executable, and validates the bundle ID/package type.
- Reused the same DerivedData path for build and test.
- Kept the existing Android workflow, Android package ID, release version and deployment target unchanged.

## Validation

Portable repository tests and plist checks can run on Termux/Linux. The definitive simulator install and XCTest result must come from the macOS GitHub Actions workflow.
