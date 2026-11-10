# Shorts Browser v9.5.55 — Site Data Manager & Privacy UX

- **v9.5.55 — Site Data Manager:** inspect WebView-reported storage per website origin and remove storage for one selected origin without deleting other sites' data.
- **Animated privacy center:** refreshed native site-control cards, clear connection state, device-permission status and subtle entry/tap feedback.
- Site-only cleanup deliberately leaves cookies, HTTP cache, downloads, bookmarks and app-owned `appassets.androidplatform.net` reading content untouched. Use the separate global website-data action to clear cookies and the browser-wide cache.
- Previous Privacy Shield, tracker filtering, blocked third-party cookies, data/battery saver, renderer recovery, download reliability, Reader Mode, local search suggestions, bookmarks, tabs and private browsing are retained.

The current source release is **9.5.55** (`versionCode 80`), targeting **Android 16 / API 36**. Site storage figures are the values reported by Android WebView for each origin; they are not a measurement of cookies or downloaded files. Camera, microphone and location remain denied to websites by default.

**Validation status:** source regression tests, browser consistency checks, Java syntax audit and manifest checks are included. A complete Android Gradle build and physical-device test are still required before publishing. The source package still omits the 66 full KJV book files; the CI preparation step must supply them before packaging.

The legacy short-link extraction workflow has been removed from the Android browser shell; the app uses normal browser navigation and supported direct file downloads instead.

## Media Studio project drafts and export limits

The Video Studio can save and reopen a **project draft** containing the source-video reference, soundtrack reference, mute choice, selected IN/OUT range, and ordered kept segments. A project draft stores references to local **reference media**; it does not embed or copy the video/audio files. Keep those files and Android URI permissions available on the same device/account so the draft can reopen.

MP4 export uses stream-copy, so cut points are **keyframe-aligned** rather than frame-accurate. Preview speed does not change exported playback speed, and preview-only colour grading, text overlays, and transitions are not encoded into the exported MP4.

Before building an APK, prepare and validate the complete offline KJV corpus with `python scripts/prepare_kjv.py` followed by `python scripts/check_scripture_assets.py --complete-kjv`. The Gradle pre-build check intentionally refuses to package an incomplete 66-book bundle.


## Android WebStorage compile compatibility hotfix

The Site Data Manager handles Android WebView's `getOrigins` callback as a raw `Map`: origin keys and values are first read as `Object`, then type-checked before converting to `String` or `WebStorage.Origin`. This avoids Java compile errors caused by assuming generic callback types that the platform API does not declare. The app version remains 9.5.55 (versionCode 80); this is a source/build hotfix for the first 9.5.55 CI build, which had not produced an installable APK.
