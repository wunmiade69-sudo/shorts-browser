# Shorts Browser v9.5.19 — Android sharing and offline reading update

## New active paths

- Send/Receive now uses system share to remove the fragile QR camera + local Wi-Fi connection from the **default active flow**. Existing QR and encrypted transfer code remains in the source for forensic reference but its old screens are **not reachable from the new main Send/Receive entry**. A future cleanup can remove that unused code after the new workflow is confirmed on Android phones.
- Bible/KJV + Quran + Notes + Saved now share one responsive Reading Library activity.
- The legacy 12-reading Bible UI assets and redundant Settings reader/sharing links were removed. Old Bible notes and bookmarks are migrated into the updated library.
- Browser clearing external website data does not delete local appassets storage with notes.

## Scripture assets

- Quran complete source contents: 114 surahs / 6,236 ayahs bundled in this ZIP.
- Bible complete offline assets: 66 books / 1,189 chapters / 31,102 verses **downloaded and validated by GitHub Actions before any APK build**. They are not pre-shipped in the ZIP due to the restricted download environment used to prepare it; the workflow fails rather than package a partial KJV.
- Quran is Arabic original text. No copyrighted English translation is included.
- See `THIRD_PARTY_SCRIPTURE.md` for attribution and usage terms.

## Automated checks

- 272 regression and feature tests pass in the source environment.
- Java syntax checked across 40 source files; JavaScript syntax checked for browser and Reading Library.
- Browser consistency check passes.
- Quran JSON corpus validated for structure and total ayah count.
- Android SDK/Gradle APK compilation **not available** in this environment.
- Native Android share sheet, TECNO Pop 2F device, full KJV download on GitHub, and physical Send/Receive testing still **not verified**.

This is a source release candidate, not proof the reported crash is fixed.
