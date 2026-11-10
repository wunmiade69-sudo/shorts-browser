# Shorts Browser v9.5.50 — Download reliability

## Changes

- Safe resume uses a strong ETag or Last-Modified validator. If no stable validator is available, the app restarts from byte zero instead of risking a file assembled from different server versions.
- Open-ended HTTP Range responses must begin at the saved offset and end at the entity's final byte. Truncated or malformed range responses remain failed and resumable; they are never published as complete files.
- If the server returns a new full response instead of a 206 range, the app safely overwrites the partial file rather than appending duplicate bytes.
- Both queued and running transfers are tracked as live jobs. When Android kills the process, orphaned jobs are shown as paused and can be resumed.
- Failed transfers show Retry, and paused/failed transfers offer a confirmed Restart from beginning action that discards only the incomplete part.
- Failure details are included in the download information screen.

## Compatibility and safety

- Package ID remains `com.shorts.downloader`; version code 75 / version name 9.5.50.
- No new Android permissions, SDKs, services, or third-party dependencies are added.
- Existing Android `DownloadManager` downloads are unchanged. This release hardens the app-owned direct HTTP transfer path only.
- Existing Reader Mode, local search suggestions, bookmarks, history, tabs, and other browser features are retained.

## Validation limits

The JVM range-helper tests and source-level regression tests are designed to run without Android SDK. A full APK build and device/network interruption tests still need to be run in the Android build environment.
