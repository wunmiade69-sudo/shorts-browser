# Shorts Browser v9.4.0 — Storage Cleaner Report

## Implementation

- One native `StorageCleanerActivity` opened from **Library → Cleaner**; there are no duplicate cleaning screens.
- Modes: video copies, music copies, file copies, ZIP copies, junk review, manual selection.
- Video/music scans use Android MediaStore scoped permissions. File, ZIP, junk and manual scans require Android's system folder picker.
- Duplicate matching groups by file size and uses SHA-256 on file content. Identical names are not treated as duplicates without matching bytes.
- Up to 600 eligible files and folder traversal depth six. Scanning and folder deletion execute off the UI thread.
- All items start unchecked. The UI requires explicit review and refuses a selection that includes every copy in a duplicate group.
- MediaStore items on Android 11+ use `MediaStore.createTrashRequest` (system confirmation and Trash), not permanent deletion.
- Folder-selected documents require an explicit irreversible-delete warning, then `DocumentsContract.deleteDocument`, limited by provider grants. A result reports how many succeeded.
- No root, all-files permission, speculative system-junk deletion, invisible auto-clean or Node.js dependency.

## Scope & limits

- Junk includes candidate extensions only: `.tmp`, `.bak`, `.old`, `.log`, `.cache`; these files are not necessarily unnecessary.
- Android 10 and earlier need the Android Files app for media deletion from the video/music library screen.
- Some document providers cannot delete items despite read access. Files outside the selected folder are not scanned.
- Duplicate results in large collections may be incomplete due to scan cap, and hashing large media can take time.
- Android Trash behavior and folder-provider deletion **require real-device testing**.

## Verified offline

- 41 Python regression tests, including new safer-cleaner contracts, passed.
- 8 pure-Java duplicate/hash and junk-classification assertions passed.
- Browser-only source audit passed.

## Pending validation

Full Gradle APK compilation in GitHub Actions; permissions and system UI confirmations on Android 11/13/14; representative device layout testing.
