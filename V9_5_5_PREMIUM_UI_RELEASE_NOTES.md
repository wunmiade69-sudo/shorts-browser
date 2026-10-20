# Shorts Browser v9.5.5 — Premium UI refinement

## What changed

- **Browse:** top toolbar is slimmer on narrow phones, icon artwork is smaller in accessible 44dp touch areas, and the live tabs counter is a discreet 16dp badge. Back, Home, Forward, tabs, address and download are still available while browsing.
- **Settings:** selecting Settings on the built-in home page hides both rows of the native browser toolbar. The built-in brand strip is also hidden, so only the Settings heading, preferences and bottom app navigation remain. Selecting Browse or opening an external website restores the browser controls. Screen state is tracked per tab.
- **Home:** shortened the secondary search affordance and removed explanatory filler to avoid competing with the address bar.
- **Library:** media, books and Cleaner remain in the Library; Downloads is a separate app-tracked manager, not an extra Library category. Filename search remains a compact icon that expands on demand.
- **Downloads:** current file-type labels, real byte progress, dedicated filters, visible Open actions and compact Refresh remain. Download policies live in Settings.
- **Video player:** more compact title bar, charcoal outlined playback dock, muted warm-gold accent, tighter playback controls, speed/subtitle actions, and a Lock control in the dock. An unlock control appears over the video only while locked. Playback controls automatically hide while a video plays and reappear when tapped, in portrait and landscape. Existing seek gestures, rotation, subtitles, queue, position resume and Picture-in-Picture are retained.

## Tested here

- Python source and regression suite: 159/159 passed.
- `scripts/check_browser_only.py`: passed.
- Java source syntax parser: 23 files, 0 syntax errors.
- Android resource XML and GitHub Actions YAML: validated before packing.

These checks are not the same as compiling the complete Android app with the Android SDK. A **GitHub Actions assembleDebug** build and real-device testing are still required to verify UI behaviour, package integration and lifecycle behaviour.

## How to test on your phone

1. On a narrow phone, open Browse: Back, Home, Forward and tabs should be compact; badge should decrease when a tab is closed.
2. Select Settings: no browser navigation/address/download bar above the settings cards; select Browse again to restore it.
3. Visit a website, return Home, and navigate Back/Forward to ensure the toolbar returns correctly.
4. Open Library and tap the search icon; verify the filename field expands only on demand.
5. Open Downloads: app-tracked transfers only, with completed-file Open buttons.
6. Play portrait and landscape videos. Confirm aspect ratio is retained, controls hide after a few seconds, one tap brings them back, Lock hides them and overlay Unlock works, and picture-in-picture works on supported Android versions.

## Installation and updates

Use the same package name and APK signing certificate to install over an existing version. GitHub's ephemeral debug signing key may not match a previously installed APK. The optional stable test signing key is configured in `RELEASE_UPDATES_GUIDE.md`. A different existing key may require a one-time migration; back up app data before uninstalling. Release signing and a public release feed are separately required for in-app updates.

**No Node.js required.**
