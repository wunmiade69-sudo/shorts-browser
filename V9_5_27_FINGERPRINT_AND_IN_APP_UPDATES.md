# Shorts Browser v9.5.27 — fingerprint diagnostics and in-app updating

## Added

- **Check & update:** one primary action checks the latest public stable GitHub Release. When a compatible newer release exists, the app downloads the trusted APK automatically and opens Android's package installer. A failed download exposes a retry control.
- **Installer safeguards:** source URL remains restricted to the configured public release repository; Android's unknown-source permission and normal installation confirmation are retained. The app does not silently install an APK.
- **Fingerprint compatibility check:** Private Vault settings show Android API/release, secure screen-lock state, fingerprint sensor detection, enrolled fingerprint state, and whether the vault has a saved fingerprint wrapper.
- **Actionable biometric failures:** native fingerprint error code/text and setup phase/error type help identify enrollment or vendor Keystore problems. No fingerprint image/template or vault secret is accessed or exported by diagnostics.
- **Version:** `9.5.27`, `versionCode 52`.

## Signing requirement

Android permits an APK update in place only when the app ID matches, the signer matches (or has valid proof-of-rotation), and the new version code is not lower. The source workflow can produce debug artifacts without any stable signing secrets; those artifacts are for testing and may not update older APKs. The in-app release updater checks a public stable release feed, so production release signing and publication must be configured separately.

If the installed application is a temporary-key debug build, a one-time migration to a permanent release key may be necessary. Do not uninstall before backing up and verifying the encrypted Private Vault backup and recovery password. After the permanent signed release is installed, normal updates can occur over the existing app with Android confirmation, without uninstalling it each time.

## Fingerprint limitations

The change adds compatibility diagnostics and preserves cryptographic fingerprint authentication. It does not weaken the vault by allowing a fingerprint prompt alone to unlock an unprotected master key. Older phones can expose a fingerprint sensor but still fail Android Keystore cryptographic authorization due to OEM firmware. On such a device, the PIN remains the supported fallback until the reported error can be evaluated on-device.

## Validation

- `python -m unittest discover -s tests -q`: **312 passed**.
- `python scripts/check_browser_only.py`: passed.
- `python scripts/check_scripture_assets.py`: reports 114 Quran surahs / 6,236 ayahs, but 0/66 full KJV text files in this local source archive. GitHub Actions prepares and validates the complete KJV corpus before APK assembly.
- A full Gradle APK build and physical-device fingerprint/update testing were not performed in this workspace.
