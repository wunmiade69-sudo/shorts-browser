# Shorts Browser v9.5.19 — QR resource compiler hotfix

The GitHub Actions Gradle compile log reported two `cannot find symbol` errors in `ShortsQrCaptureActivity.java`: `R.layout.zxing_capture` and `R.id.zxing_barcode_scanner`.

Cause: These scanner resources belong to the ZXing Android Embedded library namespace, `com.google.zxing.client.android.R`, rather than the application namespace `com.shorts.downloader.R` (non-transitive R).

Fix: Qualify the two library resource references in the custom portrait scanner. Preserve the application's own `R.drawable.ic_nav_back` resource, all scanner UI code, and the existing package/version/signing configuration.

Added `tests/test_v9519_qr_resources_compile_hotfix.py` and updated `tests/test_v9519_scanner_media_refresh.py` to verify the correct resource ownership before GitHub compilation.

Run checks from the repository root:

```sh
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
```

Then push to GitHub and check the `Assemble debug APK (no Node.js)` step. This source package has not been compiled with Android Gradle or tested on a physical phone in this environment.
