# Shorts Browser v8.6.0 — Vector UI Compatibility Report

Date: 2026-10-19

## Validated offline

- `python -m unittest discover -s tests -v`: **25/25 tests passed**.
- `python scripts/check_browser_only.py`: **passed**.
- All 7 new native Android vector drawable XML resources parsed successfully.
- The 20 inline SVG symbols have consistent stroke attributes and no unresolved references.
- Music queue navigation, video layout tests, the AndroidX setting, SDK installation script, launcher vector and DOM-ID checks remain covered.
- Browser toolbar actions use 44dp touch targets. Home/Forward/Reload remain accessible in the browser menu on narrow screens.
- The page-download selection sheet retains its explicit checkbox confirmation and the existing Android Download Manager integration. It does not introduce any new media extraction capability.
- The project contains no Node.js/npm build dependency; WebView JavaScript is bundled locally.

## Not yet verified

- **Android Gradle APK compilation** was not available locally (no Android SDK installed). Run GitHub Actions before installing the upgrade.
- Pixel-level appearance, ripple behavior, drawer size, orientation changes and accessibility must be tested on an actual Android phone.
- Online direct-file downloads depend on the websites' permissions, response headers and Android Download Manager. Tests do not prove that any particular website offers a downloadable file.
- The HTML screenshot preview was not generated in this environment; icon references were validated structurally instead.
