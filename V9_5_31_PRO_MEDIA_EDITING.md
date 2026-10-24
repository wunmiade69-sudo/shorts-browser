# Shorts Browser v9.5.31 — Pro Media Editing

## Release

- Android `versionCode`: `56`
- Android `versionName`: `9.5.31`
- Browser and reading cache-busting keys match `9.5.31`.
- Native Java only; no Node.js requirement and no new third-party library.

## Video Studio

- Keep up to 20 IN/OUT segments from one source video and join them into one MP4. Segments are exported in the order added; Undo removes the last queued segment.
- Existing timeline scrubber, IN/OUT markers, selected-range preview, preview speed controls and optional original-audio mute remain available.
- Pick an M4A/AAC soundtrack. The native stream-copy export replaces the source video's audio with that track and repeats the soundtrack when shorter than the joined video.
- The soundtrack does **not** mix with the source audio, and this version does not provide audio fades or volume automation.
- MP4 tracks are stream-copied. Trim boundaries are keyframe-aligned, so this is not frame-accurate editing; video speed, filters, transitions and effects are not baked into the export. MP3/Opus soundtrack transcoding is not included.
- Local processing only. Large videos need free storage and the app must remain open until export completes.

## Photo Studio

- Existing rotation, flip, centre-crop aspect presets, seven colour looks, brightness, contrast and saturation adjustments remain.
- Added vignette control, caption colour/position presets, optional caption plate with readable contrast, automatic multi-line wrapping, and lossless PNG export alongside high-quality JPEG.
- The editor loads a sampled preview (long edge capped near 2200 px) for lower-memory devices. Saving produces a new file and never overwrites the source image.

## Verification limits

Automated source-level checks and the Java syntax audit are available in the release guide. The environment used to prepare this archive does not include a configured Android SDK, so this is not a Gradle/APK build or physical-device certification. Run the complete Termux test commands and verify GitHub Actions before releasing/installing.
