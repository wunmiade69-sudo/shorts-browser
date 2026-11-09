# Shorts Browser v9.5.39 — Storage Cleaner compact UI and Help page

## What changed

- Replaced the permanently visible multi-row scan-mode chip grid with one compact **Scan type** selector.
- Added an in-app **Help** page within Storage Cleaner. It explains Videos/Music, duplicate and ZIP scans, junk candidates, app cache, large files, All files, Trash/undo, confirmation safety and scan limits.
- Removed long introductory and result-scope explanations from the normal cleaner screen so it focuses on the scan action and file results.
- The Help page temporarily hides the storage overview, scan selector, status row and bottom selection dock; returning restores the previous screen or restarts a scan that was in progress.
- Preserved the automatic ZIP duplicate scan on opening Storage Cleaner, scoped storage permissions, content hashing and the existing review/confirmation/delete logic.
- Updated the release to **v9.5.39**, `versionCode 64`, and refreshed browser/reader asset cache keys.

## Validation

- `python -m unittest discover -s tests -q`: **375 tests passed**.
- `python scripts/check_browser_only.py`: **passed**.
- Java syntax audit: **52 Java files checked, 0 syntax errors**.

This workspace did not run a full Android Gradle build or test the UI on a real device. The source checker also reports that complete KJV book files are not present in this local ZIP; the GitHub Actions scripture-preparation and validation steps must succeed before considering the release APK complete.

## Phone test checklist

1. Open Storage Cleaner and confirm the many scan choices are replaced by one Scan type control.
2. Open Help and confirm the explanations appear there, then use Done or the back arrow to return.
3. Verify ZIP duplicates still start scanning automatically on entry.
4. Switch through Junk review, App cache and Trash/undo; confirm selection, review confirmation and restore behavior are unchanged.
5. Check the page on a narrow/low-end Android display and ensure controls remain reachable when the keyboard or system bars are visible.
