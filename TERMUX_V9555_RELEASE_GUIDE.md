# Termux install, validate and Git push — Shorts Browser v9.5.55

This release builds on the v9.5.54 CI documentation fix. It includes the origin-scoped Site Data Manager, updated animated native site controls, and the corrected README contracts for Video Studio project drafts and the complete 66-book KJV build check.

## 1. Download and verify the source

Save `Shorts_Browser_v9_5_55.zip` and `Shorts_Browser_v9_5_55.zip.sha256` in Android's Downloads folder. In Termux:

```bash
termux-setup-storage
cd ~/storage/downloads
sha256sum -c Shorts_Browser_v9_5_55.zip.sha256
```

Do not continue unless the ZIP reports `OK`.

## 2. Back up the existing project

```bash
cd ~/shorts-project
cp -a shorts_upgraded "shorts_upgraded_backup_v9555_$(date +%Y%m%d_%H%M%S)"
```

## 3. Install the source update

The archive contains a top-level `shorts_upgraded/` directory:

```bash
unzip -o ~/storage/downloads/Shorts_Browser_v9_5_55.zip -d ~/shorts-project
cd ~/shorts-project/shorts_upgraded
```

## 4. Run the complete validation suite

Run all commands before committing:

```bash
python -m unittest discover -s tests -q
node --check android/app/src/main/assets/browser.js
python scripts/check_browser_only.py
mkdir -p "$TMPDIR/shorts-java-syntax"
javac -d "$TMPDIR/shorts-java-syntax" tests/java/JavaSyntaxAudit.java
java -cp "$TMPDIR/shorts-java-syntax" JavaSyntaxAudit android/app/src/main/java
bash -n scripts/install_android_sdk.sh
```

The full test suite includes regression checks for the privacy shield, reader mode, search, downloads, renderer recovery, memory/battery/data savers, Video Studio, and the new site storage manager.

## 5. Check Git before pushing

```bash
git status --short
git remote -v
```

Confirm `origin` points to `https://github.com/wunmiade69-sudo/shorts-browser.git` and that the working tree contains the intended v9.5.55 source. Then:

```bash
git add -A
git commit -m "Upgrade Shorts Browser v9.5.55 site data manager and privacy UX"
git push origin HEAD:main
```

Never use `git push --force`. If the push is rejected because `main` has new remote commits, stop and inspect before merging:

```bash
git fetch origin
git status --short
git log --oneline --left-right --graph HEAD...origin/main
```

Keep the output and resolve the divergence without overwriting remote history.

## 6. Check GitHub Actions and APK output

Open the repository's Actions tab and inspect the newest `Build Android Browser APK` run. The workflow runs the complete source tests and Java syntax audit first, then prepares and verifies the offline scripture assets, installs Android build tools, and assembles the debug APK.

The CI workflow runs:

```bash
python scripts/prepare_kjv.py
python scripts/check_scripture_assets.py --complete-kjv
gradle -p android assembleDebug --no-daemon --stacktrace
```

The source archive does not contain the 66 full KJV book files. The CI preparation step must supply them; do not remove the completeness guard to force an incomplete Bible bundle into the APK. A successful Git push is not itself proof that the APK compiled. Install and test the resulting APK on the phone before publishing it.

## 7. v9.5.55 Site Data Manager behavior

- Site storage figures are the usage values exposed by Android WebView for each origin; they are not cookie or download sizes.
- Clearing one origin removes that origin's WebView-managed storage only. It does not delete cookies, HTTP cache, downloads, bookmarks, or other origins.
- The app-owned `https://appassets.androidplatform.net` origin is excluded from the list and site-only cleanup.
- Camera, microphone and location requests remain denied to websites by default.
- Use the separate global website-data action when you intentionally want to clear cookies and browser-wide cached data. Review the confirmation first.
