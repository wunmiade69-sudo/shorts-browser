# Shorts Browser v9.5.28 — Downloads & Media Studio

## Included
- ZIP archive browser launched from completed ZIP downloads and from Media Studio.
- ZIP extraction through Android's folder picker with path traversal checks, entry/file/total-size limits, and duplicate-name handling.
- APK downloads classified separately from ordinary ZIPs; opening an APK routes through Android's package installer and checks Android's per-source install permission.
- Offline Photo Studio: sampled image loading for memory safety, rotate, flip, center crop, brightness/contrast/saturation, text overlay, original comparison, and save-as-copy.
- Offline Video Studio: preview, keyframe-aligned trim, optional source-audio mute, and MP4 save-as-copy using Android MediaExtractor/MediaMuxer. This initial release remuxes supported tracks; it does not yet provide re-encoding, music tracks, transitions, or precise frame-by-frame trimming.
- Animated native tool cards and progress/status messaging, no server or Node.js.
- Android versionCode 53, versionName 9.5.28.

## Validation status
- Python regression and existing feature tests are run with `python -m unittest discover -s tests -q`.
- The local runtime does not include the Android SDK/Gradle wrapper, so a native APK build and device test must be performed by GitHub Actions and then on a phone.
- The source package historically reports 0/66 full KJV files locally; the repository's GitHub build workflow must succeed at its KJV download/validation step before a release is called complete.

## Known constraints
- Android/codec support differs by device; some video track/container combinations cannot be remuxed to MP4. Try a shorter clip if export fails.
- Image processing intentionally downsamples very large photos to a maximum preview/edit long edge of about 2200 px for low-memory devices.
- Extraction limits are deliberately conservative (up to 1,000 entries, about 250 MB compressed, about 300 MB expanded; per-file cap 120 MB).
- Android still requires a user-confirmed APK install. A compatible package ID, version code, and signing certificate are required for in-place app updates.
