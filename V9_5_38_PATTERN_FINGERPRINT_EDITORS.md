# Shorts Browser v9.5.38 — Pattern lock, fingerprint hardening, editor upgrades

## Private Vault
- **Pattern unlock (new).** 3×3 dot pad, 6–9 dots. Sealed exactly like the PIN: PBKDF2 key, then a
  device-bound Android Keystore key. Separate file, Keystore alias and wrong-attempt delay. Set it up in
  Vault settings → Pattern. The recovery password still works.
- **Fingerprint setup failure (`IllegalBlockSizeException`).**
  - The error dialog now shows the real exception chain and the device model/Android version.
    Please send this text if setup still fails: it identifies the actual Keystore error.
  - Setup retries once automatically with a freshly created key.
  - `storedKeyUsable()` no longer starts a Cipher that is never finished (this leaked Keystore operation
    slots each time Vault settings opened).
  - A fingerprint key invalidated by enrolling a new finger is detected at unlock, switched off, and the
    user is told to set it up again.
  - **Basic fingerprint (opt-in, less secure).** If standard fingerprint cannot be set up, the app offers a
    fingerprint prompt that gates an ordinary Keystore key. The dialog states the trade-off. Standard
    fingerprint binding is unchanged for everyone else. New record format SVB4; SVB1–3 still readable.

## Video Studio
- Audio is aligned to the first video keyframe of each cut (fixes drift on trimmed starts).
- Each track ends at its own end time; the last audio frames are no longer cut short.
- A failed `MediaMuxer.stop()` is reported as an error instead of "Export completed".
- Closing the screen cancels a running export.

## Photo Studio
- **Saves at full quality.** Edits are re-applied to the original file (up to 4096 px on the long side)
  instead of saving the ≤2200 px preview. Falls back to preview size, and says so, if memory is short.
- WebP export on Android 11+.

## Storage Cleaner
- In-app Trash copies are removed automatically after 30 days.

## Browser tabs
- Tab switcher is a two-column grid with cached previews (no more redrawing every WebView on open).

## Not changed / needs a real phone
- Not built or run on a device: this release was only syntax-checked and covered by source tests plus
  the Java crypto tests. Build with GitHub Actions and test on the Xiaomi / Android 15 phone.
- Media3 re-encoding (frame-accurate trims, filters, speed), perceptual-hash similar-photo detection,
  scheduled cleaning, targetSdk 35 and splitting the largest activities are NOT included.

## Phone test checklist
1. Vault settings → Set up pattern → lock → unlock with pattern; try a wrong pattern; try the recovery password.
2. Vault settings → Enable fingerprint. If it fails, copy the "Error:" lines shown and send them.
   If it offers "basic fingerprint", read the warning, enable it, lock, unlock by fingerprint.
3. Video Studio: trim a clip starting mid-scene, export, check sound matches picture.
4. Photo Studio: edit a 12 MP photo, save JPEG, check the saved size is larger than 2200 px.
5. Open 5+ tabs and the tab switcher; close and reorder tabs.
