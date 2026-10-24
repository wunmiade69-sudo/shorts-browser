# Termux apply/build guide — Shorts Browser v9.5.30 Pro Editing

This upgrade adds usable photo crop/filter tools and a video timeline workflow before the GitHub push. It uses native Android Java; Node.js is not required.

## 1. Back up and apply the ZIP

Download `shorts_browser_v9_5_30_pro_editing.zip` into Android Downloads. Check your repo first so existing personal changes are not overwritten:

```sh
cd ~/shorts-project/shorts_upgraded
git status
```

If the working tree has uncommitted work, commit it or make a backup before proceeding. Then run:

```sh
mkdir -p ~/shorts-v9530-stage
unzip -o /sdcard/Download/shorts_browser_v9_5_30_pro_editing.zip -d ~/shorts-v9530-stage
cp -r ~/shorts-v9530-stage/shorts_upgraded/. ~/shorts-project/shorts_upgraded/
cd ~/shorts-project/shorts_upgraded
```

Change the ZIP path if Android saved it elsewhere.

## 2. Run checks before committing

```sh
cd ~/shorts-project/shorts_upgraded
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
python scripts/check_scripture_assets.py
mkdir -p "$HOME/tmp/shorts-java-syntax"
javac -d "$HOME/tmp/shorts-java-syntax" tests/java/JavaSyntaxAudit.java
java -cp "$HOME/tmp/shorts-java-syntax" JavaSyntaxAudit android/app/src/main/java
```

The scripture checker may still report 0/66 complete KJV books in local source. Ensure the GitHub Actions scripture-preparation/validation stage passes before treating the resulting APK as complete. A Java syntax pass is not a Gradle build.

## 3. Review changes, commit and push

```sh
git status
git diff --stat
git diff -- android/app/src/main/java/com/shorts/downloader/PhotoStudioActivity.java android/app/src/main/java/com/shorts/downloader/VideoStudioActivity.java
```

After checking the diff and the tests:

```sh
git add -A
git commit -m "Add pro photo and video editing controls"
git push origin main
gh run list --limit 5
```

Follow the latest Actions run with `gh run watch`. On failure, inspect `gh run view --log-failed` and fix the error before installing anything.

## 4. Release details and limits

This source is Android `versionCode 55`, `versionName 9.5.30`. Keep the same valid signing certificate as the installed app if you need an in-place update; never uninstall the existing app just to bypass a signature mismatch. Verify the signed APK package ID and SHA-256 signing fingerprint first.

Photo Studio adds Original/Vivid/Mono/Warm/Cool/Fade/Vintage looks, crop ratios, reset all, rotation, flip, text, and light/colour sliders. Video Studio adds timeline scrubbing, IN/OUT markers from playback, selected-range preview, optional mute and preview-speed settings. MP4 export remains a quick keyframe-aligned stream-copy trim; the preview speed does not alter the exported file. Multi-track editing and video effects baked into exports are not claimed in this version.

## 5. Device acceptance test

- Open Photo Studio on a narrow screen; select a photo, try all filter looks, each crop ratio, rotate/flip, reset all, compare with original and save a new copy. Confirm the original file is unchanged.
- Open Video Studio; select a video, scrub the timeline, set IN/OUT points from the playhead, preview the selected range, test supported preview speeds, export a short MP4 and play the result. Confirm that the export retains original speed and expect keyframe-aligned trim cuts.
- Verify controls stay disabled before a usable file is loaded, Back navigation works, and a low-memory phone does not get stuck during preview/export.
