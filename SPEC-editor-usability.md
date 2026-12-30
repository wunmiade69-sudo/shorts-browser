# Spec: photo-editor, video-editor, animation-editor

User authorized all pages, same dark/gold identity, no further approval stops.

## Objective and boundaries
Make existing tools easier to discover without changing editing engines, saved formats, export processing, media permissions, dependencies or version metadata. Preserve every existing tool and callback. Never add music or fetch media. Existing user-selected media workflows are unchanged.

## Success criteria per module
- photo-editor: all six tool choices visible in a wrapping grid; workflow hints, clickable empty photo prompt; one settings panel at a time; 48dp, focusable panel close controls and selected/expanded accessibility state.
- video-editor: same discoverable tool layout, plain start/end trim terminology, clickable empty video prompt, clear choose/trim/export guidance; preserve readiness gates, draft, playback and export functions.
- animation-editor: retain templates and projects; separate adding content, drawing tools, motion and project tools into labelled groups; layer management available in simple mode too; preserve all draw/frame, preset, undo/redo, autosave, focus and export callbacks. No new dialogs at every entry.

## Structure and style
Native Java activities under android/app/src/main/java/com/shorts/downloader; shared StudioUi helpers. Four-space Java indentation, explicit callbacks (e.g. `button.setOnClickListener(v -> pickImage());`). Tests under tests/test_studio_usability.py following existing Python unittest source-contract conventions.

## Verification commands
- python -B -m unittest discover -s tests -p 'test_studio_usability.py' -v
- python -B -m unittest discover -s tests
- python3 scripts/check_browser_only.py
- java tests/java/JavaSyntaxAudit.java android/app/src/main/java
- Existing GitHub Android workflow for compiled APK validation if no local SDK is available.

Source-contract assertions and Java parsing are not native UI testing. Record native-device/emulator checks as pending unless actually performed. Ask only for unexpected destructive changes, new permissions, dependencies or signing changes; none planned.
