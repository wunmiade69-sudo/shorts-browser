# Shorts Browser v9.5.25 — UI polish and local Tic-Tac-Toe rounds

## Changes

- Added an SVG gear button to the games screen. Settings and game options open in a compact panel rather than sitting above the board.
- Tic-Tac-Toe supports local two-player matches. The default is five rounds; X starts round 1, O starts round 2, then the starter alternates. Player X and Player O can use custom display names. The match score remains on the phone.
- Existing computer mode remains available, including symbol choice and difficulty. Other existing per-game options are now behind the same settings button.
- The main Reading Library link now opens the Christian Section / Muslim Section choice screen instead of jumping directly to the Bible. Dedicated Bible and Quran links still open their selected section.
- Shortened Send & Receive screen text and added a Help button for connection steps and the Wi-Fi privacy note.
- Bumped Android version to 9.5.25 / versionCode 50 so the update can install over v9.5.24.
- No backend, server, account, Node.js runtime or npm packages were added.

## Tic-Tac-Toe scope

The friend mode is a two-player pass-and-play mode on one phone. It does not create an online invite or connect two phones because this project has no backend or peer-to-peer match transport. File sharing remains a separate feature.

## Validation

The source test suite and browser-only checker should be run before pushing. A local source test pass is not proof that the APK compiles or that every Android device has been tested. This archive does not contain the complete KJV chapter text; the release workflow must pass its KJV content validation before an APK is considered ready.
