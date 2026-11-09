# Termux guide — Shorts Browser v9.5.31 Pro Media Editing

Apply this archive before pushing to GitHub. It uses native Android Java; Node.js is not needed.

## 1. Back up and apply

Download `shorts_browser_v9_5_31_pro_media_editors.zip` into Android Downloads, then run:

```sh
cd ~/shorts-project/shorts_upgraded
git status
```

If you have uncommitted changes, commit or back them up first. Then:

```sh
mkdir -p ~/shorts-v9531-stage
unzip -o /sdcard/Download/shorts_browser_v9_5_31_pro_media_editors.zip -d ~/shorts-v9531-stage
cp -r ~/shorts-v9531-stage/shorts_upgraded/. ~/shorts-project/shorts_upgraded/
cd ~/shorts-project/shorts_upgraded
```

Change the ZIP path if Android saved it elsewhere.

## 2. Test before committing

```sh
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
python scripts/check_scripture_assets.py
mkdir -p "$HOME/tmp/shorts-java-syntax"
javac -d "$HOME/tmp/shorts-java-syntax" tests/java/JavaSyntaxAudit.java
java -cp "$HOME/tmp/shorts-java-syntax" JavaSyntaxAudit android/app/src/main/java
```

A syntax audit is not a Gradle build. The local scripture checker may still report 0/66 complete KJV book files; make sure the GitHub Actions scripture preparation/validation stage passes before treating the APK as complete.

## 3. Review and push

```sh
git status
git diff --stat
git diff -- android/app/src/main/java/com/shorts/downloader/VideoStudioActivity.java android/app/src/main/java/com/shorts/downloader/PhotoStudioActivity.java
```

After reviewing the diff and ensuring tests pass:

```sh
git add -A
git commit -m "Upgrade photo and video editing tools"
git push origin main
gh run list --limit 5
```

Watch the latest action with `gh run watch`. If it fails, inspect `gh run view --log-failed` and fix the error before installing the APK.

## 4. v9.5.31 features and limits

- Android release: `versionCode 56`, `versionName 9.5.31`.
- Video: keep up to 20 selected ranges and join them, undo the last range, replace source audio with an M4A/AAC soundtrack and repeat short soundtracks to cover the result.
- Audio replacement is not audio mixing; no fades, volume automation, or MP3/Opus transcoding in this version.
- Video output is stream-copy/keyframe-aligned, not frame-accurate. Preview speed is preview-only, and effects/filters are not encoded into the video export.
- Photo: seven looks, crop ratios, brightness/contrast/saturation, vignette, caption colour and placement, optional caption plate, multiline caption wrapping, JPEG and PNG export.
- The original media files stay unchanged.

## 5. Device test checklist

- Test multi-cut export with two short ranges, then play the resulting MP4 and check that the join is usable.
- Test an AAC/M4A soundtrack both shorter and longer than the output video; confirm it replaces rather than mixes with original audio.
- Test unsupported MP3/Opus with a throwaway copy and confirm the app displays a clear message without crashing.
- In Photo Studio test vignette minimum/maximum, each caption style, plate on/off, PNG and JPEG saving, and confirm the original image stays unchanged.
- Verify Android install/update signature compatibility before updating an existing install. Do not uninstall to bypass a signature mismatch.
