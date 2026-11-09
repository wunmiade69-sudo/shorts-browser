# Shorts Browser v9.5.26 — animated reading and usability upgrades

## Added

- **Continue reading:** stores the last-opened chapter, Quran surah, or hymn key locally and provides a Continue card from the Reading Library start screen. Clearing this shortcut does not delete bookmarks or notes.
- **Find in this reading:** filters visible verses/stanzas in the currently open book, surah, or hymn and displays the match count.
- **Tap-to-highlight:** taps or keyboard activation toggle a local highlight on an individual verse/line. Highlights are stored in local browser storage and can be removed by tapping again.
- **Reader theme:** a top-bar control switches the reader between dark and light themes, remembering the selection on this device.
- **Motion polish:** staggered, short entrance transitions are added to the launcher, faith cards, verse list, and game tiles. CSS animations/transitions are disabled under `prefers-reduced-motion: reduce`.
- **Release metadata:** Android version is now `9.5.26`, versionCode `51`.

## Existing capabilities retained

Church/study notes, note search, import/export backup, saved readings, chapter navigation, font-size control, Quran browsing, existing local games, Tic-Tac-Toe friend pass-and-play rounds, downloads, Private Vault and Send & Receive remain in the source project. No backend, Node.js runtime, npm package or server was added.

## Limitations and release validation

- The source archive does not include the 66 KJV chapter-text files. The GitHub Actions workflow downloads and validates the public-domain KJV corpus before assembling the APK. Do not publish/install an APK from a failed workflow or a run that skips this complete-KJV validation.
- Quran text in this edition is Arabic only; an English translation is not bundled.
- The C&S collection is not bundled. The rights holder explicitly declined redistribution. The online collection links and generic user-authorized hymn import are retained.
- Automated check result in this workspace: 309 Python tests passed; `node --check` passed for browser, reader and game JavaScript; `scripts/check_browser_only.py` passed; Java syntax audit and a full Gradle/APK build were not run here.
- Test results do not replace installing the generated APK on a real Android device and checking navigation, file-transfer pairing, notes, bookmarks, theming, and reduced-motion behavior.
