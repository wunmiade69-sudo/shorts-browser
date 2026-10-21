# Shorts Browser v9.5.14 — Offline Games

## Added

Six games are included **inside** the Android app; none need mobile data, a login, plugins, media files, or external services. A premium dark charcoal/gold arcade is reached from **Home → Offline Games** and **Browser menu → Offline Games**. The Games Activity is private (not exported) and has its own local WebView with remote requests blocked, no JavaScript-to-Android bridge, and a restrictive content security policy.

- **Snake:** swipe, arrow pad or hardware arrow keys, start/pause, growing snake, collision detection and highest score.
- **2048:** swipe/arrow inputs, merge-once scoring, best score, Undo of the latest move, automatic board restore, 2048 milestone and out-of-moves detection.
- **Tic-Tac-Toe:** X vs local minimax CPU (O), winning lines and separate win/draw/loss totals.
- **Memory Match:** eight pairs (16 cards), attempts and time, best completed move count, automatic resume for incomplete boards.
- **Chess:** two-player pass-and-play (White first); legal moves, checking, checkmate, stalemate, castling, en passant, automatic queen promotion, saved board/turn, highlighted legal moves. Does not currently enforce threefold repetition, 50-move or insufficient-material draws. No computer opponent.
- **Checkers:** two-player pass-and-play; American rules (forward-only men, diagonals, mandatory captures, continued jumps, kings, crown ends turn), game-over when opponent has no legal move, board restore. No computer opponent.

Best scores and progress are stored locally in WebView storage under `shorts.arcade.v1.*`. No analytics or advertising is added. Games do not read or change Private Vault data, media libraries, or downloads. Clearing browser website data **may clear game saves**, because they share the local WebView asset origin. Avoid clearing app data if saves matter.

## Verification carried out

- 217 offline Python regression tests passed after this upgrade.
- Java syntax audit: 35 sources parsed; 0 syntax errors.
- Browser consistency script passed with versionName 9.5.14 and versionCode 39.
- Offline Chromium-based gameplay smoke checks for the six games and special Chess/Checkers moves passed in the development environment.
- **Android APK assembly has NOT been run in this environment.** GitHub Actions must compile the full APK and the actual phone must verify touch, persistent storage and lifecycle behavior.

## Installation and GitHub

Back up existing source. Extract this ZIP into an empty location. The ZIP contains a `shorts_upgraded/` directory, not a `.git/` directory. Copy the **contents** of `shorts_upgraded/` into the root of your existing checkout (preserving `.git/`) before committing. Do not commit signing keys, local vault data or passwords.

```bash
termux-setup-storage
pkg install unzip git python -y
mkdir -p ~/shorts-v9514-source
unzip -o ~/storage/downloads/shorts_browser_v9_5_14_offline_games.zip -d ~/shorts-v9514-source
# Replace ~/YOUR_SHORTS_REPO with the path to your existing git checkout:
cd ~/YOUR_SHORTS_REPO
git status
cp -a ~/shorts-v9514-source/shorts_upgraded/. .
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
git add -A
git commit -m "Add six offline games in v9.5.14"
git push origin main
# Inspect latest GitHub Actions APK build
# gh run list --limit 5
```

If using Android 15, verify app-data preservation: install an APK built with your **existing signing key** over your existing version. Do not uninstall or clear data. Keep the encrypted vault backup and recovery key safe. Do not install test-signed debug builds over a production-signed app; signature mismatch causes installation failure.

## Phone test checklist

1. In airplane mode: start all six games, return to the game library, and use Android Back to exit to the browser.
2. Snake: start, steer, pause, resume, collide and confirm best score.
3. 2048: move, Undo, exit/reopen and check restored tiles and score.
4. Tic-Tac-Toe: tap X, confirm O responds without the internet, and verify match totals.
5. Memory: turn two cards over, finish a board and confirm personal best.
6. Chess: legal move hints, check/checkmate, castling, en passant and automatic queen promotion; restart activity mid-match to confirm board restore.
7. Checkers: compulsory captures and multi-jumps, king promotion, no-move win, restart activity to confirm restore.
8. Verify browser tabs, downloads, video/music controls and Private Vault remain unchanged.

Future nearby file transfer/device migration is intentionally **not included** in this games release.
