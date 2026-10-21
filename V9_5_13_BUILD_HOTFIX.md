# v9.5.13 Android build hotfix

## Failure and fix

The v9.5.13 Android APK build can fail compiling MainActivity.java because its download-category switch used an undeclared `currentType[0]` variable. That assignment was unused by the filtering logic and has been removed.

When switching between All / Videos / Music / Files, the selector now clears every previous checkbox before updating Select all. Previously a selected item in a hidden category could remain checked.

The Android version remains 9.5.13 / versionCode 38 because the original v9.5.13 update failed to compile, and this patch is intended to replace its source without requiring a new version bump.

## Verification limits

The Python regression tests and Java syntax audit are source checks, not an Android SDK Gradle build. GitHub Actions must run `Assemble debug APK (no Node.js)` successfully before treating this as a compiled fix. If the new run still fails, export the actual `:app:compileDebugJavaWithJavac` error using `gh run view --log-failed` and provide that output for another targeted correction.

Do not uninstall the app or clear private vault data; use the same signing key to install an update over the current app.
