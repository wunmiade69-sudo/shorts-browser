# Termux apply/build guide — Shorts Browser v9.5.29

This update refreshes the native Media Studio, Photo Studio, Video Studio, and ZIP/APK tools. It keeps the project Android/Java based and does not require Node.js.

## 1. Back up and apply the source update

Download `shorts_browser_v9_5_29_professional_media_ui.zip` to your Android Downloads folder. Then run these commands in Termux:

```sh
cd ~/shorts-project/shorts_upgraded
git status

mkdir -p ~/shorts-v9529-stage
unzip -o /sdcard/Download/shorts_browser_v9_5_29_professional_media_ui.zip -d ~/shorts-v9529-stage
cp -r ~/shorts-v9529-stage/shorts_upgraded/. ~/shorts-project/shorts_upgraded/
cd ~/shorts-project/shorts_upgraded
```

If Android saved the ZIP in a different folder, replace `/sdcard/Download/...` with that actual path. Do not apply over uncommitted personal changes without reviewing `git status` first.

## 2. Run source tests

```sh
cd ~/shorts-project/shorts_upgraded
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
python scripts/check_scripture_assets.py
mkdir -p "$HOME/tmp/shorts-java-syntax"
javac -d "$HOME/tmp/shorts-java-syntax" tests/java/JavaSyntaxAudit.java
java -cp "$HOME/tmp/shorts-java-syntax" JavaSyntaxAudit android/app/src/main/java
```

The scripture checker can report 0/66 full KJV book files in the local source directory before the CI preparation step. Ensure GitHub Actions succeeds at the KJV download/validation step before treating the APK as complete.

## 3. Commit and push

```sh
cd ~/shorts-project/shorts_upgraded
git status
git add -A
git commit -m "Polish Media Studio tools UI and workflow"
git push origin main
gh run list --limit 5
```

If a workflow is running, follow its latest run with `gh run watch`. For a failure, use `gh run view --log-failed` and inspect the failing step. Do not assume an APK exists until the workflow produces the artifact.

## 4. Verify the APK before installing

This source uses `versionCode 54` and `versionName 9.5.29`. The new APK still needs a successful signed GitHub Actions build and device test. Before installing over your current app, verify the package ID and signing certificate match the installed build. Android should show its own install confirmation; do not uninstall the existing app simply to force an update. Keep a backup of any important local app data.

## 5. Phone acceptance checklist

- Open Home → Media Studio and verify the three tool cards fit on a narrow screen and scroll without clipping.
- Photo Studio: controls and Save a copy are disabled before selecting an image; load a photo, rotate/flip/crop, adjust the sliders, hold Compare, then save under a new name. Check that the source photo remains unchanged.
- Video Studio: controls remain disabled until a supported video loads; preview the clip, enter a short range, export MP4, and verify that the output plays. Expect keyframe-aligned rather than frame-accurate cuts.
- ZIP & APK tools: inspect a small test ZIP; verify Extract stays disabled before inspection, select a destination, ensure existing files aren't silently overwritten, and confirm APK install is an explicit Android-mediated action.
- Test Back navigation and a long filename on the smallest supported test phone.
