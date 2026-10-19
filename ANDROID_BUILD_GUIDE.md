# Shorts Browser 8.5.0 — Termux upgrade and APK build

This release is designed to update the **existing** GitHub repository. Do not create another repository or run `git init` again. Keep the current `.git` directory.

## 1. Download and apply from Termux

Download `shorts_browser_v8_5_rotation_download_fix.zip` in ChatGPT and save it to your phone's Downloads folder.

```bash
termux-setup-storage
cd ~/shorts-project/shorts_upgraded
# Optional: back up the previous source directory outside this checkout.
cp -a ~/shorts-project/shorts_upgraded ~/shorts-project/shorts_upgraded_backup
unzip -o ~/storage/downloads/shorts_browser_v8_5_rotation_download_fix.zip -d ~/shorts-project
```

**The ZIP contains `shorts_upgraded/` as its top-level directory.** This overlays the existing files while preserving your existing Git history.

## 2. Run tests (still no Node.js)

```bash
cd ~/shorts-project/shorts_upgraded
pkg install python openjdk-17 bash -y
python -m unittest discover -s tests -v
python scripts/check_browser_only.py
bash -n scripts/install_android_sdk.sh
```

The tests check the browser markup/launcher SVG, file routes, manifest permissions, Android SDK setup via a mocked local SDK, and Java playback calculations. They do **not** compile the entire Android APK.

## 3. Upload to the current repository

```bash
cd ~/shorts-project/shorts_upgraded
git status --short
git add -A
git commit -m "Upgrade Shorts Browser v8.5.0 media and download interface"
git push origin main
```

If `git status` has no changes, confirm you extracted the correct ZIP to `~/shorts-project/`.

## 4. Build, download and install

1. Open https://github.com/wunmiade69-sudo/shorts-browser/actions
2. Open the newest **Build Android Browser APK** workflow, triggered by the commit.
3. After a green success status, download `shorts-browser-debug-apk` under **Artifacts**.
4. Extract `app-debug.apk` and install it through your phone's file manager. Android may ask you to allow installation from the file manager.
5. If the APK build fails, use `gh run list --limit 3` to get the newest run ID, then `gh run view RUN_ID --log-failed` to see the exact failure step. Don't re-run an old failed build.

If an old APK has a different debug signing certificate, uninstall the old copy before installing. This can erase app-specific data, so save important bookmarks/settings first.

## 5. Enhanced video controls

The offline film player supports:

- Tap the video once to show/hide controls; double-tap the left or right side to skip back or forward 10 seconds.
- Swipe horizontally anywhere on the video to scrub through the film, with an onscreen preview.
- Swipe vertically on the **left** side to change **screen brightness** for this player; swipe on the **right** side to change **media volume**.
- Tap the brightness (sun) or volume (music note) buttons for an accessible slider.
- Select a playback speed (0.75×, 1×, 1.25×, 1.5×, or 2×). Support depends on the file codec and device.
- Tap rotate for landscape or portrait mode.

The player's brightness change does **not** modify the Android system-wide brightness preference. Website-hosted video playback remains controlled by the website's own player.

## 6. Troubleshooting

The workflow no longer calls `android-actions/setup-android@v3` or assumes that `sdkmanager` is on `PATH`. Instead it installs pinned Android command-line tools directly and uses an absolute executable path. Its build requires internet access from the GitHub runner to retrieve the SDK, Gradle and AndroidX dependencies. These requirements cannot be fully validated offline.

## Using the new website downloads feature

1. Open a website with downloadable media files (search results alone do not guarantee files).
2. Tap **↓** beside the native browser address field.
3. Tick one or more media files, then choose **Download selected**.
4. Open **Library → Downloads** to see status and progress. Tap **Refresh downloads** for updated progress. Tap a completed file to play it.
5. For a site-provided download link, the native download confirmation also works directly.

The scanner only reads file links the current webpage exposes, and does not promise downloads from protected streaming providers.

**Upgrade APK note:** GitHub-hosted debug builds may be signed by different debug keystores. If Android refuses to install over an older debug APK, back up bookmarks/settings before uninstalling the old app. Files already saved in the public Downloads directory are not normally deleted when uninstalling the app.

## 8.5.0 device checks

1. In Music, ensure the timeline and transport controls remain at the bottom while the cover/title stay centred; use both the Next/Previous buttons and swipe gestures on the cover.
2. Test portrait videos that are **tall** (9:16) and **wide** (16:9). Both should be horizontally centred, with the controls at the lower edge; rotation should use full landscape width.
3. Confirm voice-note filenames show as “Audio recording” when Android supplies a WhatsApp-style filename.
4. In Library → Downloads verify the in-app tracker appears (if you still see “Choose your Downloads folder”, check that you actually installed the new APK rather than the older build).

A successful GitHub build confirms APK compilation, not visual perfection. Check on your device before release.

### Verify rotation and downloading

1. Open a tall video, tap Rotate, turn the phone landscape, and confirm the video remains correctly fitted and its controls remain usable. Tap Rotate again to return to portrait.
2. On a website video, enter full-screen mode, rotate the device, and exit full-screen. The browser should restore its original orientation request.
3. Test the download button on a website hosting a directly downloadable MP4 (or a link with an HTML `download` attribute). Select a file, open **Library → Downloads**, tap Refresh, and confirm that it finishes and opens.
4. Test a link without a file extension but with an explicit `download` attribute. Try downloading the same named file twice and verify both entries can complete.
5. If a website shows zero results, open the actual video page first. Sites offering only DRM streams, segmented playlists, or cross-origin embedded players may not provide direct downloadable files.
