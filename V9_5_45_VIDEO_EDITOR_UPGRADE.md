# Shorts Browser 9.5.45 — Video Editor Upgrade

## Video Studio reliability and workflow

- Added a cancellable export progress dialog with clip-processing and file-copy progress.
- Export locks conflicting edit controls while a mux/export is active and pauses preview playback first.
- Failed or cancelled exports attempt to delete the partial SAF destination so an incomplete MP4 is not left looking valid.
- Added Open saved video and Share video actions after successful export.
- Added finite/range checks for numeric time input and a busy guard for soundtrack selection/removal.
- Restores editor controls consistently after an export completes.

## Animation Studio hand-off

- Requests read/write/persistable SAF permissions for export destinations.
- Persists the returned grant when Android provides it, improving later access to exported MP4/GIF/project files and the Video Studio hand-off.

## Release metadata

- Version: 9.5.45
- versionCode: 70
- compileSdk / targetSdk: 36

## Remaining limitations

- Video Studio remains a fast stream-copy editor: cuts are aligned to nearby video keyframes, not frame-accurate re-encoded boundaries.
- The optional soundtrack replaces original audio; it is not mixed with source audio, and the current lightweight video export requires AAC/M4A.
- Video Studio does not yet render filters, text overlays, transitions, or export-speed changes. Animation Studio remains the separate layer/keyframe-based motion editor.
- A full Android APK build and physical-device export/playback test are still required before release.
