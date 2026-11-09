# Shorts Browser 9.5.11 — Fingerprint compatibility and clearer labels

## Fingerprint update

Some phones show **IllegalBlockSizeException** while setting up fingerprint unlock with the previous AES-GCM Android Keystore `CryptoObject`. This release adds a separate, **fingerprint-authorized AES-CBC/NoPadding key wrapper**, with a keyed integrity check on the encrypted master key, as a compatibility alternative. The vault's file encryption, its AES-GCM-authenticated catalogue and recovery-password backup format remain unchanged.

The new wrapper is `SVB2` and does not replace or discard existing `SVB1` fingerprint records. Both formats remain readable. The new wrapper uses a dedicated Android Keystore alias, requires strong biometric authorization for each operation, and checks the wrapped master key before opening files. No biometric image or fingerprint template is read or stored by the app.

**This is an implementation change, not a guarantee that a particular phone's Keystore supports it.** If fingerprint fails again, unlock with your PIN or recovery password and report the new on-screen message. Neither setting up nor failing fingerprint should delete your vault, PIN or recovery password.

## Screen copy changes

- Simplified vault actions: **Add photos**, **Add videos**, **Add music or files**, **Vault settings**, **Save a copy to your phone**, and **Delete from vault**.
- Replaced technical fingerprint errors with short messages users can act on.
- Shortened Library, Downloads, Storage Cleaner and browser-home text; kept warnings when exporting unprotected copies or deleting files.
- Removed repetitive marketing text from the browser start page.

## Important before installing

**Do not uninstall the existing app or clear its storage.** The on-device vault is erased if Android app data is deleted. If installation fails with a signing-certificate mismatch, cancel and configure the same permanent signing key used for the installed version. Keep a verified encrypted vault backup and the recovery password somewhere safe. Do not share the PIN, password, screenshots of private files or backups to troubleshoot.

## Acceptance tests on a phone

1. Install the update *over* the prior release-signed or permanently test-signed APK, without uninstalling.
2. Open **Private Vault** and unlock with the existing PIN. Verify files are still present.
3. Open **Vault settings → Fingerprint → Enable fingerprint**. Complete the phone's fingerprint prompt.
4. Lock the vault and try unlocking with fingerprint. Check that a wrong fingerprint cannot unlock it and that **Use PIN** still works.
5. Import a disposable photo, open it, and make an encrypted backup. Test restoring a backup only in a separate disposable environment, never over your sole copy.
6. Check the shorter labels in Library, Downloads, Cleaner and the browser home screen.

Offline Java source and test checks **do not** establish compatibility with the device's fingerprint hardware or prove a full APK compilation. The GitHub Actions Android build and device testing remain required.
