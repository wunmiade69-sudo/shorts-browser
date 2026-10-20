# Shorts Browser v9.5.6 — Real media previews

This source release builds upon v9.5.5 without Node.js.

## Changes

- Actual thumbnails from a representative frame of local videos, including recent-video cards and Continue Watching. The player uses the same thumbnail as a temporary poster while it loads.
- Embedded album art for local music rows, the Library mini-player and the full music player. When artwork is absent, the app shows its audio fallback icon rather than an unrelated picture.
- PDF first-page previews for PDFs in an Android user-selected folder, previously selected PDFs with persistent access, and completed PDF downloads. For EPUB ebooks, a real embedded cover is used when available (otherwise a document fallback).
- Completed app download cards show a file-appropriate preview for recognized MP4/MP3/PDF content, including verified `.bin` media, when the content provider permits it. Unrecognized files retain safe file-type icons.
- Reusable `MediaPreviewCache.java`: asynchronously extracts previews on a two-thread executor, uses an 8 MB in-memory LRU and a bounded 24 MB app-private hashed thumbnail cache, and ignores stale view requests. MediaStore cache keys include file size and modification time.
- Small fade-in when preview extraction finishes. Fallback icons and layout are available immediately, with no blank cards while loading.
- User-selected PDFs are remembered only when Android granted persistent read access. Other documents aren't scanned from the entire device.

## Important limits

- EPUB ebooks without a detectable embedded cover, TXT books, and encrypted/non-seekable PDFs use a document/book icon; PDF rendering needs a seekable provider.
- Some videos/codecs or protected files will not expose a preview frame. The card remains usable with a fallback.
- All preview data stays **on the device** in the app-private Android cache. Clearing the app cache removes disk thumbnails; originals are never modified.
- Media already accessed by the app is not uploaded to any server to generate previews.
- Do not mistake source/JVM tests for a successful full Android APK build. Build via GitHub Actions and test on a device.

## Suggested device checks

1. In Library > Videos, confirm videos display frames, including files with unusual aspect ratios.
2. In Library > Music, confirm embedded album art displays and files without artwork show a music icon.
3. Play a track and confirm the mini-player and full music player use artwork without stuttering.
4. Open a folder with a normal PDF and confirm the first-page preview appears; test an encrypted PDF to ensure fallback.
5. Download an authorized direct MP4, MP3 and PDF, confirm the completed cards show correct previews and **Open file** still works.
6. Reopen the Library: cached previews should appear quickly. Clear the app cache and confirm preview generation still works.
7. Verify no crashes after permission revocation or deletion of a file; verify small-screen scrolling and media playback.

## Build

```sh
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
```

Build the APK with the existing Node.js-free GitHub Actions workflow. For in-place upgrades, keep using the same persistent test/release signing certificate as the installed app. 
