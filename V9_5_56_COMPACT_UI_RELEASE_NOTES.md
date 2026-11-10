# Shorts Browser v9.5.56 — Compact UI & Typography

## What changed

- Reduced heading sizes and vertical spacing across the browser home screen, settings, search and privacy/site-management panels.
- Reduced home action-card height, icon size and internal spacing so more useful content fits on a phone screen without making the UI feel crowded.
- Shortened the four-item bottom navigation, including icon size, label size and vertical padding.
- Tightened settings cards, search fields, buttons and onboarding guide proportions.
- Compacted the Offline Games catalogue and landing screen while leaving active game boards, game controls and touch targets unchanged.
- Reduced Reading Library chrome: top bar, page headings, book cards, tabs, toolbars, notes, action buttons and faith-library cards.
- Set the default reading text variable to 18px. The existing reader font-size selector remains available, so readers can increase it again.
- Preserved reduced-motion handling and all existing interactions.

## Explicitly unchanged

No video-player or video-studio Java files or video-specific layouts were edited. The changes are limited to `browser.css` and `reading/reading.css`, plus release identity, tests and documentation.

## Release identity

- Version name: `9.5.56`
- Version code: `81`
- Android package: `com.shorts.downloader`
- Target SDK: `36`

## Validation

- Full Python regression suite: 500 tests passed.
- Browser consistency checker: passed.
- Browser JavaScript syntax: passed.
- Java syntax audit: 64 files, 0 syntax errors.
- Android SDK/Gradle APK build: not run in this environment.
- KJV corpus: 0/66 full book files are present in this source package; the GitHub Actions corpus-preparation step must provide and validate all 66 before APK packaging.
