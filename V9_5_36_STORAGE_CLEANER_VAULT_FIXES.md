# v9.5.36 — Storage Cleaner and Private Vault fixes

## Storage Cleaner

- **Junk review stays review-only.** It now flags common temporary and partial-download files (`.tmp`, `.temp`, `.bak`, `.old`, `.log`, `.cache`, `.crdownload`, `.part`, `.download`, `.swp`, `.dmp`), thumbnail indexes, leftover installer packages and known zero-byte files. Accessible empty folders can also be reviewed. No category is silently deleted.
- **App cache is separate.** The dedicated App cache mode only lists files inside Shorts Browser's own internal/external cache directories. Those files are permanently cleared after confirmation because cache can be regenerated; it does not include downloads, personal folders or Private Vault storage.
- **Undo for ordinary file deletions.** Supported ZIP-download and user-granted-folder deletions are copied to the app's no-backup private storage Trash before the source is deleted. Trash has a 3,000-item/index-size safety cap; when it is full, the source file is kept. The Trash page offers Restore, Delete forever and Empty Trash. If the original folder grant is no longer available, files can be restored into Downloads/Shorts Browser Restored. Empty folders can only be restored to their original parent.
- **Clearer scanning.** Folder metadata is queried in bulk when the document provider supports it. Scan counts update while scanning; changing mode interrupts the previous job where the provider allows interruption. Reaching 3,000 items or a depth of 10 folders now produces a warning.
- **Uncertain file sizes are handled conservatively.** A missing provider-reported size is not automatically treated as a zero-byte file. Where size is unavailable, the scanner fingerprints the file for a change check; unreadable files are not enabled for deletion.

Media files on Android 11 and newer still use Android's system Trash prompt. Provider restrictions vary; a file or folder may remain in place if Android does not grant write/delete access.

## Private Vault

- PIN retry cooldowns use `SystemClock.elapsedRealtime()` rather than the mutable wall clock. A stored boot counter detects reboots on supported Android versions; where a reboot is detected, the remaining policy delay is restarted rather than bypassed.
- Fingerprint settings query the saved wrapper's relevant Android Keystore alias and try to initialize its cipher. Invalidated or missing keys show **Needs setup** and the repair action rather than a misleading **On** state.
- The old SVB1 writer now accepts the correct 48-byte authenticated ciphertext payload, consistent with the 32-byte secret plus GCM authentication tag. Existing SVB1/SVB2/SVB3 readers remain available.

## Verification

Run these from the project root:

```bash
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
mkdir -p "$HOME/tmp/shorts-java-syntax"
javac -d "$HOME/tmp/shorts-java-syntax" tests/java/JavaSyntaxAudit.java
java -cp "$HOME/tmp/shorts-java-syntax" JavaSyntaxAudit android/app/src/main/java
git diff --check
```

These are source-level checks, not a substitute for installing and testing an APK on Android. Specifically test an old and a newly enrolled fingerprint, PIN lockout across a manual clock change and reboot, Trash restore both with and without the original folder permission, a large file under low free storage, and app-cache clearing. Never empty Trash until restored files have been checked.
