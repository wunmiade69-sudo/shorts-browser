# Shorts Browser v9.5.7 — Cleaner scan and review fixes

This complete source ZIP builds on v9.5.6 and keeps its real thumbnail/album-art previews, media players, downloads, privacy and other existing features. Native Java + Gradle only; no Node.js.

## Fixed

- **All files** is now clearly labelled and lists readable files in the user-selected folder, even when they have no duplicate. **Duplicates** lists only byte-for-byte identical files. An empty duplicates scan explains that distinction rather than appearing broken.
- **ZIPs** now combines completed ZIP archives that Shorts Browser tracks with ZIPs discovered in an explicitly selected folder and its accessible subfolders. App-tracked ZIPs with a ZIP MIME type but without a `.zip` filename are included. Exact matching ZIPs are grouped and marked; unique ZIPs remain visible for review.
- On the ZIPs screen, **Show app ZIP downloads** works without selecting a folder, and **Scan a folder for more ZIPs** lets users grant access to other archives.
- **Choose individual files to scan** uses Android's multiple-document picker for ZIPs or other files when Android prevents choosing a root folder (common for Downloads on Android 11+). Those files can be compared together or combined with a folder scan. This still requires the user's explicit selection.
- Scan results state their access scope so they don't claim to cover the entire phone. Android's Storage Access Framework restricts which folders applications can inspect; on Android 11+ the folder picker may prevent selecting the top-level Downloads folder or storage root. Choose an accessible subfolder instead. This app does not request unrestricted file access.
- **Review selected files** now uses a compact layout with separate file count and total size, a prominent Trash or permanent-delete warning, and a scrollable list of filenames and sizes. The list is capped to 30 rows for responsiveness while retaining the full selected count.
- Cleaner file cards show real cached media previews when available (up to 90 inline previews per results page), consistent with the existing media preview system. Unsupported files retain icons.
- Bulk **Select all extras** is only offered in duplicate modes. In other modes users must choose files individually. The existing one-copy-per-duplicate-group safeguard remains.

## Important restrictions

- `MAX_ITEMS` remains 600 per scan; folder traversal is bounded to six subfolder levels. Huge folders need more focused scans.
- Only files from approved folders, individually selected files and app-tracked downloads are considered. No all-files permission, no hidden data scan, no automatic deletion.
- MediaStore media on Android 11+ uses Android Trash with user approval. Folder files and app-tracked downloads may be permanently deleted only after confirmation. **Test on disposable copies first.**
- ZIP files are not automatically deleted after a scan. ZIP results can include unique files; select carefully.

## Tests

Run in Termux:

```sh
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
```

Checks include the shared preview cache, new scan branches, ZIP merge, safer selection, Android XML, and Java syntax parsing. These are offline checks: **a complete Android SDK build and on-device folder-permission, ZIP scanning and Trash tests remain required**.
