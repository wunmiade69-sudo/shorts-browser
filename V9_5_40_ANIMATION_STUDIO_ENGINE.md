# Shorts Browser v9.5.40 — Animation Studio engine foundation

## What this milestone adds

- Native **Animation Studio** entry in Media Studio, registered as a separate non-exported Android activity.
- Versioned local animation projects with atomic save replacement, size checks, editable objects, scenes/layers, keyframes, drawing frames, character parts and audio clip references.
- Deterministic, Android-free keyframe evaluation for linear, ease-in, ease-out, ease-in-out and bounded bounce timing.
- Shared Android Canvas renderer for text, shapes, hand-drawn clips, imported images and parented character parts.
- Editor UI with Simple and Advanced modes, text/shape/image creation, character starter rig, touch drawing, onion skin, timeline scrubbing, transform keyframes, Fade/Slide/Bounce/Zoom/Rotate presets, drag-to-position, Undo/Redo for initial edit operations and on-device autosave.
- Local audio asset selection and synchronized preview playback for supported files.
- Project list, reopen and delete actions.
- No Node.js or new third-party UI/runtime dependency.

## Explicit limits in this milestone

This is the **engine/editor foundation**, not the complete Animation Studio release. MP4 encoding, GIF encoding, export progress/cancellation, full audio mixing into MP4, editable project-package import/export, and device-level validation are not yet completed. The UI and release notes do not claim those paths are ready.

Image decoding currently happens on first render and is downsampled for memory control; very large/unsupported images may fail to preview. Frame-by-frame drawing is stored as point lists, which is editable and compact for short clips but is not yet a vector brush engine. Character editing is basic part-based animation, not skeletal rigging or lip-sync.

## Validation performed in this workspace

- Pure Java model/evaluator test: `AnimationEvaluatorTest`.
- Java source syntax audit (does not require Android SDK).
- Python source-contract and workflow tests.

The container does not have the Android SDK/Gradle installation configured, so an Android APK build and on-device test could not be performed here. Run the provided Gradle Android build through GitHub Actions and test install, project save/reopen, drawing, character movement, audio preview and memory usage on a real device before calling the milestone release-ready.
