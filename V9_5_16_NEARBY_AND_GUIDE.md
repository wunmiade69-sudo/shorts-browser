# Shorts Browser v9.5.16 — Nearby Transfer + Animated Guide

## What was added

1. **Nearby Transfer**, linked from Home, Settings, and the browser menu. Choose up to 100 files in Android's system file picker, then select **Quick Share** in the Android share chooser. Android handles the nearby connection, device consent, encrypted transport, progress, and where received files are stored. Users can also select a different app supported by the Android sharing panel.
2. **Receiving guide** that shows how to open Quick Share from Android Quick Settings, choose device visibility, and verify the sender before accepting.
3. **Six-step animated app Guide** with step counter, motion-safe illustrations, swipe on the illustration, and links via the existing Guide button and **Settings → Help & what's new**. Includes browsing, supported video/music/file downloads, file actions, all eight offline games, nearby sharing and privacy.
4. Updated package `versionCode 41` and `versionName 9.5.16`. No Node.js, runtime asset downloads, or new broad storage permissions.

## Scope limitations

**This is an Android Quick Share integration, not a custom proprietary wireless file-transfer stack.** Quick Share must be present and supported by the phones. Android owns the receiver visibility screen, connection, transfer progress, and completion messages; these are *not* embedded in Shorts Browser. Not all Android devices support Quick Share. It is not a QR-code pairing transfer or encrypted whole-device migration yet. The app never automatically exposes, scans, or transfers Private Vault content; vault migration requires separate design and recovery verification. Quick Share can work without mobile data between nearby devices, though device/network support varies.

No ads, sponsored games, or pretend sponsorship are included. Those can come in a clearly marked, separate section later.

## Testing checklist on your phone

- Start v9.5.16 and swipe through the six Guide pages. Finish and reopen from Settings. Test both light and dark themes and font scaling.
- Home → Nearby Transfer → Choose files to send → select one photo and one video → choose Quick Share from Android's sharing panel; check the receiver's confirmation, progress, and file integrity. Verify file paths on recipient using Android Files.
- Repeat for one file, multiple files, large video, and Cancel. Verify no file is shared if you cancel the picker or share sheet.
- Verify Quick Share is unavailable gracefully on phones without compatible sharing apps. The Android chooser may offer alternatives.
- Confirm Private Vault, fingerprint/PIN, game progress, downloads, browser tabs, and the eight offline games still work.
- Do not uninstall or clear data. Install with the same signing certificate as the existing APK. Use your verified Private Vault backup beforehand.

## Build

From repo root:

```sh
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
# push to the existing private GitHub repo to use its Android build workflow
```

**Validation limits:** Python source tests and Java parsing do not equal an APK build or two-phone transfer test. The real APK build, device pairing and recipient integrity check remain manual steps.
