# Termux release guide — Shorts Browser v9.5.51

## Replace the source safely

Download `shorts_browser_v9_5_51_renderer_recovery.zip` to Android Downloads, then run:

```bash
cd ~/shorts-project
cp -a shorts_upgraded "shorts_upgraded_backup_v9550_$(date +%Y%m%d_%H%M%S)"
unzip -o ~/storage/downloads/shorts_browser_v9_5_51_renderer_recovery.zip -d ~/shorts-project
cd ~/shorts-project/shorts_upgraded
```

The backup is retained separately. The ZIP contains a `shorts_upgraded/` project folder and does not replace or reset your Git history.

## Run focused checks

```bash
python -m unittest tests.test_v9551_webview_renderer_recovery tests.test_v9550_download_reliability tests.test_v9549_reader_mode tests.test_v9548_local_search_suggestions -q
python scripts/check_browser_only.py
node --check android/app/src/main/assets/browser.js
```

## Commit and push (no force push)

```bash
git status --short
git add -A
git commit -m "Upgrade Shorts Browser to v9.5.51 renderer recovery"
git push origin HEAD:main
```

If `git status` shows no changes, the ZIP may already be applied. If Git reports conflicts or rejects the push, stop and inspect the output; do not force-push or reset the branch.

## APK validation

Build through the repository's Android GitHub Actions workflow, then install the resulting APK on a real phone. Verify that a normal active tab reloads after a renderer restart, a background tab reloads when selected, other tabs stay open, and ordinary browsing/download flows still work. The current workspace did not have the Android SDK or Gradle executable, so this source package is not itself a verified APK. The source archive also omits the 66 KJV book files; the existing CI scripture-preparation step must pass before packaging.
