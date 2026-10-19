# Shorts Browser 8.6.0 — Android browser and local library

Shorts Browser is being repurposed from the old short-link downloader into a standalone Android browser with a private local media library. **The browser APK no longer requires Termux, Flask, yt-dlp, Node.js, npm, or any local server.** Browser JavaScript runs inside Android System WebView; it is not a Node.js backend. APK builds use JDK 17, Gradle, and the Android SDK.

## New in v8.6.0 — unified icon design

- The native browser toolbar now uses bundled Android VectorDrawable icons with 44dp touch areas, haptic-free ripple feedback, accessible labels, and a highlighted download icon.
- The bundled home screen uses 20 self-contained SVG symbols for navigation, library cards, settings, recent pages and theme controls (no external icon font or CDN).
- A narrow-screen toolbar prioritizes the editable address bar. Home, Forward and Reload are always available in the browser menu.
- The existing direct-file selector is presented in a right-side panel with individual checkboxes, Select all, a selected-file count and a View downloads button. It does not change link discovery or bypass website restrictions.

## What this version is for

- **Browse the web:** Google, Bing, Brave Search, DuckDuckGo, Yahoo, Ecosia, Startpage, Ask, Yandex, AOL Search, Qwant, Mojeek, Wikipedia and YouTube search are selectable from the address bar.
- **Browser basics:** Back, Forward, Home, address/search, reload, multiple tabs, bookmarks, history, a mobile/desktop user-agent switch, full-screen website video, cookie/storage clearing and a user-invoked scan of directly downloadable links from the current webpage.
- **Local videos and films:** Lists videos Android grants access to, plays selected video files in the built-in player with gesture-based brightness, volume, scrubbing and double-tap ±10-second skip; supports full-screen web video.
- **Local music:** Lists audio files with permission and plays selected audio files in the built-in player with play/pause, a timeline, 10-second skips and a track queue with Previous/Next when opened from a music list or accessible folder. Background playback notifications are not implemented.
- **PDF reader:** Opens a selected PDF in the built-in page-by-page reader.
- **Novel and ebook reader:** Opens EPUB and TXT files in a built-in text reader with adjustable font size and saved reading position. HTML/Markdown text files are also supported.
- **File manager:** Browse a folder that you explicitly select, reopen it later, or use Android's file picker to open an individual file. The app remembers a selected library folder. Browser downloads are managed inside the Downloads section. Unsupported office formats can be handed to another compatible app.
- **Downloads:** A highlighted vector download button beside the address bar scans visible links on the open webpage for direct MP4/WebM/MOV and audio files. The slide-out selection panel shows the number found, supports choosing several files, and requires explicit confirmation. Android Download Manager saves each file to the phone's Downloads folder, while Library → Downloads shows this app's active/completed/failed downloads and opens saved files. This is not a social-media link extractor and does not bypass logins, DRM or site restrictions.

The old short-link extraction flow, link-preview card, `yt-dlp` dependency and Python server are not part of this release.

## Storage and privacy

The app uses Android's scoped media permissions for videos/music and the Storage Access Framework for PDFs, books and folders. It does not request `MANAGE_EXTERNAL_STORAGE` (“all files access”). When you choose a folder, Android grants access to that folder; you can revoke it from Android settings. Search terms are sent to the search site you select. Browser cookies and website storage stay in the WebView profile on the device.

## Build a debug APK with GitHub Actions

1. Upload/push this project to a GitHub repository.
2. Open **Actions → Build Android Browser APK → Run workflow**.
3. Download the `shorts-browser-debug-apk` artifact from the successful run and extract `app-debug.apk`.
4. Install the APK on Android. If updating an older debug-signed version fails due to a signing-key mismatch, uninstall the old APK first; files saved in public Downloads stay on the phone.

The workflow does not invoke Node.js, npm or npx. The SDK is installed via `scripts/install_android_sdk.sh`, so `sdkmanager` does not need to be preinstalled on the runner PATH. It builds with JDK 17, Gradle 8.9 and Android SDK 34. The project requires internet access during the first build to fetch AndroidX WebKit and DocumentFile.

## Local build

Open `android/` in Android Studio or run:

```bash
gradle -p android assembleDebug --no-daemon
```

This requires JDK 17, the Android SDK platform/build tools for API 34, and Gradle 8.9. The APK output is `android/app/build/outputs/apk/debug/app-debug.apk`.

## Video player (local files)

Tap to show or hide playback controls, double tap the left/right side to skip ±10 seconds, swipe horizontally to scrub, swipe up/down on the left for player brightness and on the right for media volume. Brightness and volume buttons also open an adjustable slider. Select speed from 0.75× to 2× or rotate to landscape. Video codecs and playback speed compatibility depend on the device.

## Current limitations to test

- Search-result pages and streaming providers that do not expose direct supported file URLs will show no available downloads. Sites can also refuse Download Manager requests; the app no longer tries to extract short/social-media links.
- PDF rendering is a lightweight reader with page navigation; it is not a full annotation/OCR editor.
- EPUB support is a basic text reader. Complex fixed-layout books, DRM-protected ebooks and some embedded fonts/layouts may not render exactly like a dedicated ebook app.
- Downloads depend on the website's own direct file URL, cookie/session requirements and Android Download Manager.
- The project must be built and tested on your device before describing it as production-ready.

For current test results and remaining verification requirements, see `COMPATIBILITY_REPORT.md`. For existing Termux checkouts, follow `ANDROID_BUILD_GUIDE.md`.

## Previous improvements retained

- A download arrow in the native address bar scans the currently open webpage for **direct, exposed** media files. It does not extract segmented streams, bypass subscriptions, or defeat DRM. Only download material you are allowed to save.
- Library → Downloads displays browser-initiated transfers with status and progress, and opens completed files without requiring a manual Downloads folder selection. It does not index old files downloaded by other apps.
- Music player uses a consistent dark/gold layout, cleaned-up filenames, Back, Previous, Next, −10/+10, Play/Pause and seek. Previous/Next work with music opened from the media list or a selected folder. Opening just one file has no adjacent track queue.
- In portrait, the video is fitted centrally with its aspect ratio preserved and a stable playback dock at the bottom of the screen. In landscape, the video occupies the screen and controls hide during playback.
- Library filter tabs scroll horizontally, so Downloads stays reachable on narrow phones.
- AndroidX support is explicitly enabled in `android/gradle.properties`.

**Verification:** Offline source/regression tests pass; a complete Android APK compile and real-device media/download test are still required before release.

## New in 8.5.0 — rotation and web downloads

- **Rotation:** The local video player recalculates its fitted video area after every layout or orientation change, including screen-size changes. The rotate control switches between landscape and portrait. Full-screen video on websites can follow device rotation, and the previous orientation preference is restored upon exit.
- **Download discovery:** The browser scans currently visible links, HTML media/source elements, and playing-media URLs. It also detects explicit download links whose URL has no extension and directly-addressed media files, while excluding manifest playlists and protected streams.
- **Batch selection:** The download arrow now shows how many direct media URLs were found and allows selecting several in one dialog. You must open an actual video page; search results alone generally do not expose file URLs.
- **Reliability:** New downloads use unique on-disk filenames so a second download does not fail merely because a same-named file already exists. The in-app Downloads list reports relevant Android Download Manager errors, including failed HTTP requests and insufficient space.
- **No Node.js:** Browser UI JavaScript runs only inside Android WebView. The project and CI build do not require Node.js, npm, or npx.

**Device verification remains necessary.** Some sites block direct downloads, use protected streaming formats, or require access that Android Download Manager cannot reproduce. The app does not bypass those restrictions.
