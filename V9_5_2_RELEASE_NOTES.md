# Shorts Browser v9.5.2 — Downloads & Mini-Player

Native Android Java/Gradle source, **no Node.js required**.

## Implemented

- Rebuilt the download icon in both the Android toolbar vector and the bundled home-screen SVG, with a stronger downward arrow and a rounded tray.
- The **Downloads** section now displays only entries created through Shorts Browser's `DownloadStore`, not videos/music/documents indexed across the phone. Filters: All, Active, Completed, Failed. Wi-Fi-only preference is retained.
- Live progress uses Android `DownloadManager` bytes (downloaded and total), percentage, progress bar, and a calculated recent transfer speed. Active download cards refresh about every 1.5 seconds **without rebuilding the screen**, preserving scroll position. The total is shown as unknown if the server does not supply one; speed appears only when a measurable byte increase exists.
- Completed downloads create a Shorts Browser notification via a protected Android download-completion receiver. It verifies the transfer ID belongs to Shorts Browser and its status is `STATUS_SUCCESSFUL`, and suppresses duplicate notifications. Tap opens the completed file with an installed compatible viewer; if the file is no longer available or no viewer is installed, the app shows its Downloads section.
- Android's progress notification stays visible while downloading but its own completed alert is suppressed to avoid two completion alerts. Android 13+ needs notification permission; denying permission does not affect downloads or in-app status.
- Music mini-player has Previous, Play/Pause, Next, and a visible **× Stop** control. The X calls `stopService`, ending audio and removing the strip. The strip is hidden while browsing the dedicated Downloads section.
- Existing delete/cancel/retry confirmations remain. Removing an entry does **not** delete the file.

## Verification completed

- `python -m unittest discover -s tests -v`: 132 offline tests passed. Includes 13 JVM assertions covering byte/percentage/speed calculations.
- `python scripts/check_browser_only.py`: passed.
- `javac` plus `JavaSyntaxAudit`: 22 Java sources parsed, 0 syntax errors.
- XML, GitHub workflow and archive integrity checks completed during packaging.

## Still requires GitHub build and real-device acceptance tests

Offline checks cannot establish that the complete Android APK compiles or that an OEM's download notifications behave as expected. After pushing to GitHub, verify `assembleDebug` succeeds. Install on a test device and use a **site-authorized direct downloadable file**:

1. Download a known-size file (for example 20 MiB) and verify the Downloads tab shows increasing `X MB / 20.0 MB`, percentage, and a progress bar. Speed is only shown after a second sample and may vary.
2. Leave Shorts Browser or lock the device. After transfer completes, check the **Download complete** notification appears (when notification permission and notifications are enabled). Tap to open.
3. In Library, play music, press **×** and confirm sound and the playback notification stop; restart playback separately to ensure music remains functional.
4. Switch to Downloads; no untracked local videos/music/documents should appear. Check Active, Completed, Failed and search, including empty filters.
5. Test files with unknown Content-Length, errors, retries, cancellations and existing file names.
6. On Android 13+, both granted and denied notification permission must work without crashing. On devices with no compatible file viewer, notification should open the Downloads screen instead.

`DownloadManager` cannot expose manual pause/resume controls; Cancel and Retry remain separate operations. Embedded DRM/protected media are not bypassed.

## Source install via Termux

The ZIP contains a top-level `shorts_upgraded/` folder. Extract to `~/shorts-project`, after backing up your local project, then test and push:

```sh
cp -a ~/shorts-project/shorts_upgraded ~/shorts-project/shorts_before_v952
unzip -o ~/storage/downloads/shorts_browser_v9_5_2_download_music_upgrade.zip -d ~/shorts-project
cd ~/shorts-project/shorts_upgraded
rm -f scripts/convert_to_browser_only.sh ICON_PREVIEW.png
python -m unittest discover -s tests -v
python scripts/check_browser_only.py
git add -A
git commit -m "Shorts Browser v9.5.2 live downloads and music stop"
git push origin main
```

If a previously installed APK was signed with a different key, Android will not allow a direct update over it. Back up before switching signing keys. Production updates require a stable release-signing key.
