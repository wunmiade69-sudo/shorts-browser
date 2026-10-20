# Shorts Browser v9.5.8 — Private Vault & File Security

## Important: read BEFORE importing anything irreplaceable

This feature is an **initial implementation**. Its JVM encryption tests pass, but fingerprint behavior, device-specific media playback and the full APK compilation require Android testing. It has not received an independent security audit. Keep original files until an encrypted backup has been **created and restored in a test installation**. Do not use the vault as the only copy of an important file.

**Uninstalling Shorts Browser ERASES its private vault.** Android app-scoped `getNoBackupFilesDir()` storage is not restored by ordinary Android backups. On previous Shorts Browser builds you had to uninstall to change signing keys. **Before any reinstall or migration, unlock the vault and select “Save encrypted vault backup,” then verify you can restore it using your vault password.** APK upgrades with the same signing key and package ID normally preserve app data; changing signing keys may require an uninstall.

Never send your password or unencrypted file exports to a developer or support agent. There is no cloud account or password reset.

## Implemented

- **Create vault:** Password of 12+ characters; generate random 256-bit master key and wrap it using a salted PBKDF2-HMAC-SHA1 password-derived AES-256 key (260,000 iterations).
- **Encrypted files:** Chunked AES-256-GCM (1 MiB per chunk) with a random nonce prefix, a unique per-chunk nonce, authenticated chunk index/length and a final authenticated end marker. AAD binds every chunk to its file ID. Tampering, truncation and reordering cause verification failure without loading whole media files into RAM.
- **Encrypted catalog:** Filenames, media types, sizes and timestamps are stored in an authenticated encrypted catalog. Disk file paths use random UUIDs, not the original names.
- **Access:** Password unlock plus optional fingerprint unlock. Fingerprint wraps the same master key using an AES-GCM key in Android Keystore requiring a fresh biometric authentication. Device fingerprint enrollment/lock setup is required. Fingerprints are never recorded or read by the app.
- **Screen safety:** Vault is an unexported Android Activity with `FLAG_SECURE` to discourage screenshots and prevent recents thumbnails. Automatically locks after two minutes without interaction and on leaving the Activity, except a temporarily granted file-picker operation (which still expires after inactivity).
- **Import:** Uses Android's document picker and streams ciphertext directly to `getNoBackupFilesDir()/shorts_private_vault`. Existing files are preserved; nothing is silently deleted or moved. A cryptographic verification pass completes before a file appears in the vault catalog.
- **Viewer:** Bounded **in-memory** image, audio and video previews (up to 64 MiB per media file, depending on device codec). Other files, including PDFs, can be exported deliberately, but are not silently decrypted to cache. External exports are UNENCRYPTED and must be treated as such.
- **Delete:** Clear confirmation removes the encrypted vault copy only. It never deletes originals outside the vault. Deleted entries cannot be recovered except from a previously made encrypted backup.
- **Encrypted backup:** Exports a `.svault` ZIP containing *only* encrypted master-key wrapper, encrypted catalog and encrypted files with random identifiers. Backup creation needs an unlocked session. Restore requires the original password, authenticates every encrypted file and refuses to merge into an existing vault. The device-bound fingerprint key is not backed up; set up fingerprint again after restoring. A previously created backup may still require an OLD password if you later change it.
- **Cleaner isolation:** Private Vault lives in app-private no-backup storage, not the general external folders scanned by the Cleaner or indexed by MediaStore.

## Limits and security assumptions

- Secure OS, strong screen lock, no root compromise or malicious input method. A compromised operating system or root-level malware could bypass app protections.
- No remote recovery. Losing the password AND access to a still-unlocked vault or encrypted backup can mean permanent data loss. A saved biometric key may be invalidated by fingerprint enrollment or device reset; password unlock remains the recovery path.
- **2 GB maximum per imported file** and **64 MiB maximum in-memory private preview**; larger media must be exported with explicit warning. Very large previews can consume RAM, and codecs vary by device.
- Password KDF uses PBKDF2-HMAC-SHA1 for compatibility with Android 7+, not Argon2id. Good password strength is essential; use a unique, long passphrase.
- The vault does not automatically remove original files from Downloads, Library or third-party apps. Originals remain discoverable until separately managed by the user.
- Exporting an unencrypted copy can put it in shared folders or cloud apps. Never treat that copy as vault-protected.
- A `.svault` backup is strongly encrypted, but anyone who possesses it can attempt password guessing offline. Keep it private and use a strong password.
- Debug builds and untrusted APKs can affect your security. Prefer consistent, verified release signing and install sources.

## Device testing checklist

1. Create with a long passphrase; confirm password is required after closing app and opening vault.
2. Import an ordinary test image, song, short video and PDF; confirm originals remain untouched.
3. Check that import/export/delete confirmations match their actual effects.
4. Lock vault and check no files are visible from Library, Cleaner or screenshot/recents.
5. Enable fingerprint, lock, reopen via fingerprint, reject biometric and use password fallback.
6. Add/remove a device fingerprint and confirm password access remains possible even if fingerprint key invalidates.
7. Preview photo/music/short video in memory, back out, lock and check playback stops.
8. Create an encrypted backup, safely verify restore in a fresh test installation, and confirm the restored password works.
9. Test wrong password, corrupted backup file, interrupted import, exhausted storage, and denied file-picker permissions.
10. **Do not rely on the vault until a full Android build, these device checks, and a professional security review are complete.**
