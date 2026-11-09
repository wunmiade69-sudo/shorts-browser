# Shorts Browser v9.5.33 — Media editor layout and video preview fix

## Changes

- Replaced Video Studio's `VideoView` (backed by `SurfaceView`) with `StudioVideoPreview`, a `TextureView` that owns a local `MediaPlayer` and `Surface`.
- Preserved aspect ratio using an aspect-fit matrix rather than stretching the picture to fill the preview box.
- Added explicit loading, ready, decoder-error and no-first-frame states. Playback is not reported as visually ready until a frame is observed. If sound plays but no picture arrives within 3.5 seconds, preview playback pauses and the UI explains that the decoder did not render a frame.
- Added a play/pause action separate from media selection; scrubber, IN/OUT markers and range preview remain available.
- Rebuilt Media Studio with native vector-drawable icons and short descriptions; technical guidance is in Media Tools Guide.
- Reorganized Photo Studio into a preview/action header, horizontal tool dock and one visible tool panel. The categories are Transform, Crop, Looks, Adjust, Frame and Text.
- Reorganized Video Studio into a persistent preview/timeline with focused Trim, Cut & Join, Audio and Drafts panels.
- Fixed the missing `java.util.Locale` import that caused the preceding GitHub Actions Java compiler failure.
- Version: `9.5.33`; `versionCode 58`.

## Validation

Automated source tests, browser-only validation, drawable XML parsing and Java source syntax audit are included in the release workflow. This environment does not contain the Android SDK/Gradle wrapper setup needed to build an APK or verify playback on a physical phone. Android device testing is still required, particularly on the Android version/device where the blank preview was observed.

## Remaining video-export limits

- MP4 exports still use stream-copy trimming with keyframe-aligned cuts.
- Selected soundtrack replaces the source audio; there is no multi-track mix in this release.
- The preview-frame watchdog diagnoses rendering failure, but unusual codecs may still be unsupported by a device's Android media decoder.
