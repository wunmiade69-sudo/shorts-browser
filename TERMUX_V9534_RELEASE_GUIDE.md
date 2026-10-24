# Termux guide — v9.5.34 Video Studio startup and history-clear fix

This patch has **versionName 9.5.34** and **versionCode 59**. Apply it to the existing Git repository; do not replace the repository or delete `.git`.

## 1. Download the ZIP

Save `shorts_browser_v9_5_34_video_startup_history_clear.zip` into Android's `Download` folder.

## 2. Check and back up the current working tree

```bash
cd ~/shorts-project/shorts_upgraded
git status --short
```

If you have uncommitted work you want to keep, stop and commit/back it up first. Make a source backup:

```bash
cd ~/shorts-project
tar --exclude='.git' -czf "$HOME/shorts-before-v9534-$(date +%Y%m%d-%H%M%S).tar.gz" shorts_upgraded
```

## 3. Extract and apply the source

```bash
termux-setup-storage
mkdir -p "$HOME/shorts-v9534-stage"
unzip -t /sdcard/Download/shorts_browser_v9_5_34_video_startup_history_clear.zip
unzip -o /sdcard/Download/shorts_browser_v9_5_34_video_startup_history_clear.zip -d "$HOME/shorts-v9534-stage"
cp -a "$HOME/shorts-v9534-stage/shorts_upgraded/." "$HOME/shorts-project/shorts_upgraded/"
cd ~/shorts-project/shorts_upgraded
```

If the downloaded filename/path differs, adjust it before running `unzip`.

## 4. Run validation

```bash
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
python scripts/check_scripture_assets.py
mkdir -p "$HOME/tmp/shorts-java-syntax"
javac -d "$HOME/tmp/shorts-java-syntax" tests/java/JavaSyntaxAudit.java
java -cp "$HOME/tmp/shorts-java-syntax" JavaSyntaxAudit android/app/src/main/java
git diff --check
grep -n 'versionCode\|versionName' android/app/build.gradle
```

Expected: 344 tests pass, browser source checker passes, Java syntax audit reports 49 files and zero syntax errors, versionCode 59 and versionName 9.5.34. The scripture audit may still report 0/66 complete KJV book files; this is a separate content/build pipeline issue.

## 5. Review, commit and push

```bash
git status --short
git diff --stat
git diff -- android/app/src/main/java/com/shorts/downloader/MainActivity.java android/app/src/main/java/com/shorts/downloader/VideoStudioActivity.java
```

If the changes are the intended ones and tests pass:

```bash
git add -A
git commit -m "Fix video editor startup and persistent history clearing"
git push origin main
```

## 6. Check the real GitHub build

```bash
gh run list --repo wunmiade69-sudo/shorts-browser --limit 5
```

Copy the complete run ID and use:

```bash
gh run watch RUN_ID --repo wunmiade69-sudo/shorts-browser
```

If it fails:

```bash
gh run view RUN_ID --repo wunmiade69-sudo/shorts-browser --log-failed
```

Do not install a replacement APK until the build succeeds and the signing certificate is compatible with the currently installed app.

## 7. Test the two reported issues

1. Open Media Studio → Video Studio. Confirm it stays open and responds. Select a normal MP4 and confirm the preview displays picture and sound.
2. Visit a website, clear browsing history, leave the app, reopen it, and check History and the home-page recent-sites panel. Restored open tabs should not repopulate history unless you navigate to a page again.

If Video Studio still freezes, capture the device log before trying another source patch:

```bash
pkg install android-tools
logcat -c
am force-stop com.shorts.downloader
monkey -p com.shorts.downloader 1
```

Then reproduce Media Studio → Video Studio. Return to Termux and run:

```bash
logcat -d -t 5000 | grep -iE 'FATAL EXCEPTION|ANR in|com\.shorts\.downloader|VideoStudioActivity|TextureView|OutOfMemory|AndroidRuntime' | tail -180
```

If Android denies access to the logs, use the Android bug report/logcat capture flow and share the `FATAL EXCEPTION` or `ANR in com.shorts.downloader` section. That trace is necessary to identify any remaining device-specific launch failure.
