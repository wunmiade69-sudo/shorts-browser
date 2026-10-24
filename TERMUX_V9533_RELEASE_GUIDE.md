# Termux guide — Shorts Browser v9.5.33

This update fixes the editor layout and replaces the Video Studio preview surface. It does not require Node.js. Version is `9.5.33` (`versionCode 58`).

## 1. Protect your current work

```bash
cd ~/shorts-project/shorts_upgraded
git status --short
```

If this lists your own uncommitted work, commit or back it up before applying the ZIP. Do not discard unrelated changes.

Download `shorts_browser_v9_5_33_editor_layout_preview_fix.zip` to Android's Download folder. Then:

```bash
cd ~/shorts-project/shorts_upgraded
unzip -t /sdcard/Download/shorts_browser_v9_5_33_editor_layout_preview_fix.zip
mkdir -p "$HOME/shorts-v9533-stage"
unzip -o /sdcard/Download/shorts_browser_v9_5_33_editor_layout_preview_fix.zip -d "$HOME/shorts-v9533-stage"
```

Confirm the staged path before copying:

```bash
find "$HOME/shorts-v9533-stage" -maxdepth 2 -type f -name 'README.md' -o -name 'build.gradle'
```

Apply the source tree:

```bash
cp -r "$HOME/shorts-v9533-stage/shorts_upgraded/." "$HOME/shorts-project/shorts_upgraded/"
cd ~/shorts-project/shorts_upgraded
git diff --check
```

## 2. Run tests and source checks

```bash
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
python scripts/check_scripture_assets.py
mkdir -p "$HOME/tmp/shorts-java-syntax"
javac -d "$HOME/tmp/shorts-java-syntax" tests/java/JavaSyntaxAudit.java
java -cp "$HOME/tmp/shorts-java-syntax" JavaSyntaxAudit android/app/src/main/java
```

The scripture checker is expected to report that the KJV index exists but `0/66` full KJV book files are present in this source tree. This is a separate incomplete-content issue and should not be presented as fixed by the editor work.

## 3. Review and commit

```bash
grep -n 'versionCode\|versionName' android/app/build.gradle
git status
git diff --stat
git diff -- android/app/src/main/java/com/shorts/downloader/VideoStudioActivity.java
```

The expected release metadata is versionName `9.5.33`, versionCode `58`. Review the diff, and only then:

```bash
git add -A
git commit -m "Fix media editor preview and compact tool panels"
git push origin main
```

## 4. Verify GitHub Actions

```bash
gh run list --repo wunmiade69-sudo/shorts-browser --limit 5
```

Use the full run ID shown in the result:

```bash
gh run watch RUN_ID --repo wunmiade69-sudo/shorts-browser
```

If it fails:

```bash
gh run view RUN_ID --repo wunmiade69-sudo/shorts-browser --log-failed
```

## Device checks needed before release

1. Load a normal H.264/AAC MP4. Wait for the preview prompt to change from loading; tap Play preview and confirm a picture appears and aspect ratio is preserved.
2. Try a file known to fail. Confirm the editor shows a decoder/no-picture message rather than silently playing audio behind a blank preview.
3. Open each Photo Studio tool tab; confirm only the chosen panel appears and undo/redo, edit controls and save still work.
4. Open Trim, Cut & Join, Audio and Drafts in Video Studio; confirm the timeline remains visible and each control panel works.
5. Test on the actual low-end Android phone and OS where the issue was reported. Source-level tests cannot prove hardware decoding compatibility.

Do not uninstall the installed app to force an upgrade. Verify APK signing certificate continuity before installing over an existing release.
