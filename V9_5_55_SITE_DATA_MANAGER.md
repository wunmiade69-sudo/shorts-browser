# Shorts Browser v9.5.55 — Site Data Manager & Privacy UX

## Site privacy controls

The Site controls panel now reports whether the current page is loaded over HTTPS or HTTP, reiterates the browser's camera/microphone/location denial policy, and shows WebView-reported storage for the current website origin.

## Per-origin storage management

The Saved website data panel lists HTTP(S) origins reported by Android WebView and their reported storage usage. Each origin can be cleared individually after confirmation. This is an origin-scoped operation using Android WebView's `WebStorage` API.

Site-only clearing deliberately does not remove cookies, HTTP cache, downloaded files, bookmarks or the app-owned `https://appassets.androidplatform.net` content. The app-owned origin is excluded from the manager so offline reading notes and app UI data are not presented as third-party website data. The existing global website-data action remains available for users who intentionally want to clear cookies and browser-wide cache.

## UX and safety

- Native privacy cards use icons, rounded surfaces, status colours and entry motion.
- The UI distinguishes encrypted HTTPS from unencrypted HTTP; HTTPS does not imply that a website's content is trustworthy.
- Camera, microphone and geolocation remain denied by default; no new Android runtime permissions were added.
- Clear operations require confirmation and explain what is, and is not, deleted.

## Validation boundary

Source tests, browser checks and the Java syntax audit can run without a full Android SDK. A complete Gradle APK build and physical-device checks are still required before release. The CI build also requires preparation and validation of the complete 66-book KJV corpus.


## Build hotfix

The site data callbacks are treated as raw Android WebStorage Maps. Keys and values are read as Objects and type-checked before casting, avoiding three Java compiler errors from assuming generic Map key/value types. This is a source hotfix for the first 9.5.55 build attempt; versionCode 80 and versionName 9.5.55 remain unchanged because that attempt did not produce an APK.
