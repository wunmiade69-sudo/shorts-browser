# Shorts Browser v9.5.41 — Animation Studio export milestone

**Version:** 9.5.41
**Android version settings:** minSdk 24, targetSdk 34, compileSdk 34
**Java:** 17
**Status:** Source implementation and host-side checks completed; Android SDK build and device verification still required.

## What this milestone adds

### MP4 export
- Renders animation frames from the same `AnimationRenderer` and `AnimationEvaluator` used by the editor preview.
- Assigns timestamps from frame number and project FPS rather than wall-clock timing.
- Encodes H.264 with a hardware/software encoder selected from the device's advertised planar or semiplanar YUV420 input formats.
- Caps export canvas size to a 1920-pixel maximum side and approximately 1080p pixel count, and rejects projects above the safe duration/frame limits.
- Reports render, audio preparation, AAC encoding, and muxing progress. Cancellation is checked throughout frame, audio, and remux loops.

### Audio in MP4
- Decodes supported local audio clips through Android `MediaExtractor`/`MediaCodec`.
- Converts PCM to 44.1 kHz stereo, applies source trim-in/trim-out and clip offsets, and mixes up to eight audio clips with per-clip volume control.
- Encodes the mixed result as AAC and remuxes the resulting track with the rendered H.264 video.
- GIF output remains silent because GIF does not contain a standard audio track.

### GIF export
- Uses the in-project incremental GIF89a writer; it does not require a third-party encoder dependency.
- Uses a fixed 256-colour RGB332 palette and a looping extension.
- Limits exports to 640 × 640 maximum output dimensions, 20 FPS maximum, and 1,200 frames to control time, memory, and file size.

### Editable project packages
- Adds `.animproj.zip` project package export/import.
- Embeds referenced image and audio assets and rewrites their references during import.
- Bounds project metadata to 32 MB, each embedded asset to 96 MB, and the total uncompressed package to 200 MB.
- Rejects unsupported entries and unsafe asset paths, checks canonical asset paths, and removes partially extracted assets after failed imports.

### Integration and Android compatibility
- The Animation Studio editor offers MP4, GIF, and editable ZIP export destinations through Android's document picker.
- The audio clip lane links to track controls for start time, trim-in, trim-out, volume, and removal.
- An exported MP4 can be opened directly in the existing Video Studio.
- `MediaExtractor.getSampleSize()` is only called behind an API 28 version guard; API 24–27 use format-based and retry-grown sample buffers.
- Release version advanced to versionCode 66 / versionName 9.5.41.

## Validation performed in this workspace

- `python -m unittest discover -s tests -q`: **383 tests passed**.
- `python scripts/check_browser_only.py`: passed.
- Java syntax audit: **59 Java source files; zero syntax errors reported by the parser-based audit**.
- Pure-Java animation evaluator test: passed.
- Pure-Java GIF writer test: passed; a generated sample GIF was also opened successfully by Pillow during development.

## Important limitations

This package is **source code, not a built APK**. An Android SDK and Gradle installation were not available in the workspace, so the project was not built against `android.jar`, installed, or tested on a physical Android device. Host-side syntax/source tests do not prove Android API linkage, device codec compatibility, audio/video synchronization, or final playback quality.

Media codecs vary by Android device. MP4 export can show a clear error if a device does not expose a compatible H.264 YUV420 input format, if AAC encoding fails, or if an imported audio format cannot be decoded. Real builds and phone tests remain mandatory before release. In particular, verify export on the oldest supported API 24 device and at least one current Android device, including portrait/landscape projects, audio trim/volume, long projects, cancellation, and opening an export in Video Studio.
