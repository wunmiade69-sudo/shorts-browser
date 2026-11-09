# Termux guide — Shorts Browser v9.5.41 Animation Studio exports

This is the **source update ZIP**, not an APK. The update adds MP4/GIF export, mixed audio in MP4, editable project ZIP packages, and the Video Studio handoff. Do not overwrite your working repository until you have made a backup and reviewed the files.

## 1. Put the ZIP in Downloads

Download `shorts_browser_v9_5_41_animation_studio_exports.zip` to the Android device's `Download` folder.

## 2. Prepare Termux

```sh
termux-setup-storage
pkg update
pkg install unzip python openjdk-17 git gh rsync
```

If a package is already installed, Termux may say there is nothing to do.

## 3. Extract into a staging folder first

```sh
mkdir -p ~/shorts-v9541-staging
cp /sdcard/Download/shorts_browser_v9_5_41_animation_studio_exports.zip ~/shorts-v9541-staging/
cd ~/shorts-v9541-staging
unzip -q shorts_browser_v9_5_41_animation_studio_exports.zip -d extracted
ls extracted/shorts_upgraded
```

Make sure the staged tree includes `android/`, `tests/`, `scripts/`, and this guide before proceeding.

## 4. Back up your existing checkout

Set `REPO` to the actual path of your current cloned repository. The path below is an example based on a common project layout—adjust it if your checkout is elsewhere.

```sh
export REPO="$HOME/shorts-project/shorts_upgraded"
export SRC="$HOME/shorts-v9541-staging/extracted/shorts_upgraded"

[ -d "$REPO/.git" ] || { echo "STOP: REPO is not a Git checkout: $REPO"; exit 1; }
[ -f "$SRC/android/app/build.gradle" ] || { echo "STOP: staged source ZIP does not look complete"; exit 1; }

BACKUP="${REPO}.backup-v9.5.41-$(date +%Y%m%d-%H%M%S)"
cp -a "$REPO" "$BACKUP"
echo "Backup created: $BACKUP"
```

## 5. Review before merging

```sh
diff -ru --exclude=.git "$REPO/android/app/src/main/java/com/shorts/downloader" \
  "$SRC/android/app/src/main/java/com/shorts/downloader" | less
```

Exit `less` with `q`. This shows differences; it does not modify your working checkout.

## 6. Merge staged files without replacing `.git`

Only do this after you have reviewed the diff and confirmed that the staging tree is the update you want.

```sh
rsync -a --exclude='.git/' "$SRC/" "$REPO/"
cd "$REPO"
```

Do not delete your repository or copy over its `.git` directory. Do not discard local work you still need. If the repo already has uncommitted changes, stop and reconcile them before merging.

## 7. Run the project checks

```sh
python -m unittest discover -s tests -q
python scripts/check_browser_only.py

mkdir -p /tmp/shorts-java-audit
javac -d /tmp/shorts-java-audit tests/java/JavaSyntaxAudit.java
java -cp /tmp/shorts-java-audit JavaSyntaxAudit android/app/src/main/java

javac -d /tmp/shorts-java-audit \
  android/app/src/main/java/com/shorts/downloader/AnimationProject.java \
  android/app/src/main/java/com/shorts/downloader/AnimationEvaluator.java \
  tests/java/AnimationEvaluatorTest.java
java -cp /tmp/shorts-java-audit com.shorts.downloader.AnimationEvaluatorTest

javac -d /tmp/shorts-java-audit \
  android/app/src/main/java/com/shorts/downloader/AnimationGifWriter.java \
  tests/java/AnimationGifWriterTest.java
java -cp /tmp/shorts-java-audit com.shorts.downloader.AnimationGifWriterTest

grep -n 'versionCode\|versionName' android/app/build.gradle
git diff --check
git status --short
git diff --stat
```

The source bundle was validated in its build workspace with 383 Python tests, the browser-only checker, a parser-based syntax audit of 59 Java files, and the pure-Java evaluator/GIF writer tests. Run the commands above again in your checkout; do not assume their success from the previous run.

The syntax audit is not an Android build. It cannot verify Android SDK method linkage or whether a phone's H.264/AAC codecs accept the chosen formats.

## 8. Build and test the Android APK

Use your repository's configured Android Gradle build or existing GitHub Actions workflow. This workspace did not have a working Android SDK/Gradle toolchain, so no APK is included or claimed as built.

If you build through GitHub Actions, first inspect your workflow names and status:

```sh
gh run list --repo wunmiade69-sudo/shorts-browser --limit 5
```

Then watch the actual run ID returned by that command:

```sh
gh run watch RUN_ID --repo wunmiade69-sudo/shorts-browser
```

Replace `RUN_ID` with the numeric ID from your output. If the run fails, inspect its failure log before making any push or release decision:

```sh
gh run view RUN_ID --repo wunmiade69-sudo/shorts-browser --log-failed
```

Do not guess artifact names; inspect the workflow run and its published artifacts.

## 9. Review, commit, and push only after checks pass

```sh
git status --short
git diff --check
git diff --stat
```

Open the changed-file list and diff. If the update is expected and your tests passed, you can commit and push using your normal workflow, for example:

```sh
git add -A
git commit -m "Add Animation Studio MP4 and GIF exports"
git push origin main
```

**Do not commit or push if tests fail, you see unrelated changes, or you have not reconciled your prior local work.**

## 10. Device test checklist

Test on the oldest Android version the app supports and on a current Android device:

- Create a project, draw several frames, save and reopen it.
- Export a GIF and verify playback/looping.
- Export an MP4 without audio.
- Import an audio file, adjust trim and volume, and export MP4 with sound.
- Cancel an export and verify the editable project remains safe.
- Export/import an editable project ZIP with both image and audio assets.
- Choose **Open in Video Studio** after MP4 export.
- Try low available storage, a longer project, and a phone whose encoder does not expose the expected H.264 format.

If export fails, keep the saved project and capture the exact error message before attempting a code change.
