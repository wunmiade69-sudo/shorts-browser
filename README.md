# Shorts Browser v9.5.54 — Privacy Shield & Animated UX

- **v9.5.54 — Privacy Shield:** local third-party tracker filtering with first-party checks, explicit per-user control, invalid-certificate cancellation and Android 8+ Safe Browsing warnings retained.
- **Visual UX:** animated privacy status card, live blocked-request count, accessible custom toggle and refined motion across launcher/settings actions. All motion respects reduced-motion accessibility settings.
- Previous data/battery saver, renderer recovery, memory management, download reliability, Reader Mode, local search suggestions, bookmarks, tabs and private browsing are retained.

The current source release is **9.5.54** (`versionCode 79`), targeting **Android 16 / API 36**. Tracker filtering runs locally on a conservative list of known third-party domains, only for subresource requests, and fails open when the top-level site cannot be identified. The feature can be switched off if a site breaks.

**Validation status:** focused regression tests and browser source checks are included. A complete Android Gradle build and physical-device test are still required before publishing. The source package still omits the 66 full KJV book files; the CI preparation step must supply them before packaging.

The legacy short-link extraction workflow has been removed from the Android browser shell; the app uses normal browser navigation and supported direct file downloads instead.

## Media Studio project drafts and export limits

The Video Studio can save and reopen a project draft containing the source-video reference, soundtrack reference, mute choice, selected IN/OUT range, and ordered kept segments. A project draft stores references to local reference media; it does not embed or copy the video/audio files. Keep those files and Android URI permissions available on the same device/account so the draft can reopen.

MP4 export uses stream-copy, so cut points are keyframe-aligned rather than frame-accurate. Preview speed does not change exported playback speed, and preview-only colour grading, text overlays, and transitions are not encoded into the exported MP4.

Before building an APK, prepare and validate the complete offline KJV corpus with `python scripts/prepare_kjv.py` followed by `python scripts/check_scripture_assets.py --complete-kjv`. The Gradle pre-build check intentionally refuses to package an incomplete 66-book bundle.
