# Shorts Browser v9.0.0 — Upgrade in Termux

This upgrade applies to your **existing** `shorts-browser` GitHub repository. Do not run `git init` again and do not delete your `.git` directory.

## 1. Download and extract

Save `shorts_browser_v8_9_storage_cleaner.zip` to your phone's Downloads folder. In Termux run:

```bash
cd ~/shorts-project/shorts_upgraded
unzip -o ~/storage/downloads/shorts_browser_v8_9_storage_cleaner.zip -d ~/shorts-project
```

The ZIP contains the `shorts_upgraded/` folder so extraction updates the existing source. If updating an older checkout containing obsolete v8.6 artifacts, remove those unused files too:

```bash
rm -f ICON_PREVIEW.png scripts/convert_to_browser_only.sh
```

Do **not** run the retired conversion script: an old version of it deleted the `tests` directory.

## 2. Run compatibility checks

```bash
pkg install python openjdk-17 bash -y
python -m unittest discover -s tests -v
python scripts/check_browser_only.py
```

Tests exercise UI contracts, SVG/vector XML, download wiring, Java playback mathematics, SHA-256 duplicate fingerprints, cleaning safeguards, and the GitHub workflow. They do not compile the complete APK or prove direct downloads work on every website.

## 3. Push the update

```bash
git status --short
git add -A
git commit -m "Improve Cleaner and add signed update support v9.0.0"
git push origin main
```

If Git says `nothing to commit`, confirm the ZIP was extracted into the correct project folder.

## 4. Build and install

1. Open https://github.com/wunmiade69-sudo/shorts-browser/actions
2. Select the newest **Build Android Browser APK** run (not a rerun of an old failed commit).
3. Once the run succeeds, download the `shorts-browser-debug-apk` artifact and extract `app-debug.apk`.
4. Install the APK using the Android Files app. Allow the installation permission if prompted.

If the build fails, use `gh run list --limit 3` to find the latest ID, then `gh run view RUN_ID --log-failed`. Replace `RUN_ID` with the real number. Debug APKs signed with a different key may require uninstalling the previous copy; back up app data/bookmarks first.

## 5. Quick phone checks

- Search once through the **top address bar**; no second search field should be on the home page.
- Open **Library → All**, type three characters in the file filter, and confirm cards do not multiply.
- Open **Library → Downloads**; it must show tracked downloads, not an old folder-selection screen.
- Open **Settings**; theme and search engine controls should exist there once, and the theme button should work.
- Open the **tab switcher**; page preview cards and New tab should work.
- Open **Library → Cleaner** and test each scan category with harmless example files.
- Confirm duplicate items are unchecked by default and selecting every duplicate copy is blocked.
- For folder scans, check that Android asks you to choose a folder; never test deletion on irreplaceable files.
- Play music and video and verify transport, rotation, and swipe gestures still work.

Report reproducible device issues or the newest GitHub build log before preparing a release APK.

## Updates without reinstalling each version

See `RELEASE_UPDATES_GUIDE.md` for the **same-key signed release** build, separate public updates repository, update checking and the initial debug-to-release signature limitation.
