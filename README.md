# Shorts Browser v9.5.57 — Safe-Area & Bottom Navigation Fix

- **v9.5.57 — Compact typography and spacing:** refined the launcher, settings, browser/search controls, cards and bottom navigation for a more balanced phone layout.
- **Reading Library:** complete 66-book King James Bible bundled offline and grouped into ten canonical shelves. The hymn library now holds **77 offline hymns** — 50 English, 16 authentic Yoruba (CMS *Iwe Orin Mimo* tradition) and 11 public-domain C&S Classics — organised by theme with full stanzas, refrains, tunes, meters, topics, scripture references, source links and rights notes. Users can **download any collection, or all hymns at once**, as a JSON pack to keep, back up or move to another phone, and import authorised additional packs. Copyrighted C&S hymnbook material is not bundled; official C&S source links are provided. An editorial, book-like redesign refined the palette, typography and hierarchy into flat hairline lists with compact controls and a custom SVG brand mark. Reduced oversized headings, cards, toolbars and surrounding chrome; scripture text defaults to a more compact but still readable size. Readers can continue using the existing font-size controls.
- **Video experience preserved:** no video-player or video-studio layout/style files were changed.
- Existing Site Data Manager, Privacy Shield, tracker filtering, data/battery saver, renderer recovery, download reliability, Reader Mode, local search suggestions, bookmarks, tabs and private browsing are retained.

The current source release is **9.5.57** (`versionCode 82`), targeting **Android 16 / API 36**. The compact UI applies to the browser shell and Reading Library only; native video playback and editing layouts are intentionally untouched.

**Validation status:** full regression suite and browser/source consistency checks are included with this release. A complete Android Gradle build and physical-device test are still required before publishing. All 66 KJV book files (1,189 chapters and 31,102 verses) are committed under `android/app/src/main/assets/scripture/kjv/`, so the source package contains the complete offline Bible.

## Build preparation

The complete offline KJV corpus is committed. Before building an APK, run `python scripts/check_scripture_assets.py --complete-kjv` to verify it. If you ever need to refresh the corpus from the upstream repository, run `python scripts/prepare_kjv.py` first and then repeat the validation. The Gradle pre-build check intentionally refuses to package an incomplete 66-book bundle.

## Media Studio draft and export notes

The Video Studio can save and reopen a project draft containing source-video and soundtrack references, mute choice, selected IN/OUT range, and ordered kept segments. A project draft stores references to local reference media; it does not embed or copy those files. Keep the files and Android URI permissions available on the same device/account so the draft can reopen.

MP4 export uses stream-copy, so cut points are keyframe-aligned rather than frame-accurate. Preview speed does not change exported playback speed, and preview-only colour grading, text overlays, and transitions are not encoded into the exported MP4.

The legacy short-link extraction workflow has been removed from the Android browser shell; the app uses normal browser navigation and supported direct file downloads instead.

## Cross-platform product target

Shorts Browser is one product with separate Android APK/AAB and iOS IPA builds in this repository. The integrated iOS target is under `ios/ShortsBrowseriOS/` and reuses the Android-owned browser HTML/CSS/JavaScript assets. Run `scripts/sync_ios_browser_assets.sh` after changing shared assets. See `README_CROSS_PLATFORM.md` and `ios/ShortsBrowseriOS/INSTALL_IN_EXISTING_REPO.md` for architecture, build and parity status.
