# Termux guide — Shorts Browser v9.5.32

Apply and test this upgrade **before pushing to GitHub**. The project uses native Android Java; Node.js is not required.

## 1. Back up and apply the ZIP

Download `shorts_browser_v9_5_32_edit_history_project_drafts.zip` to Android's Downloads folder, then run:

```sh
cd ~/shorts-project/shorts_upgraded
git status
```

If you have uncommitted changes, back them up or commit them before copying. Extract and overlay the new source (this keeps your existing `.git` directory):

```sh
mkdir -p "$HOME/shorts-v9532-stage"
unzip -o /sdcard/Download/shorts_browser_v9_5_32_edit_history_project_drafts.zip -d "$HOME/shorts-v9532-stage"
cp -r "$HOME/shorts-v9532-stage/shorts_upgraded/." "$HOME/shorts-project/shorts_upgraded/"
cd ~/shorts-project/shorts_upgraded
```

Change the ZIP path if Android saved it in another folder.

## 2. Run all checks before committing

```sh
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
python scripts/check_scripture_assets.py
mkdir -p "$HOME/tmp/shorts-java-syntax"
javac -d "$HOME/tmp/shorts-java-syntax" tests/java/JavaSyntaxAudit.java
java -cp "$HOME/tmp/shorts-java-syntax" JavaSyntaxAudit android/app/src/main/java
```

Expected source-check results for this package: **336 tests pass**, the browser checker passes, and the Java syntax audit finds 0 errors across 47 files. The scripture checker may still report `0/66` complete KJV book files locally. Confirm the GitHub workflow successfully downloads and validates the full KJV before treating an APK artifact as complete.

A Java syntax audit is not an Android APK build. GitHub Actions must build the APK, and the exported media needs a real-device check.

## 3. Review the diff before pushing

```sh
git status
git diff --stat
git diff -- android/app/src/main/java/com/shorts/downloader/PhotoStudioActivity.java android/app/src/main/java/com/shorts/downloader/VideoStudioActivity.java android/app/build.gradle
```

Confirm the source shows `versionCode 57` and `versionName "9.5.32"`. Once you've reviewed the changes and all checks pass:

```sh
git add -A
git commit -m "Upgrade media editor history and project drafts"
git push origin main
gh run list --limit 5
```

Watch the newest workflow with `gh run watch`. On a failed workflow, use `gh run view --log-failed` and fix the failing step before installing or distributing the APK.

## 4. New features

- **Photo Studio:** Undo/Redo with up to 30 edit snapshots, warm/cool colour temperature, and white/black/gold/teal frame presets.
- **Video Studio:** Save/load JSON project drafts and move/remove individual kept cut segments.
- Draft files store local document URI references, not copies of the source media. Keep the source video and soundtrack available on the same device/account.
- Video output remains keyframe-aligned stream-copy. Soundtrack mode replaces the original audio; it does not mix tracks or apply fades/volume automation.

## 5. Manual device test checklist

1. Open an image, apply a look, temperature, frame and caption, then press Undo and Redo several times. Confirm the preview and slider labels track the restored values. Save JPEG and PNG copies and verify the source remains untouched.
2. Open a short video; set IN/OUT, queue at least two segments, reorder one and remove another. Export and play the MP4.
3. Save a project draft, leave Studio, return and load the draft. Confirm range, mute choice, soundtrack selection and cut order restore. Test an unavailable source URI and make sure the app shows a clear error instead of crashing.
4. Verify the eventual APK signing certificate matches the installed app before updating. Do not uninstall to bypass a signature mismatch.
