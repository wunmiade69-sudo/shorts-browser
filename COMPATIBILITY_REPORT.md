# Shorts Browser 9.0.0 — Compatibility Report

Date: 2026-10-19

## Offline checks performed

- Python regression suite: **48 tests passed** (including de-duplication and storage-cleaner safeguards).
- `python scripts/check_browser_only.py`: **passed**.
- Java `PlaybackMath` compile/run test via local JDK: **passed**.
- Java `CleanerFingerprint` compile/run test (8 pure-Java assertions): **passed**.
- Android SDK bootstrap script mock test and Bash syntax: **passed**.
- Browser DOM-ID checks, bundled SVG references, native vector XML and Android manifest/source checks: **passed**.
- Node.js/npm package/build dependencies: **not required by project**.

## Specifically guarded against duplication

- Library search must clear existing cards before filtering.
- Home must not duplicate the persistent native address/search bar.
- Exactly one theme and one search-provider selection control in Settings.
- Library categories must use the tabs, not a second set of in-screen category buttons.
- The single header Open file button must not be repeated as another button in every section.
- The custom browser menu must not duplicate the tab switcher/new-tab actions and native options menu.
- The Downloads screen must use the in-app tracker, not an older saved-folder view.
- Unused SVG sprite symbols and legacy migration artifacts must be absent.

## New storage-cleaner coverage

- Native Cleaner screen registered once in the manifest and opened from the Library tab.
- Six cleaner modes, scoped permission and selected-folder scan wiring, and bounded scan volume.
- Candidate junk extension rules; files are never automatically selected.
- SHA-256 content fingerprints and group-size filtering; all-copies selection is rejected.
- Android MediaStore Trash confirmation and explicit file-provider deletion flow.

## Not yet verified

- **Complete Android Gradle compilation** and debug APK production on GitHub Actions.
- Real-device tab thumbnail appearance and landscape/portrait layout on different screen sizes.
- Downloads against an actual permitted direct-file server (HTTP redirects, cookies, response content-type, Android Download Manager failure states).
- End-to-end media/folder access permissions, duplicate review, Trash consent, document deletion and accessibility on physical devices.

An offline passing test suite is not proof that every feature works on all Android devices. See `ANDROID_BUILD_GUIDE.md` for the build/install procedure.

## Version 9.0.0 additions

- Cleaner category grid adapts to phone/tablet widths; ripple, haptics and short transitions with motion setting support.
- User-visible Cleaner labels revised for straightforward app terminology; no change to confirmation safeguards.
- Updates screen, Android installer consent flow and optional same-key signing infrastructure added.
- Public release feed requires setup; no current release availability or signed APK compilation is claimed.
