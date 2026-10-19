# Shorts Browser 9.0.0

## New in v9.0.0 — Cleaner and Updates

- The Cleaner now uses rounded category cards that adapt to phone and tablet widths, with simple labels, subtle transitions and haptic feedback.
- The Cleaner still only removes files after explicit selection and confirmation.
- **Settings → Check for updates** opens the native updater. A signed APK from the separate public GitHub Releases feed can install over a previously signed version after Android confirmation.
- **Stable signing is essential**: an old debug APK normally cannot be upgraded in-place with a new release signing key. See `RELEASE_UPDATES_GUIDE.md`.
- The source remains Node.js-free.


Standalone, **Node.js-free Android browser** with local video, music, PDF and book viewers. The application is written in Java with bundled HTML/CSS/JavaScript for the WebView home page. It does not require a server, Node.js, npm, npx, Flask, or the retired short-link media extractor. JavaScript runs inside Android WebView, not in a Node.js runtime.

## Navigation (one clear entry per function)

- **Search:** Use the editable address bar at the top of the browser. Choose its search provider under **Settings → Search engine**.
- **Browse:** Home shortcuts and recently visited websites.
- **Library:** The persistent Library button opens the native file library; the six tabs are All, Videos, Music, PDFs & books, Downloads, and Cleaner. Use the single **Open file** button in the library header for Android's file picker. The **Browse a folder** option lets you choose an accessible local directory.
- **Settings:** Change theme/search provider and manage browsing data. Theme switching is controlled in Settings, not repeated on the home page.
- **Tabs:** The tabs button opens a visual grid of page previews, with New tab and Close current actions.
- **Browser menu:** Home, Forward, Reload, Library, bookmarks, browsing history, and desktop/mobile site mode. Actions already visible in the toolbar, tabs sheet, or Settings are not repeated there.

## Video and music

The native video player has Play/Pause, ±10-second skip, Previous/Next when opened from a video list, timeline seeking, selectable playback speed, and a rotate button. Gesture controls remain active: horizontal swipe seeks, vertical swipe on the left changes player brightness, and vertical swipe on the right changes media volume. The dedicated brightness and volume *buttons* are intentionally absent; their gestures are preserved. Landscape/fullscreen and aspect-ratio handling still need validation on real Android devices.

The music player supports playlists/queues, Previous/Next, ±10-second skips, Play/Pause, seeking, cover-art swipe, and back navigation. A file opened individually has no adjacent queue items; Next/Previous are meaningful only where a queue exists.

## Storage Cleaner (new in 9.0.0)

Open **Library → Cleaner → Open Storage Cleaner**. All six cleaning options live in **one** screen:

- **Video copies / Music copies:** scan the videos or audio files Android grants the app permission to read. On Android 14, a partial video permission may scan only selected items.
- **File copies / ZIP copies:** choose a folder in Android's system picker. Both features search inside that folder and its accessible subfolders (maximum depth six); ZIP mode only checks ZIP archives.
- **Junk review:** checks for *potentially unnecessary* `.tmp`, `.bak`, `.old`, `.log` and `.cache` files in a user-chosen folder. These extensions are **not** proof that a file is unneeded.
- **Manual:** choose a folder, review files of any supported type (including videos, music, documents and ZIPs), select files individually and confirm removal.

Duplicate detection first groups candidates by size, then verifies identical **SHA-256 content hashes**; similar filenames alone are not enough. Scans are limited to 600 eligible items for responsiveness, so they are not exhaustive in huge folders. No file is preselected, and attempting to select **every copy** in an exact duplicate group is blocked. Larger videos may take some time to hash.

**Removal safety:** On Android 11+, media selected from the Videos/Music library is moved to **Android Trash** using a system-confirmation dialog. Media deletion from that view is unavailable on older Android versions; users can use their Files app instead. Files chosen through Android's folder picker are deleted only after explicit confirmation, and **may be permanently lost** depending on the document provider. The cleaner cannot erase other apps' private caches, read inaccessible folders, or scan the entire device without permission. Back up valuable items before deleting. No root or unrestricted storage permission is requested.

## Files and downloads

Library → Downloads always shows the app's Android Download Manager tracking records rather than replacing the screen with a previously selected phone folder. The tracker displays pending, running, completed, or failed transfers and can open completed files. A repeated Library search now **replaces** its results rather than stacking duplicate file rows with each typed character.

To download, open a webpage offering a **direct** media file, tap the gold download icon next to the address bar, select available files, and confirm. The browser cannot guarantee that a search result exposes a file URL. It does not bypass protected streaming services, DRM, login restrictions, or site permissions. Download only files you have permission to save.

Android scoped media permissions and the Storage Access Framework are used for phone files. Unrestricted `MANAGE_EXTERNAL_STORAGE` permission is not requested. PDF and text/EPUB reading are basic viewers, not full editors.

## Building

Requirements: JDK 17, Gradle 8.9, Android Gradle Plugin 8.5.2, and Android SDK 34. GitHub Actions installs the Android command-line tools and builds a debug APK without running npm or Node.js.

```sh
python -m unittest discover -s tests -v
python scripts/check_browser_only.py
```

For APK creation, open **GitHub → Actions → Build Android Browser APK** and download the `shorts-browser-debug-apk` artifact from a successful workflow run. Or run `gradle -p android assembleDebug --no-daemon` in an Android SDK/JDK environment.

An offline source/test pass **does not certify** a successful APK compile or device UX. See `COMPATIBILITY_REPORT.md`, `CLEANER_REPORT.md` and `DEDUPLICATION_REPORT.md` for scope and remaining checks. Termux update commands are in `ANDROID_BUILD_GUIDE.md`.
