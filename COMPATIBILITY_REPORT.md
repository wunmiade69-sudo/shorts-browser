# Shorts Browser v9.5.1 — Compatibility & safety report

Date: 2026-10-19

## Verified offline

- 100 Python/unittest checks including pure Java compilation and execution for playback and duplicate fingerprints.
- Java parser syntax audit for all 19 Android activity/service/helper source files, executed with the local JDK (not a full Android type check).
- Android manifest, vector drawable XML and browser HTML/SVG structure parsing.
- `scripts/check_browser_only.py` for source consistency, version alignment, minimal storage permissions and Node.js-free CI.
- GitHub Actions syntax checks and release-signing configuration contract tests.

## New safety coverage

- Download history is removed separately from Android DownloadManager transfer/file deletion.
- Explicit confirmation gates for cancelling incomplete transfers and deleting completed files.
- Download paused and failed states have specific user messages.
- Cleaner rescans size and exact duplicate fingerprints before provider document deletion, skipping changed files.
- No `MANAGE_EXTERNAL_STORAGE` permission, no automatic cleaning, and no deletion without user approval.
- WebView third-party cookies are blocked by default, file URL access is disabled, location and recording permissions denied.
- Diagnostics are opt-in/local with no browsing URLs or personal filenames included.
- Signing secrets are all-or-nothing and signed APK certificate pinning is required; release tags must match versionName.

## Outstanding checks before public release

- **Full Android APK compilation is not verified in this report.** Run GitHub Actions and inspect compilation results.
- Test actual download URLs (including redirects, expired links, HTTP errors, cookies, Wi-Fi changes and storage pressure).
- Test fingerprint revalidation, file-provider deletion and Android Trash on real phones using throwaway files.
- Test browser logins after cookie-policy changes; sites that rely on third-party cookies may require enabling them in Settings.
- Test background music, Bluetooth controls, rotation, PiP, subtitles and process restarts on real devices.
- Verify APK signing/upgrades with the *same* certificate and public release feed on a test device.
- Check dynamic font sizes, smallest supported device layouts, tablets, accessibility and vendor-specific Android implementations.

Passing offline tests does not establish universal Android compatibility or production readiness.
