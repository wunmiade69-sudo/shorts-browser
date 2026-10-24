# Shorts Browser v9.5.30 — Professional Photo & Video Editing Controls

## Photo Studio

- Added offline Original, Vivid, Mono, Warm, Cool, Fade and Vintage looks. Presets are combined with brightness, contrast and saturation sliders.
- Added centered aspect-ratio crops for Original, 1:1 square, 4:5 portrait, 9:16 story and 16:9 landscape.
- Added a reset-all action while retaining rotate, flip, text caption, hold-to-compare and Save as copy.
- Existing source image is never overwritten by the app's save action. Previews remain sampled for memory safety.

## Video Studio

- Added a timeline scrubber with elapsed/duration display.
- Added Set IN and Set OUT actions using the current playback position.
- Added selected-range preview with automatic stop at the OUT point.
- Added 0.5×, 0.75×, 1×, 1.5× and 2× preview playback speeds on supported Android versions.
- Kept optional audio mute and MP4 export.

## Honest export limits

MP4 export still uses Android's native stream-copy extractor/muxer. It does not decode/re-encode the footage, so cuts align to nearby keyframes, and preview speed does not change the exported media. This release does not yet offer multi-track timelines, transitions, keyframe animation, video colour effects in the final export, or frame-accurate transcoding. Those features require a robust re-encoding pipeline and device compatibility testing; they are not simulated in the UI.

## Version and validation

- Android `versionCode`: 55
- Android `versionName`: `9.5.30`
- Browser/reader asset cache keys updated to `9.5.30`
- Tests added for new editing controls and export-limit wording.

Run the Python tests, browser-only checker, scripture checker, and Java syntax audit before pushing. A real GitHub Actions Gradle build and physical-device test remain required; source tests alone do not certify an APK.
