# Shorts Browser v9.5.34 — Video Studio startup and history-clear fix

## Reported problems addressed

1. Video Studio appeared to return to the browser home or become unresponsive when opened.
2. Cleared browsing history reappeared after leaving and reopening Shorts Browser.

## Changes

### Video Studio startup
- Removed the discarded first-pass layout attachments so the compact editor screen is built as one final view hierarchy.
- Removed the Video Studio entrance animation loop to reduce startup work on lower-memory devices and avoid animated transforms around the TextureView preview.
- Explicitly enabled hardware acceleration on the VideoStudioActivity for the TextureView-backed preview.
- Kept preview status callbacks null-safe and retained the existing loading/decoder-error messages.

These are source-level startup-stability changes. The exact reported ANR cannot be confirmed without a device ANR/logcat trace, and the editor must be opened on the target Android phone after the GitHub APK build.

### Clear browsing history
- Both the browser-home command and History dialog now call the same `clearBrowserHistory()` method.
- The method synchronously persists an empty native browser-history list, clears each WebView's back/forward list, clears the built-in recent-sites cache when the app home page is available, and leaves bookmarks/open tabs intact.
- Restored open tabs are tagged so their initial `onPageFinished` callback does not record the restored URL as a fresh visit. Failed restoration removes that suppression so later navigation can be recorded normally.
- Pages that were already loading when the user clears history are suppressed from writing their current completed load back into history.

## Validation

- `python -m unittest discover -s tests -q`: 344 tests passed.
- `python scripts/check_browser_only.py`: passed.
- Java syntax audit: 49 files checked, zero syntax errors.
- Full Android APK build and actual device ANR verification remain pending in GitHub Actions/on-device.
- Separate existing content limitation: local scripture audit still reports 0 of 66 complete KJV book files; check the GitHub scripture-preparation stage before treating the APK as complete.
