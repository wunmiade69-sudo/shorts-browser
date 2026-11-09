# Shorts Browser v9.5.9 — PIN, fingerprint compatibility and private file flow

**This is Android source code, not a precompiled APK.** GitHub Actions must compile the APK. Offline source tests do not prove biometric compatibility or the security of the finished app. No Node.js runtime is required.

## For a new vault

1. Open **Library → Private Vault**, **Browse → Private Vault**, or **Settings → Private Vault**.
2. Create a **recovery password of 12 or more characters**. This is required to restore portable encrypted `.svault` backups and is *not* your daily PIN. There is no server-side password reset.
3. Set an **eight-digit PIN** for everyday unlocking. Simple repeated or sequential PINs are rejected. The PIN is protected by a PIN-derived encryption layer, and its key is protected again by Android Keystore on this phone. Incorrect attempts trigger increasing delays. This does not make an eight-digit PIN as strong as a long password against a rooted or otherwise compromised phone.
4. Optionally open **Vault security → Enable fingerprint**. Android must have a secure device screen lock, an enrolled compatible fingerprint and strong biometric/Keystore support. If Android cannot provide a strong fingerprint key, you can still unlock with the PIN or recovery password.

## For an existing v9.5.8 vault

**DO NOT uninstall the old app to migrate.** First verify that v9.5.9 is signed with the same signing certificate and can install over v9.5.8. Make an encrypted backup and keep the recovery password before you replace the APK. An APK signed with a different key cannot update in place.

1. Install the new APK as an update (matching package name and signer required).
2. Open the vault and unlock **once with the old vault password** under *Use recovery password*.
3. The app offers to set an eight-digit PIN without changing or re-encrypting your existing stored files.
4. Verify that PIN unlock works; optionally re-enable fingerprint if your phone supports strong biometrics.
5. Save a new encrypted backup. Keep the **recovery password**, not merely the PIN. Old backups continue to require the password with which each backup was created.

## Importing images/videos sent by another person or saved locally

- Unlock the vault, then choose **Add photos from phone** or **Add videos from phone**. Android opens an available photo/gallery picker where supported.
- Select one or several files from the phone; Android supplies the allowed content URIs. For audio, PDFs, ZIPs and other document files choose **Add music or other files**.
- Shorts Browser reads permitted files and creates verified **encrypted copies** in no-backup, private app storage. File names are kept inside an authenticated encrypted catalogue. Android file picker consent is required; no full-storage permission is requested.
- **The original file remains visible in its original phone folder or other app.** Importing is a copy operation; it does not secretly delete originals. To remove the original, do so separately from your Gallery or Files app only after verifying the vault import and backup. The vault cannot delete a file held in another app's private storage.
- Open a protected file card for **View privately**, **Export unencrypted copy**, or **Delete encrypted vault copy**. Private in-memory previews are currently limited to 64 MiB; larger files need explicit export to another app.

## Fingerprint issues

The vault uses a **real cryptographic Android Keystore challenge**, not a simulated fingerprint button. On Android 11+ the device must report `BIOMETRIC_STRONG`; merely having a fingerprint enrolled is insufficient. The screen now reports specific requirements where available. Never add a fallback that silently unlocks without verifying PIN/password or an authorized fingerprint.

If a fingerprint attempt still fails on your phone, note the precise onscreen message, Android version, and whether your phone's fingerprint can unlock the device normally. Do not send your PIN, recovery password or the vault file itself.

## Important safety/compatibility limits

- A different APK signing certificate requires a one-time migration; uninstalling deletes the vault, so verify an encrypted backup first using *disposable files* on a test install. Fingerprint and PIN device keys are not portable.
- Android screen-capture protection (`FLAG_SECURE`) remains enabled for vault screens. This can produce black backgrounds in screenshots; it protects private content.
- PIN attempts have an escalating on-device cooldown, which is not a substitute for a strong recovery password or a hardened device.
- Encrypted backups use the recovery password and **do not contain usable biometric/PIN hardware keys**.
- The Cleaner and ordinary Library still cannot browse the private vault files.
- Full Android SDK build, fingerprint enrolment/testing, screen rotation, backup recovery, memory behaviour and external application interactions need real-device verification; this code is **not independently security audited**.
