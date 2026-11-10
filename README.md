# Shorts Browser v9.5.47 — advanced Video Studio

The current source release is **9.5.47** (`versionCode 72`), targeting **Android 16 / API 36**. The home screen now opens without the browser toolbar; Search the web opens a separate searchable page with on-device recent searches and explicit Back-to-home navigation. See [`V9_5_47_DEDICATED_SEARCH.md`](V9_5_47_DEDICATED_SEARCH.md). This update replaces the stream-copy video export with a Media3 Transformer composition pipeline and adds filters, crop presets, constant slow/fast motion, timed SRT subtitles, animated title text, sequential extra video clips, independently adjustable audio layers, mix fades, bitrate profiles and 480p/720p/1080p output. The editor includes lane summaries, track management, undo/redo and version-2 drafts while retaining version-1 draft compatibility.

The previous Android 16 readiness work remains: Android Gradle Plugin 8.13.2 / Gradle 8.13, API 36 CI setup, shared edge-to-edge safe areas for status/navigation bars, display cutouts and keyboard, QR camera safe-area handling, and Android 15+ `dataSync` timeout recovery. The earlier Video Studio export safety and Animation Studio document-permission hand-off improvements are also retained.

**Current validation:** 424 automated Python tests pass and the standalone-browser consistency checker passes. The Android SDK and Gradle executable are not available in this workspace, so a complete APK build and real-device tests have not been performed. The source ZIP intentionally omits the 66 full KJV book files; CI must download and validate them before packaging, and the Gradle guard blocks incomplete builds. Follow the GitHub Actions Android build and verify the APK on physical Android phones before release.

See [`REVIEW_AND_UPGRADE_NOTES.md`](REVIEW_AND_UPGRADE_NOTES.md) for the feature matrix, limitations and validation details, and [`V9_5_44_ANDROID16_READINESS.md`](V9_5_44_ANDROID16_READINESS.md) for the earlier Android 16 migration checks.

---

# Shorts Browser v9.5.40 — Animation Studio engine foundation

The v9.5.40 source adds a native Animation Studio editor foundation to Media Studio. It includes a deterministic keyframe evaluator, shared Canvas renderer, editable project model, local autosaving, freehand frame clips, basic character parts, text/shapes/images, motion presets, timeline scrubbing and local audio preview. Existing Photo Studio and Video Studio remain separate. **MP4/GIF encoding, full audio mixing during export and device validation are not part of this milestone yet.**

**Validation:** pure-Java animation evaluator tests, Python source-contract tests and the Java syntax audit are run for this source. A full Android APK build and real-device tests still require a configured Android SDK/GitHub Actions build and phone verification.

See [`V9_5_40_ANIMATION_STUDIO_ENGINE.md`](V9_5_40_ANIMATION_STUDIO_ENGINE.md) and [`TERMUX_V9540_ANIMATION_STUDIO.md`](TERMUX_V9540_ANIMATION_STUDIO.md) for scope, limitations and Termux steps. The previous v9.5.39 Storage Cleaner update remains documented in [`V9_5_39_STORAGE_CLEANER_COMPACT_HELP.md`](V9_5_39_STORAGE_CLEANER_COMPACT_HELP.md).

---


The v9.5.33 native Media Studio update adds **Photo Studio undo/redo** (up to 30 compact edit states), warm/cool colour-temperature adjustment and white/black/gold/teal frame presets. These additions join existing filters, crop ratios, rotation/flip, brightness/contrast/saturation, vignette, caption styling, original comparison and JPEG/PNG export. Undo history stores edit settings rather than extra bitmap copies to reduce memory use.

Video Studio now lets users save and load a small JSON **project draft** containing the video/soundtrack document references, mute preference, selected IN/OUT range and ordered cut list. Cut segments can be moved earlier/later or removed individually. Project drafts reference media rather than embedding it, so the original files must remain accessible on the same device/account. The existing stream-copy export remains keyframe-aligned; soundtrack export still replaces rather than mixes the original audio and accepts compatible AAC/M4A sources only.

Validation: run `python -m unittest discover -s tests -q`, `python scripts/check_browser_only.py`, and the Java syntax audit, then verify the GitHub Actions Android build and test the APK on a real phone. This workspace has no configured Android SDK, so source tests are not a substitute for an APK/device test. The local KJV checker still reports 0/66 complete book files; the GitHub scripture-preparation stage must pass before the APK is considered complete.

See [`V9_5_34_VIDEO_STARTUP_HISTORY_CLEAR.md`](V9_5_34_VIDEO_STARTUP_HISTORY_CLEAR.md) and [`TERMUX_V9534_RELEASE_GUIDE.md`](TERMUX_V9534_RELEASE_GUIDE.md) for the current maintenance changes and Termux steps.
---

# Current update: Shorts Browser v9.5.26 — animated reading and usability upgrades

The Reading Library now remembers the last chapter, surah or hymn you opened and offers a one-tap **Continue reading** card. While reading, users can search within the current chapter/surah/hymn, tap verses to add or remove local highlights, adjust text size, and switch between persistent dark and light reading themes. Reader, home launcher and games screens use lightweight entrance/touch animations and respect Android/browser reduced-motion preferences.

The Reading Library keeps separate **Christian Section** and **Muslim Section** areas. Christian Section contains the KJV book/chapter reader, 26 English public-domain hymn-text entries, 10 original Yoruba hymn selections, official C&S hymn-source links, church notes and saved readings. The app does **not** bundle the C&S collection after the rights holder said it cannot be shared or redistributed. Import only hymn files you are authorised to store. Muslim Section contains Arabic Quran text for 114 surahs and 6,236 ayahs offline.

The full KJV verse files are downloaded and validated by GitHub Actions before APK compilation; they are not all embedded in this source ZIP. **At the v9.5.26 release checkpoint:** 309 automated tests passed, JavaScript syntax checks passed, the standalone-browser checker passed, and the asset checker confirmed the Quran data. The local asset checker reports 0/66 KJV files because it has not run the network download step; the GitHub Actions workflow must pass `prepare_kjv.py` and complete-KJV validation before its APK artifact is considered ready. APK compilation and physical-device UX are not verified in this workspace.

See [`V9_5_26_ANIMATED_READER_UPGRADES.md`](V9_5_26_ANIMATED_READER_UPGRADES.md) and [`TERMUX_V9526_RELEASE_GUIDE.md`](TERMUX_V9526_RELEASE_GUIDE.md) for changes and install/push instructions.

---

## v9.5.19 — Transfer stability and Bible reading room

Shorts Transfer now performs graceful socket shutdown on a background worker, prevents abandoned radar animations, and shows a clear disconnected state instead of an unexpected return to the home screen. A new separate Bible reading room offers selected offline King James Version readings, saved verses, personal notes and a seven-day plan. The full Bible remains available by opening the public-domain eBible.org edition online. See `V9_5_19_TRANSFER_STABILITY_BIBLE.md` and `TERMUX_V9519_TRANSFER_BIBLE.md`. APK compilation and real Android two-device tests are still required.

**Current source release: v9.5.17 — Shorts Transfer (Android-to-Android local Wi-Fi prototype).**

The experimental Xender-style transfer flow replaces the v9.5.16 Quick Share handoff. It offers
QR pairing, optional local-only hotspot, encrypted streams, user approval, progress, received
files and history. The existing browser, eight offline games, managed downloads, biometric
unlock and Private Vault remain in place.

**Status:** 240 source/JVM regression tests passing; full Android APK build and two-device
interoperability/security tests not yet completed. This is a prototype, **not** certified for
production transfers. See [v9.5.17 release/testing notes](V9_5_17_LOCAL_TRANSFER.md).

**Current source release: v9.5.16 — Nearby Transfer handoff and updated animated Guide.** Preserves the v9.5.15 eight games, browser, downloads, biometrics, and Private Vault. See [`V9_5_16_NEARBY_AND_GUIDE.md`](V9_5_16_NEARBY_AND_GUIDE.md).

## v9.5.16 — Nearby Transfer and animated Guide (2026-10-21)

- Native Android Quick Share file-picker/share-sheet handoff for selected files, with clear receive instructions.
- New home and Settings links; six-step animated Guide covers downloads, library, games, sharing and privacy.
- Does not replace or alter stored games, downloads, passwords, vault data or browser tabs.
- Read [v9.5.16 release notes](V9_5_16_NEARBY_AND_GUIDE.md) for limits and a phone-testing checklist.

## v9.5.15 — Games UX and two more games (2026-10-21)

Eight offline games (Snake, 2048, Tic-Tac-Toe, Memory Match, Chess, Checkers, Connect Four and Sudoku), with swipe-first controls, optional arrows, a How to play button on all eight screens, Tic-Tac-Toe Friend/Computer modes, Connect Four Friend/Computer modes and Sudoku difficulties, pencil notes, hints and auto-save. No network or advertising dependencies; APK build and phone testing are still pending.

**Current source release: v9.5.14 — Six offline games.** This updates the working v9.5.13 hotfix without replacing the browser, downloads or vault. See [`V9_5_14_OFFLINE_GAMES.md`](V9_5_14_OFFLINE_GAMES.md) for features and device test steps.

## v9.5.14 — Offline Games (2026-10-21)

Adds six fully bundled local games: Snake, 2048, Tic-Tac-Toe vs CPU, Memory Match, Chess and Checkers (both pass-and-play). Accessible from Home → Offline Games or the browser menu. No account, data connection, ads, file/media permissions, or additional packages are needed. Games save scores and 2048/chess/checkers in-progress boards using local WebView storage. Not an APK build; Android compilation and device verification still need to complete.

# Shorts Browser 9.5.14 — Offline Games

## v9.5.13 build hotfix (2026-10-21)

Corrects an undeclared Java `currentType` reference introduced in the video/music download selector. Category switching also clears hidden file selections so another type cannot be accidentally downloaded. Version code stays at **38** because the v9.5.13 APK never successfully built. See `V9_5_13_BUILD_HOTFIX.md`.

## v9.5.13 — Media library and download controls

Videos and Music now have file menus (share, rename, ZIP, details, delete), top-bar list/grid and sorting, and confirmed bulk deletion. Downloads provide visible file actions and a new direct-file transfer engine with manual pause and server-supported byte-range resume; previous Android-managed transfers retain their existing automatic pause/resume behavior. The browser's page-download panel now has a Videos filter for legally downloadable direct video files. **APK build and device checks are pending.** See `V9_5_13_MEDIA_DOWNLOADS.md`.

## v9.5.12 — Fingerprint and wording update

Adds a separately authenticated Android Keystore fingerprint-key wrapping format for phones that reject the older GCM fingerprint CryptoObject operation. Previous biometric records and vault file encryption remain intact. User-facing labels for Vault, Library, Downloads, Cleaner and browser home are shorter and more natural. **The change still requires a real Android APK build and fingerprint test.** The vault should always remain accessible by PIN or recovery password if biometric authorization fails.

## Earlier releases

The v9.3 release introduced private tabs (Android 9+), Wi-Fi-only download preference, local-video Picture-in-Picture (Android 8+) and optional SRT subtitles, a storage overview and large-file review, a Library music mini-player, queue reordering and playlist search, and backup/restore of bookmarks and saved music lists. It also adds opt-in publication of consistently signed APK updates via GitHub Releases. See `V9_3_RELEASE_NOTES.md` and `RELEASE_UPDATES_GUIDE.md` for supported devices and important limitations.

## New in v9.5.1 — direct download reliability

Improved download link detection from site-provided buttons, media tags, page metadata and same-origin frames; added a paste-link action and truthful queue reporting. See `V9_5_1_DOWNLOAD_FIX.md`.

## v9.5.0 — visual experience

The home screen now has a distinct **Shorts Browser** charcoal-and-gold design, clear Explore cards (Downloads, Music, Videos and Cleaner), quick website links, and an accessible four-item start-page navigation bar. The single native address field remains the source of truth for searches. Tap the prominent home search card to focus it instead of creating a second search field.

A three-step **first-launch guide** introduces browsing, the Library and privacy. It is skippable, saves completion only on the device and can be reopened with **Guide** beside the logo. Android's window background displays the updated app icon while the native browser activity starts; this is a static native splash, not a separate login flow. The updated icon, splash, Java native activity surfaces, dark dialogs and Settings use the coordinated charcoal/amber/teal palette. Light-mode styling remains available for the WebView home/settings pages.

The four bottom shortcuts appear on the app's bundled start page; external websites remain full-page, with the native top address/tabs/menu controls. The Library, downloads, Cleaner, native music/video players, browser privacy and signed-release preparation retain their pre-existing implementations. No extra runtime, broad storage access or account requirement was added.

See `V9_5_RELEASE_NOTES.md` for checks and limitations. APK compilation and real-device usability require a GitHub Actions build and phone tests.

## Previously in v9.4.0 — safer downloads, cleaner rechecks, privacy controls and diagnostics

The v9.4 update separates **Remove from list** (keeps the file and running transfer), **Cancel download** (stops an unfinished transfer), and **Delete downloaded file** (requires a separate, explicit confirmation). The Downloads screen also explains Wi-Fi/network pauses and common HTTP errors.

For selected-folder cleanup, the Cleaner checks a file's size and, when a matching copy was found, its SHA-256 fingerprint again before deleting it. A file changed after scanning is skipped. Media Trash still goes through Android's own consent dialog.

The built-in browser blocks third-party cookies by default; **Settings → Website cookies** can allow them if a site needs them for login. **Settings → App diagnostics** displays the app version, Android/WebView versions and broad storage status without collecting or uploading browsing history or filenames. Clearing browsing history also clears in-memory tab back/forward lists.

The signed-release workflow now requires all five key/certificate secrets together and rejects tags that do not match the Android version. The in-app update checker still needs an actual public release feed and cannot silently install updates.


- **Select all extras** in the Cleaner marks only extra copies, keeping one file unselected in every duplicate group. **Clear** undoes bulk selections. Deletion still needs confirmation.
- **ZIP files** opens a list of completed ZIP downloads saved by Shorts Browser. You can choose an Android-accessible folder to view and review additional ZIPs; the chosen folder is remembered when Android grants lasting access. Android 11+ may restrict selecting the root Downloads folder.
- **Background music** uses a foreground media playback service. Playback can continue while navigating elsewhere or while the screen is locked, with previous, pause/play, next and stop controls in the system notification. The service stops if Android or the user stops it.
- **Shuffle, Repeat, Queue and Sleep timer** are available in the music player. Queue displays playable local tracks, and selected entries can be opened directly.
- **Saved websites** appear as cards with **Open website** and **Remove** actions. The browser menu uses the same dark rounded design as the rest of the app.
- The video player's previous, next, play/pause and rotate buttons use Android vector artwork for consistent size and alignment; brightness and volume remain swipe gestures.
- The page-download scanner now avoids listing ordinary watch pages as direct file downloads. Websites must supply actual downloadable files; protected streams remain unsupported.
- Node.js is not required for app operation or building the Android APK.

Standalone, **Node.js-free Android browser** with local video, music, PDF and book viewers. The application is written in Java with bundled HTML/CSS/JavaScript for the WebView home page. It does not require a server, Node.js, npm, npx, Flask, or the retired short-link media extractor. JavaScript runs inside Android WebView, not in a Node.js runtime.

## Navigation (one clear entry per function)

- **Search:** Use the editable address bar at the top of the browser. Choose its search provider under **Settings → Search engine**.
- **Browse:** Home shortcuts and recently visited websites.
- **Library:** The start-page Library button opens the native file library; the tabs are All, Videos, Music, PDFs & books and Cleaner; Downloads has its own screen. Use the single **Open file** button in the library header for Android's file picker. The **Browse a folder** option lets you choose an accessible local directory.
- **Settings:** Change theme/search provider and manage browsing data. Theme switching is controlled in Settings, not repeated on the home page.
- **Tabs:** The tabs button opens a visual grid of page previews, with New tab and Close current actions.
- **Browser menu:** Home, Forward, Reload, Save bookmark, Bookmarks, History, and desktop/mobile site mode. Library is accessed from the persistent bottom navigation, not repeated in the menu.

## Video and music

The native video player has Play/Pause, ±10-second skip, Previous/Next when opened from a video list, timeline seeking, selectable playback speed, and a rotate button. Gesture controls remain active: horizontal swipe seeks, vertical swipe on the left changes player brightness, and vertical swipe on the right changes media volume. The dedicated brightness and volume *buttons* are intentionally absent; their gestures are preserved. Landscape/fullscreen and aspect-ratio handling still need validation on real Android devices.

The music player supports playlists/queues, Previous/Next, ±10-second skips, Play/Pause, seeking, cover-art swipe, Shuffle, Repeat off/all/one, a 15/30/60-minute sleep timer, and back navigation. A file opened individually has no adjacent queue items. The foreground playback service keeps local music playing when the player screen is closed; Android shows playback controls in its system notification. Users can stop the service from that notification.

## Storage Cleaner

Open **Library → Cleaner → Open Storage Cleaner**. All six cleaning options live in **one** screen:

- **Video copies / Music copies:** scan the videos or audio files Android grants the app permission to read. On Android 14, a partial video permission may scan only selected items.
- **File copies:** choose a folder in Android's system picker and check exact copies in that folder and accessible subfolders (maximum depth six).
- **ZIPs:** completed ZIPs downloaded through Shorts Browser appear immediately. Select **Change folder** to include ZIPs from another Android-accessible folder. ZIPs are listed even if they have no duplicate; exact copies are identified by content checks. Android's system picker cannot grant unrestricted storage access.
- **Junk review:** checks for *potentially unnecessary* `.tmp`, `.bak`, `.old`, `.log` and `.cache` files in a user-chosen folder. These extensions are **not** proof that a file is unneeded.
- **Manual:** choose a folder, review files of any supported type (including videos, music, documents and ZIPs), select files individually and confirm removal.

Duplicate detection first groups candidates by size, then verifies identical **SHA-256 content hashes**; similar filenames alone are not enough. Scans are limited to 600 eligible items for responsiveness, so they are not exhaustive in huge folders. No file is preselected. **Select all extras** checks one fewer item per duplicate group, keeping one copy, and **Clear** removes the selection. Attempting to select **every copy** in an exact duplicate group is blocked. Larger videos may take some time to hash.

**Removal safety:** On Android 11+, media selected from the Videos/Music library is moved to **Android Trash** using a system-confirmation dialog. Media deletion from that view is unavailable on older Android versions; users can use their Files app instead. Files chosen through Android's folder picker, as well as ZIP downloads owned by Shorts Browser, are removed only after explicit confirmation and **may be permanently lost**. Removing an app-owned ZIP download also removes its Download Manager record. The cleaner cannot erase other apps' private caches, read inaccessible folders, or scan the entire device without permission. Back up valuable items before deleting. No root or unrestricted storage permission is requested.

## Files and downloads

Library → Downloads always shows the app's Android Download Manager tracking records rather than replacing the screen with a previously selected phone folder. The tracker displays pending, running, completed, or failed transfers and can open completed files. A repeated Library search now **replaces** its results rather than stacking duplicate file rows with each typed character.

To download, open a webpage offering a **direct** media file, tap the gold download icon next to the address bar, select available files, and confirm. The browser cannot guarantee that a search result exposes a file URL. It does not bypass protected streaming services, DRM, login restrictions, or site permissions. Download only files you have permission to save.

Android scoped media permissions and the Storage Access Framework are used for phone files. Unrestricted `MANAGE_EXTERNAL_STORAGE` permission is not requested. PDF and text/EPUB reading are basic viewers, not full editors.

## Building

Requirements: JDK 17, Gradle 8.13, Android Gradle Plugin 8.13.2, Android SDK Platform 36, and Android Build Tools 35.0.0. GitHub Actions installs the Android command-line tools and builds a debug APK without running npm or Node.js.

```sh
python -m unittest discover -s tests -v
python scripts/check_browser_only.py
python scripts/prepare_kjv.py
python scripts/check_scripture_assets.py --complete-kjv
```

The KJV text corpus is intentionally fetched at build time rather than duplicated in this source ZIP. The Gradle `preBuild` task now refuses to package an APK unless all 66 book files are present. For APK creation, open **GitHub → Actions → Build Android Browser APK** and download the `shorts-browser-debug-apk` artifact from a successful workflow run. Or run `gradle -p android assembleDebug --no-daemon` in an Android SDK/JDK environment after the commands above succeed.

An offline source/test pass **does not certify** a successful APK compile or device UX. See `COMPATIBILITY_REPORT.md`, `CLEANER_REPORT.md` and `DEDUPLICATION_REPORT.md` for scope and remaining checks. Termux update commands are in `ANDROID_BUILD_GUIDE.md`.



## v9.5.8 Private Vault (new)

- Open **Library → Private Vault**, the vault shortcut on the Browse start page, or **Settings → Private Vault**.
- Set a password with at least 12 characters. Import encrypted *copies* via the Android document picker; original files are not automatically deleted.
- Optionally enable fingerprint unlock from **Vault security settings** once you have authenticated with the password and enrolled a fingerprint in Android settings.
- Use **Save encrypted vault backup** before *any* uninstall, signing-key migration or device change. Restore using **Restore encrypted backup** before setting up a new vault. The backup is encrypted; fingerprints are device-bound and must be configured again.
- Photo, audio and video previews use memory (max 64 MiB). For unsupported or larger files, the user can explicitly export an **unencrypted** copy.
- Encrypted vault data is stored in Android no-backup app-private storage and is not mixed into downloads, MediaStore or Cleaner scans.

**Security warning:** Uninstalling Shorts Browser erases the on-device vault. There is no password reset and ordinary Android app backup does not include its data. The vault has not undergone independent penetration testing or a full Android build in this environment. Keep originals until encrypted backup/restore works on a test device.

## v9.5.7 Cleaner fix

The Cleaner now separates **Duplicates** from **All files**, combines ZIP archives from tracked downloads and selected folders, and uses structured deletion reviews and cached previews. See `V9_5_7_CLEANER_FIXES.md` for the Android folder-access limits and safety details.


**v9.5.25 UI polish (previous release):** Tic-Tac-Toe supports a local two-player match with alternating starters across five rounds by default, editable player labels, and settings under an SVG gear icon. Reading Library opens with Christian/Muslim choices. Send & Receive uses shorter labels with the longer connection and privacy notes in its Help dialog. No backend or Node.js runtime is added.

## v9.5.33 media editor refresh

- Replaced the Video Studio's scrolling `VideoView` preview with a native `TextureView`/`MediaPlayer` preview surface, aspect-fit sizing, explicit load/error states, and a first-frame watchdog. If playback audio starts but a video frame never arrives, playback is paused and an actionable message is shown.
- Redesigned Media Studio as a compact icon-led launcher; editing instructions are moved to the dedicated, expandable Media Tools Guide.
- Photo Studio uses a horizontal tool dock and reveals one category panel at a time (Transform, Crop, Looks, Adjust, Frame, Text).
- Video Studio keeps its preview and timeline visible while Trim, Cut & Join, Audio and Drafts controls live in separate focused panels.
- Added Android VectorDrawable XML artwork with consistent size and palette; no Node.js or extra UI framework is required.

Source checks and automated tests cover the new view hierarchy, preview failure states, vector resources, and help routing. A full Android Gradle build and actual-device rendering test are still required before release.
