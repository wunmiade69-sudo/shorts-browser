# Shorts Browser v9.5.17 — QR scanner Java build hotfix

## GitHub failure addressed

The failed GitHub Actions run `39580752072` reported six Java `cannot find symbol` errors in `NearbyTransferActivity.java`. Two scanner classes were imported from the wrong package.

Correct imports:

```java
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;
```

The project already declares `com.journeyapps:zxing-android-embedded:4.3.0` in `android/app/build.gradle`, so this hotfix changes only the two imports and adds two source regression tests. Other app functionality, application ID, signing setup and version code are untouched.

## Validation and limitations

- Python source regression suite and `scripts/check_browser_only.py` must pass before pushing.
- This source ZIP has not been compiled into an Android APK here. GitHub Actions must verify `:app:assembleDebug` succeeds.
- A successful build is not a substitute for Android QR scanning or two-phone file transfer tests.

## Install

Extract into a temporary folder, then copy `shorts_upgraded/.` into the root of your **existing** Shorts Browser Git repository without deleting `.git`, commit and push. Do not uninstall your existing Android APK or clear the Private Vault.
