# Termux guide — Shorts Browser v9.5.40 Animation Studio engine foundation

This guide applies to the source ZIP `shorts_browser_v9_5_40_animation_studio_engine.zip`. It does not contain a built APK. Build and phone validation are required before installing it over the existing app.

## 1. Back up your working folder

```bash
termux-setup-storage
pkg update
pkg install unzip python git openjdk-17 gh
cd ~/shorts-project
cp -a shorts_upgraded "shorts_upgraded.backup-$(date +%Y%m%d-%H%M%S)"
```

## 2. Extract and stage the ZIP

Place the ZIP in `/sdcard/Download/` first, then:

```bash
mkdir -p ~/shorts-project/stage-v9540
unzip -q /sdcard/Download/shorts_browser_v9_5_40_animation_studio_engine.zip -d ~/shorts-project/stage-v9540
ls ~/shorts-project/stage-v9540/shorts_upgraded/android/app/src/main/java/com/shorts/downloader/AnimationStudioActivity.java
```

Review before copying. If you have local edits, compare them first rather than overwriting them blindly.

```bash
diff -qr ~/shorts-project/shorts_upgraded ~/shorts-project/stage-v9540/shorts_upgraded | head -100
```

When the staged source is the intended baseline and you have checked local changes, copy/merge the staged tree into the existing repository folder. Keep the `.git` directory from the working repository; do not replace it with the ZIP.

## 3. Run source checks

From `~/shorts-project/shorts_upgraded`:

```bash
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
javac -d /tmp/shorts-java-audit tests/java/JavaSyntaxAudit.java
java -cp /tmp/shorts-java-audit JavaSyntaxAudit android/app/src/main/java
javac -d /tmp/shorts-animation-test android/app/src/main/java/com/shorts/downloader/AnimationProject.java android/app/src/main/java/com/shorts/downloader/AnimationEvaluator.java tests/java/AnimationEvaluatorTest.java
java -cp /tmp/shorts-animation-test com.shorts.downloader.AnimationEvaluatorTest
git diff --check
git status --short
git diff --stat
```

The Java syntax audit does not prove the Android project compiles. The current environment used to prepare this ZIP did not have Android SDK/Gradle installed.

## 4. Build using the existing GitHub Actions workflow

```bash
git add -A
git commit -m "Add Animation Studio engine foundation"
git push origin main
gh run list --repo wunmiade69-sudo/shorts-browser --limit 5
```

Open the newest Android workflow result and wait for every build and scripture-preparation job to finish. Download the APK artifact only when the workflow passes. If a job fails, inspect it before continuing:

```bash
gh run view RUN_ID --log-failed
```

Replace `RUN_ID` with the actual ID returned by `gh run list`. Do not push if the source tests fail or the diff includes unexpected files.

## 5. Test on the phone

Verify that Media Studio opens Animation Studio; a project can be created, saved, closed and reopened; drawing frames, text, shapes, images, character parts, keyframes, presets, Undo/Redo and audio preview work; projects survive app restart; and all existing browser, cleaner, vault, Photo Studio and Video Studio paths still work. MP4/GIF exports are not part of this milestone and should not be represented as ready.
