# Termux installation and Git push — Shorts Browser v9.5.57

Download `Shorts_Browser_v9_5_57.zip` and `Shorts_Browser_v9_5_57.zip.sha256` into Android Downloads.

## Verify the ZIP

```bash
termux-setup-storage
cd ~/storage/downloads
sha256sum -c Shorts_Browser_v9_5_57.zip.sha256
```

Continue only if the result is `OK`.

## Back up and install

```bash
cd ~/shorts-project
cp -a shorts_upgraded "shorts_backup_v9557_$(date +%Y%m%d_%H%M%S)"
unzip -o ~/storage/downloads/Shorts_Browser_v9_5_57.zip -d ~/shorts-project
cd ~/shorts-project/shorts_upgraded
```

## Validate

```bash
python -m unittest discover -s tests -q
node --check android/app/src/main/assets/browser.js
node --check android/app/src/main/assets/reading/reader.js
python scripts/check_browser_only.py
python scripts/check_scripture_assets.py --complete-kjv
```

All 66 KJV books (1,189 chapters and 31,102 verses) are included in this source tree, alongside 26 English hymns and 10 Yoruba hymns. The same complete-KJV check still runs in GitHub Actions, and Gradle refuses to package an incomplete Bible bundle.

## Commit and push

```bash
git status --short
git remote -v
git add -A
git commit -m "Complete offline Bible and organised hymn library"
git push origin HEAD:main
```

Do not use `git push --force`. If push is rejected, stop and inspect the remote changes before retrying.

## GitHub Actions

Open the repository Actions tab and inspect the newest Android build. Confirm source tests pass, the 66-book KJV bundle validation completes, and `:app:assembleDebug` succeeds. The ZIP is source code, not an APK; install only the APK artifact from a successful workflow run.
