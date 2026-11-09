# Shorts Browser 9.5.0 — UI & Experience Upgrade

## Implemented

- Premium dark charcoal (#0F1115), amber (#D4A84F), warm gold highlights (#E7C774), and cool teal (#4FA3A5) for selected utility details. The WebView start/settings page offers a light theme.
- Reworked start-page brand, hero/search focus action, responsive four-card Explore section, popular quick links, recently visited states and a privacy shortcut.
- Four destinations on the start-page bottom navigation: Browse, Downloads (native Library's existing Downloads section), Library and Settings.
- A skippable three-step introduction on first launch; Guide button lets users view it again. Completion is a local-only browser preference, not a login. No user files are changed by onboarding.
- Android startup window drawable and refreshed vector launcher icon matching the UI palette. Android shows the startup image only during native activity startup, not as a timed animation.
- Updated native colour surfaces in the browser toolbar, Library, Cleaner, music screen and several existing activities; active downloads now have colour-coded file cards and progress bars; no replacement of working playback/storage logic.
- Retained tab recovery, music service and mini-player, video/PiP, downloads, duplicate safety, local backup, diagnostics and privacy features from v9.4.
- Added v9.5 layout/navigation/onboarding/icon regression tests alongside the existing feature tests.

## Limitations / release prerequisites

- The bottom app navigation appears on the bundled browser start/settings page. External sites use the existing native address/tabs/menu toolbar.
- Private browsing requires Android 9+ and PiP requires compatible Android 8+ devices; media subtitle support remains as implemented in v9.3.
- Native activities use a dark palette; light theme is for the browser home and settings page, not a full native light theme.
- No upload, login or account sync has been added. Signing secrets and real GitHub releases still need configuration for seamless signed updates.
- Offline source/markup tests are not Android compilation or device testing. Compile using GitHub Actions, then test first run, shortcuts, permissions and playback on a phone before release.

## Install source in Termux

Extract the ZIP to the parent `~/shorts-project` folder, since the ZIP already contains `shorts_upgraded/` at its root. Back up your existing project first if it has edits you want to keep.

```sh
cd ~/shorts-project/shorts_upgraded
unzip -o ~/storage/downloads/shorts_browser_v9_5_ui_experience_upgrade.zip -d ~/shorts-project
python -m unittest discover -s tests -v
python scripts/check_browser_only.py
git add -A
git commit -m "Upgrade Shorts Browser to v9.5.0"
git push origin main
```

If previous changes were not committed, a single `git add -A` and commit records all local uncommitted source changes together. Git push also uploads any existing local commits that have not yet been pushed. Always check `git status` and your branch before pushing.
