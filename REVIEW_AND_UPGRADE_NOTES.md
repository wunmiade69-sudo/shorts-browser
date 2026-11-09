# Shorts Browser v9.5.46 — advanced video editor upgrade

## Added in this release

1. Replaced the stream-copy-only export path with a Media3 Transformer composition render so edits are re-encoded and effects are actually applied.
2. Added a multi-lane editor summary for source/added video clips, separate audio layers and subtitle/title content, with undo/redo and version-2 project drafts (version-1 drafts remain readable).
3. Added visual filters (black & white, warm, cool, vivid, cinema and bright), 9:16 / 16:9 / square crop presets, constant playback speed (0.5× to 2×), animated title text and timed SRT captions.
4. Added up to eight appended video clips and up to four audio layers, including per-track volume, master music volume and overall audio fade-in/fade-out. Audio sequences loop to cover the edit.
5. Added 480p / 720p / 1080p output selection and smaller / balanced / high-quality bitrate profiles, H.264 video and AAC audio.
6. Normalized source audio to 16-bit stereo before composition mixing, including common mono, stereo and surround channel layouts, to reduce mixed-source export incompatibilities.
7. Added duration/track-count safeguards and retained asynchronous progress, cancellation, partial-output cleanup and open/share actions.

## Important behaviour and limitations

- Added video clips are appended sequentially after the kept source-video segments. The current screen provides lane summaries and track management, not drag-and-drop positioning or waveform scrubbing.
- Added audio layers begin at the start of the edit and loop to its end; each has an independent gain setting. The fade controls apply to the final mix.
- The available clip transition is **fade through black**, not a cross-dissolve. Media3 Composition currently documents crossfading video or audio tracks as unsupported.
- Playback speed is constant across this export, not a per-clip speed curve. Editing points are stored in milliseconds; a dedicated frame-stepper is not yet present.
- Subtitle import supports SRT timing. Animated title is a short opening title overlay; this is not a full subtitle styling/keyframe authoring suite.
- The full KJV corpus is still not included in the source ZIP (0/66 full book files). The existing Gradle guard prevents packaging until the complete corpus is downloaded and validated.

## Validation

- Automated Python test suite: **417 tests passed** after the audio-normalization regression test was added.
- Browser/Android manifest consistency check: passed.
- Scripture asset check: Quran (114 surahs / 6,236 ayahs) and hymns validate; KJV index exists but full KJV corpus remains absent in this ZIP.
- The workspace does not contain an Android SDK or Gradle executable/wrapper, so no APK build or physical-device test is claimed. Run the project CI Android build, then test on Android 7+ devices and especially Android 15/16 before release.
- Keep using the exact existing production signing key for updates to the published app.

## Reference

The implementation uses AndroidX Media3 Transformer 1.11.1. Its official Composition guidance confirms layered/sequential audio-video compositions, looping audio sequences, and the current crossfade limitation: https://developer.android.com/media/media3/transformer/composition
