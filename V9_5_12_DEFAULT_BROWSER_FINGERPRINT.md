# Shorts Browser v9.5.12 — Fingerprint and default browser

## Default browser

The Android Manifest registers Shorts Browser for HTTPS and HTTP `ACTION_VIEW` links with the `DEFAULT` and `BROWSABLE` categories. Incoming links open in the WebView instead of being mistaken for address-bar searches. Links with internal schemes, credentials or excessive length are rejected. On Android 10+, go to **Shorts Browser → Settings → Set as default browser** to open Android's browser chooser. Android always lets the user decide. Alternatively use **Android Settings → Apps → Default apps → Browser app**. On older Android versions the button opens the default-apps settings page.

## Fingerprint change (Android 11+)

Some phones report success from the fingerprint prompt but reject the encryption cipher afterward. v9.5.12 requests `BIOMETRIC_STRONG` confirmation **without passing the cipher** to the prompt. Once Android confirms a strong biometric, Android Keystore authorizes the key for up to 15 seconds. The app then performs authenticated AES-GCM encryption/decryption, validates the decrypted vault key against the encrypted catalogue, and only then unlocks. This is not a software-only fingerprint check. Earlier fingerprint SVB1 and SVB2 records remain readable. New SVB3 records are stored only after the cryptographic operation succeeds.

This is a compatibility attempt, **not confirmed to work on every phone**. If it fails, keep using the vault PIN and recovery password. Do not reset the vault or uninstall the app to test fingerprint.

## Update safely

1. Preserve the installed app and vault contents. Keep a *verified* encrypted vault backup and recovery password before APK changes.
2. Unzip into `~/shorts-project` and run the offline tests.
3. Push to GitHub Actions and compile the APK there.
4. Install only if Android accepts the APK **over your existing app**. A new signing certificate requires planning a safe migration; do not uninstall while you have unbacked vault data.
5. In the vault, unlock with PIN. If fingerprint was never enabled, use **Vault settings → Enable fingerprint**. If an old fingerprint record exists and fails, unlock with PIN, disable fingerprint only, then enable it again. Don't delete the vault or PIN.
6. Visit **Settings → Set as default browser**, choose Shorts Browser in Android, and test tapping a legitimate HTTPS link in another app.

## Verification limits

Offline tests and Java syntax parsing don't run the full Android compiler or prove device-specific Keystore behavior. Test on an Android 11+ physical device. The temporary Keystore authorization is intentionally short; it can expire if the user leaves the fingerprint prompt too long before the final operation.
