# Shorts Browser v9.5.3 — Downloads & UI Corrections

This patch is based on **v9.5.2** and keeps the Android/Java-only build. JavaScript is embedded WebView UI code; **there is no Node.js runtime or build dependency**.

## Improvements

- Downloads are a focused screen. The Library category strip is hidden there; a small Library button returns to the general media library. No MediaStore phone-wide video/music listing is used for download history.
- The Wi-Fi-only preference moved to **Home → Settings → Downloads**. It affects future transfers, not those already queued. Preferences are synchronized with native Android storage.
- The full-width Refresh control is now a small button. Live byte count / percentage / speed cards remain.
- Completed downloads now show a clearly visible **Open file** button. The card also offers safe Retry/Remove/Cancel/Delete actions where appropriate.
- Download cards display AUDIO, VIDEO, PDF/document, archive, or unknown-file type labels and matching vector graphics. Download selection labels also show type hints from the site's offered URL / MIME metadata.
- For a completed file saved as `goto.bin`, the app reads up to 80 bytes of its header to **verify** common MP4, MP3, PDF, ZIP, OGG, FLAC, WAV, HTML, image, and WebM/Matroska signatures. For unknown file data the app says "UNKNOWN", never falsely claims it is playable video. A site's HTML response is explained as a webpage, not a video. The actual filename may still remain `.bin` until the website sends a meaningful filename; the app does not silently modify files.
- Tapping a completion notification now uses the verified type when opening an app-tracked completed MP3/MP4/PDF, rather than blindly sending `.bin` as an unknown type.
- Music player secondary tools (favourites, playlists, timer, equalizer, stop) are under a **More** menu. The main player retains transport controls, shuffle, repeat and queue. The Library mini-player's **X** still stops the real music service.
- Native Site Permissions and App Diagnostics dialogs now display readable, separated, styled information rows. Site settings no longer refer to the built-in `appassets.androidplatform.net` start page as though it were an external website.

## Tests performed

- Offline Python regression suite (including a new Java Virtual Machine test for file signature detection).
- Java syntax parser audit and Android XML parsing.
- Project's browser-only, Node.js-free source audit.

**Not yet confirmed:** A full Android Gradle `assembleDebug` build and physical phone / website download verification. Run GitHub Actions before installing or releasing the APK.

## Termux upgrade steps

Back up your working project first:

```sh
cp -a ~/shorts-project/shorts_upgraded ~/shorts-project/shorts_before_v953
unzip -o ~/storage/downloads/shorts_browser_v9_5_3_download_ui_fixes.zip -d ~/shorts-project
cd ~/shorts-project/shorts_upgraded
rm -f scripts/convert_to_browser_only.sh ICON_PREVIEW.png
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
git add -A
git commit -m "Shorts Browser v9.5.3 downloads and UI fixes"
git push origin main
gh run list --limit 3
```

**Test on phone:** Direct MP3/MP4 link downloads, a deliberately generic `.bin` download, a server sending HTML instead of a file, notification taps, Wi-Fi policy, tiny Refresh button, and the compact player More menu. Keep the previous APK until GitHub build succeeds.
