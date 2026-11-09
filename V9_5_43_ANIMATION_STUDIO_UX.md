# v9.5.43 — Animation Studio usability pass

This release addresses the highest-impact onboarding and editing issues found in the Animation Studio screen review.

## Implemented

- **Distinct starter flows:** “Draw a cartoon” starts with a drawing clip and drawing mode; “Motion graphics” starts with editable sample text and an entrance animation.
- **First-run guide:** a one-time guide explains the basic Add → Move → Preview sequence, with separate instructions for drawing and motion graphics.
- **Core actions stay visible:** Preview, Undo, Redo and Export no longer live only inside the horizontally scrolling tool row.
- **Visual keyframe lane:** selected-object keyframes appear as labeled diamonds; tapping one jumps the playhead to its time.
- **Auto-key toggle:** with Auto-key on, dragging records X/Y at the playhead instead of shifting the entire existing animation. With it off, dragging intentionally shifts the object's existing path.
- **Selected-object actions:** Delete, Duplicate and Edit controls are provided. Text can be edited after creation; objects can be renamed, recoloured and resized. Deletion is undoable.
- **Character root selection:** touching blank space inside a character's visible bounds can select its group root while taps directly on visible parts still select those parts.
- **Drawing controls in Simple mode:** when a drawing clip is active, Add Frame, Onion, Brush, Eraser and Clear Frame are available without switching to Advanced mode.
- **Release metadata consistency:** Android Gradle metadata, browser about-screen/cache keys, browser-only checker and version-specific test assertions are aligned to version 9.5.43 / code 68.

## Still outstanding from the review

This is not a complete redesign of the animation system. A thumbnail-based frame strip with drag reordering and per-frame duration editing is not included. Presets still use their existing clip-wide timing rather than a start/duration/easing sheet; new preset families such as shake, pulse and typewriter are not included. Property-edit and audio-edit undo coverage still needs expansion. The requested Video Studio work (split, captions, crop/rotate, filters, transitions, multi-clip assembly and animated overlays) is a separate phase and is not included here.

## Validation

- Python regression suite: 392 tests passed after this pass.
- Java syntax audit: 59 Java files, 0 syntax errors.
- Browser-only source checker: passed.
- **Not performed:** Android Gradle APK build, emulator launch, real-device testing, MP4/GIF encoder playback validation. These need to be completed before treating this as a device-verified release.
