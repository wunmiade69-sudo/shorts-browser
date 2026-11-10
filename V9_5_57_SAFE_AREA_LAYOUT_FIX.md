# Shorts Browser v9.5.57 — Bottom Navigation & Reading Safe-Area Fix

- Version name: `9.5.57`
- Version code: `82`
- Package: `com.shorts.downloader`

## Fixes

- Reduced the fixed browser bottom navigation height and removed the second CSS safe-area inset. The native `EdgeToEdgeActivity` already keeps the main WebView above Android's navigation/gesture area; applying the CSS inset again created an excessive visual strip.
- Kept enough document bottom padding for the final content to scroll clear of the fixed navigation.
- Search view has no extra bottom inset because it has no fixed browser navigation.
- Reading Library now consumes Android status/navigation and display-cutout insets in `BibleActivity`, converts them from physical pixels to CSS density-independent pixels, and passes them to the local page as `--native-safe-top` and `--native-safe-bottom`.
- The reader WebView itself remains edge-to-edge with zero native padding, avoiding a second inset. The sticky Reading Library header expands into the status-bar area while keeping its controls below the status icons; the reading content reserves the bottom gesture area.
- Insets are reapplied after orientation/window changes and after every local page load.
- Native video player and Video Studio code/layouts are unchanged.

## Validation

Run `python -m unittest discover -s tests -q`, `node --check android/app/src/main/assets/browser.js`, and `python scripts/check_browser_only.py` before pushing. Android SDK/Gradle build and device testing are still required for final confirmation.
