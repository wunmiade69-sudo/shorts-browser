# Termux update guide — Shorts Browser v9.5.43

This ZIP contains **source code**, not a prebuilt APK. Back up your current project before copying files. Keep the `.git` directory and local build files in your existing checkout.

## 1. Download and stage the ZIP

Download `shorts_browser_v9_5_43_animation_studio_ux.zip` to the Android Downloads folder, then run:

```bash
termux-setup-storage
pkg update
pkg install python openjdk-17 unzip zip rsync
mkdir -p "$HOME/v9543-stage"
unzip -q "$HOME/storage/downloads/shorts_browser_v9_5_43_animation_studio_ux.zip" -d "$HOME/v9543-stage"
```

Confirm the expected source exists:

```bash
ls "$HOME/v9543-stage/shorts_upgraded/android/app/src/main/java/com/shorts/downloader/AnimationStudioActivity.java"
```

## 2. Back up and preview the update

```bash
cd "$HOME/shorts-project"
tar -czf "$HOME/shorts-backup-before-v9543.tar.gz" shorts_upgraded
rsync -avn \
  --exclude='.git/' --exclude='build/' --exclude='.gradle/' \
  "$HOME/v9543-stage/shorts_upgraded/" \
  "$HOME/shorts-project/shorts_upgraded/"
```

Review the dry-run output. It should show the updated project files, not deletions. If the source path is correct, apply it:

```bash
rsync -av \
  --exclude='.git/' --exclude='build/' --exclude='.gradle/' \
  "$HOME/v9543-stage/shorts_upgraded/" \
  "$HOME/shorts-project/shorts_upgraded/"
```

## 3. Run source checks

```bash
cd "$HOME/shorts-project/shorts_upgraded"
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
mkdir -p "$HOME/shorts-java-audit"
javac -d "$HOME/shorts-java-audit" tests/java/JavaSyntaxAudit.java
java -cp "$HOME/shorts-java-audit" JavaSyntaxAudit android/app/src/main/java/com/shorts/downloader
```

Expected results for this package: **392 Python tests pass**, the browser-only checker prints `PASS`, and the Java syntax audit reports 59 files with 0 syntax errors.

## 4. Commit only after checks pass

```bash
git status --short
git diff --check
git diff --stat
git add -A
git commit -m "Improve Animation Studio onboarding and keyframe UX"
git push origin main
```

Then verify the GitHub Actions Android build completes successfully. Download and install its APK artifact; source ZIP installation alone does not update the app on the phone.

## Device test checklist

After installing the rebuilt APK, verify: draw template enters drawing mode; Motion Graphics opens a moving editable title; Preview / Undo / Redo / Export remain accessible without horizontal scrolling; Auto-key creates X/Y keyframes at the playhead; tapping a diamond seeks to that keyframe; text can be edited; an object can be resized/recoloured/duplicated/deleted and deletion can be undone; a character can be selected by tapping whitespace inside its bounds.

The APK build and physical-device tests have not been run from this workspace.
