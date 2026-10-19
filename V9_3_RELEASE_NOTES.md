# Shorts Browser v9.3.0 — Privacy, playback and backup

This is the Java/Gradle/Android SDK project. No Node.js, npm, server or unrestricted storage permission is required.

## New

- **Private tab (Android 9+)**: a separate Android process and WebView data folder, with history not added to the normal browser. Site data is cleared at session start and on normal closure. A forced process termination may delay cleanup; the next session clears it. Private browsing does not hide activity from websites, your network or your internet provider. Android 7–8 continue using normal tabs, without falsely claiming privacy isolation.
- **Downloads**: Wi-Fi-only preference for new and retried Android DownloadManager jobs, low-space warning, cancel/retry/remove and existing Android notifications. The system manages temporary pauses; a manual resume button is intentionally not simulated. Existing queued jobs keep their original network rules.
- **Video**: optional Picture-in-Picture on Android 8+ (when supported), optional external SRT timed text for local videos, current resume history and on-screen control lock remain. PiP device behaviour varies.
- **Cleaner**: free/used device storage overview and a Large files review mode for files 50 MB or larger inside a folder the user explicitly picks. Deletion continues to require confirmation; no broad phone scan or automatic removal.
- **Music**: Library mini-player linked to the foreground playback service, up/down swipe to reorder a queue, searchable saved playlists and optional device-provided equalizer screen. The service keeps lock-screen notification transport controls.
- **Backup**: Android document-picker JSON export/import for bookmarks, search preference, site-layout preference, favourites and playlist references. A restore confirmation is required. No browser passwords, cookies, history, private tabs, downloaded media or file contents are exported. Playlist content URIs often require reselecting files when transferring phones.
- **UI**: existing dark-and-gold cards, vector controls, haptics and responsive layout conventions maintained. No duplicated category pages added.
- **Updates**: optional signed-release publishing on `v*` tags. Requires the same permanent keystore across releases, an existing public `shorts-browser-updates` repository and a repo-scoped `SHORTS_UPDATES_TOKEN` GitHub secret; ordinary source pushes do not publish.

## Validation

- 88 offline tests including 11 v9.3 feature contracts passed before packaging.
- Browser/source checks and XML validation passed; Java files parsed with the JDK compiler parser.
- A complete Android SDK APK compilation and real-device checks still must run in GitHub Actions. Source checks alone cannot prove production readiness.
- This package is a development/debug upgrade. The one-time migration from a differently signed debug APK to your permanent release signature may require backup and reinstall. Future APKs signed with the same release key can update in place when Android approves.
