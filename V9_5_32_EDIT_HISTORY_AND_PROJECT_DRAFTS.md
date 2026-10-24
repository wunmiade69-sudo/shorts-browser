# Shorts Browser v9.5.32 — Edit History & Project Drafts

## Version
- Android `versionCode`: `57`
- Android `versionName`: `9.5.32`
- Browser and reading asset cache keys match `9.5.32`.

## Photo Studio
- Adds **Undo** and **Redo** for up to 30 edit-state snapshots.
- The history stores small setting snapshots rather than retaining extra full-size bitmaps, which is safer for lower-memory phones.
- History includes transforms, crop presets, looks, brightness, contrast, saturation, colour temperature, vignette, caption/style and frame preset changes.
- Adds a warm-to-cool temperature adjustment and five edge-frame choices: none, white, black, gold and teal.
- Existing image comparison, caption, crop, rotate/flip and JPEG/PNG export remain available.
- The editor writes a new output file and does not overwrite the chosen source file.

## Video Studio
- Adds JSON project-draft save/load. A draft records the source-video URI, soundtrack URI, mute choice, selected IN/OUT range, and ordered kept-segment list.
- Adds per-segment management: move a kept segment earlier/later or remove it without clearing the rest of the cut list.
- Imported projects are bounded to 1 MiB and at most 20 cut segments, with format/version and segment-range validation.
- A draft references source media; it does not embed video/audio files. Keep the referenced files available to Android on the same device/account. A project may not reopen if its stored content URI permission or source file has been removed.
- Existing multi-cut export, selected-range preview, audio mute and M4A/AAC soundtrack replacement remain in place.

## Export limits (unchanged)
- MP4 editing uses stream-copy export, so cuts are keyframe-aligned rather than frame-accurate.
- A chosen soundtrack replaces source audio; this release does not mix tracks, add volume automation/fades, or transcode MP3/Opus audio.
- Preview-speed setting does not alter exported playback speed. Video colour grading, text overlays and transitions are not encoded into the output MP4.

## Verification performed
- `python -m unittest discover -s tests -q`: 336 tests passed.
- `python scripts/check_browser_only.py`: passed.
- Java syntax audit: 47 files, zero syntax errors.
- The local scripture checker reports 0 of 66 full KJV book files, so the GitHub scripture preparation and validation stages must pass before the APK can be considered complete.
- An Android SDK/Gradle build and physical-device media export test were not performed in this environment.
