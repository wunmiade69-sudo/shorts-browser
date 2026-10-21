# Shorts Browser v9.5.15 — Games UX upgrade + 8 bundled games

## What's changed

- **Snake:** swipe-first movement; arrow controls are hidden by default and can be enabled through **Show arrows**; selectable Easy/Normal/Fast speed; pause/resume and record score retained.
- **2048:** swipe-first movement; Undo; optional arrow buttons under **Show arrows**; score and saved board retained.
- **Tic-Tac-Toe:** **Computer** (Easy/Normal/Hard, choose X or O) or **Friend** (two players on the same phone). X starts. Mode-specific wins/draws. Existing CPU totals are retained.
- **Connect Four:** a new 7-column by 6-row gravity board, play vs local computer or with a friend on one phone, horizontal/vertical/diagonal wins, scores and match restoration.
- **Sudoku:** three difficulty levels, three unique-solution puzzles per level, fixed starting cells, pencil notes, conflicts, erase, hints, timer, best times, and automatic saving.
- **All eight games:** built-in instructions below each board and an always-visible **? How to play** button near the game title, accessible offline.
- Existing **Memory Match, Chess, Checkers** remain available. The browser, media library, downloads, fingerprint login and Private Vault sources are unchanged.

## Privacy and compatibility

All games are bundled local files inside the app. Games use a WebViewAssetLoader with restrictive CSP (`connect-src 'none'`) and reject remote requests; no JavaScript-Android bridge, game network access, account requirements, ads, or analytics were added. No Node.js runtime or npm package is required by the app or GitHub workflow.

Local game scores and boards are stored under `shorts.arcade.v1.*` in app WebView storage. Clearing application or browser site data can remove game progress. Do **not** uninstall, clear app data, or change your app's signing certificate during an update; preserve an encrypted Private Vault backup and recovery information.

Existing Tic-Tac-Toe CPU scores persist under the old keys. Old Tic-Tac-Toe sessions that don't include the new mode preference safely start a fresh match. Selecting a new Sudoku difficulty or changing Connect Four's opponent asks before resetting the active board. Sudoku and Connect Four progress are stored locally.

## Verification (development environment)

- Python regression suite: **226 passed**.
- Browser consistency audit passed (v9.5.15, versionCode 40).
- Java syntax parsing: **35 files; 0 syntax errors**.
- Chromium mobile-width UI flows exercised all newly updated game screens; Snake arrow preference, 2048 no-arrow default, Tic-Tac-Toe friend/CPU/X/O/difficulty, Connect Four disc drops and mode switch, Sudoku notes/hints/difficulty/restore passed.
- Tic-Tac-Toe Hard CPU exercised across **693 complete opponent-play branches** with no human wins; Connect Four line checks, full-column rejection and Sudoku rules checks passed.
- Nine Sudoku puzzles were generated with a unique-solution solver and individually verified in development.
- **Android Gradle APK compilation has not been executed here.** Complete build, device performance, and touch gesture behavior on the actual phone remain to be verified through GitHub Actions and Android.

## Termux instructions

Download `shorts_browser_v9_5_15_eight_games.zip` to the Android Downloads folder.

```bash
termux-setup-storage
pkg install unzip git python -y
mkdir -p ~/shorts-v9515-source
unzip -o ~/storage/downloads/shorts_browser_v9_5_15_eight_games.zip -d ~/shorts-v9515-source

# Replace this path with YOUR existing local checkout of your Shorts Browser Git repo.
cd ~/YOUR_SHORTS_REPO
git status

# Only after git status succeeds, copy the source in place while retaining .git.
cp -a ~/shorts-v9515-source/shorts_upgraded/. .
python -m unittest discover -s tests -q
python scripts/check_browser_only.py

git add -A
git commit -m "Polish offline arcade and add Connect Four Sudoku v9.5.15"
git push origin main
gh run list --limit 5
```

If `git status` reports “not a git repository”, stop and use your correct cloned checkout. Do not run `git init` over a random folder to work around it. If GitHub build fails, open the `Assemble debug APK` step and send the first Java/Gradle compiler error lines.

## Phone test checklist

1. Update **over** the existing app with the same signing certificate (avoid uninstalling). Keep Private Vault data and your backups intact.
2. Airplane mode: all eight games open; the **? How to play** help button works on each screen.
3. Snake: swipe on the board, change speed, pause/resume, enable/disable arrow pad.
4. 2048: swipe all four directions, merge tiles, Undo, reopen saved board, enable/disable arrows.
5. Tic-Tac-Toe: play Friend and Computer, choose O, exercise Easy/Normal/Hard, confirm mode-specific scores and new-game behavior.
6. Connect Four: choose Friend and Computer, alternate colored discs, win diagonally, test full columns, reopen saved board.
7. Sudoku: tap empty cells, enter digits, use Notes and Erase, use Hint, switch difficulties with confirmation, reopen saved progress.
8. Memory Match, Chess and Checkers continue to work; verify browser tabs, bookmarks, video/music downloads, media sharing and Private Vault.

## Roadmap, intentionally deferred

The games gallery can later add more bundled mini-games and a **separate, explicitly labeled Sponsored Games** area with user choice and clear distinctions between installed offline games and any online third-party games. No external game source or ad tracking is implemented in v9.5.15. Nearby phone-to-phone transfer and encrypted device migration remain future work.
