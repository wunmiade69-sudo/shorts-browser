# Shorts Browser v9.5.37 — Android 15 Video Studio and Fingerprint Fix

## Fixed

- Removed `setBackgroundColor()` from the `TextureView` preview. Android 15 throws `UnsupportedOperationException` for a `TextureView` background; the containing preview frame supplies the background instead.
- Changed new fingerprint enrollment to use an authenticated `BiometricPrompt.CryptoObject` operation with the existing AES-CBC wrapper and a separate integrity tag. This addresses devices where a standalone strong-biometric prompt followed by a short-lived AES-GCM Keystore operation throws `UserNotAuthenticatedException`.
- On Android 11+, the crypto prompt explicitly requests `BIOMETRIC_STRONG`.
- Existing SVB1, SVB2 and SVB3 records remain readable; the SVB3 unlock implementation remains available for existing users.
- Bumped release metadata to versionName `9.5.37`, versionCode `62`.

## Phone test checklist

1. Open Video Studio. Confirm it launches without crashing, browse for a local video, and check playback, seeking, trimming, and returning to the previous screen.
2. Open Private Vault settings after unlocking with the vault PIN. If an old fingerprint is reported as On but still fails to unlock, disable it, confirm, and then enable it again to create the new SVB2 wrapper.
3. Verify enrollment succeeds, lock the vault, unlock by fingerprint, then unlock by PIN.
4. Confirm existing encrypted vault files are still present. Do not clear app data or uninstall to troubleshoot.

Automated source tests and Java syntax audit do not replace testing on the actual Xiaomi Android 15 device. Build the APK through GitHub Actions and test the installed result before a wider release.
