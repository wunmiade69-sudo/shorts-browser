# Shorts Browser v9.5.1 — Upgrade in Termux

This upgrade applies to your **existing** `shorts-browser` GitHub repository. Do not run `git init` again and do not delete your `.git` directory.

## 1. Download and extract

Save `shorts_browser_v9_5_ui_experience_upgrade.zip` to your phone's Downloads folder. If you still have uncommitted edits from older versions, first back up the current project (the ZIP intentionally overwrites files with the same names):

```bash
cp -a ~/shorts-project/shorts_upgraded ~/shorts-project/shorts_before_v95
```

Then, in Termux run:

```bash
cd ~/shorts-project/shorts_upgraded
unzip -o ~/storage/downloads/shorts_browser_v9_5_ui_experience_upgrade.zip -d ~/shorts-project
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
git commit -m "Upgrade Shorts Browser v9.5.1"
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

- On the first start-page visit, try all three Guide steps and the Skip control; close the app and reopen it to confirm the guide does not pop up again. The Guide button must still reopen it.
- Search once through the **top address bar**, then tap the home search card and confirm that it focuses that same native field.
- On the start page, verify all four bottom destinations (Browse, Downloads, Library, Settings). The Downloads shortcut should open the native Downloads list.
- In Downloads, confirm an active transfer shows progress within its card, and verify the existing Cancel/Remove/Delete confirmations remain separate.
- Open **Library → All**, type three characters in the file filter, and confirm cards do not multiply.
- Open **Library → Downloads**; it must show tracked downloads, not an old folder-selection screen.
- Open **Settings**; theme and search engine controls should exist there once, and the theme button should work.
- Open the **tab switcher**; page preview cards and New tab should work.
- Open **Library → Cleaner** and test each scan category with harmless example files.
- Confirm duplicate items are unchecked by default. Tap **Select all extras**: it should select only removable duplicate copies, leaving one item unselected in every group.
- Tap **ZIPs**: completed ZIPs previously downloaded by Shorts Browser should appear. Use **Change folder** to include other accessible ZIPs; Android 11+ may not permit choosing the Downloads folder root.
- Open Music and try Shuffle, Repeat, Queue, and the Sleep timer. Return to Library or lock the screen and check playback continues with notification controls.
- Open a website, use **Save bookmark**, then open **Bookmarks → Open website** to confirm it navigates. Remove a test bookmark if desired.
- Confirm the video player's previous, next, play and rotate icons are clear and scale correctly in portrait and landscape.
- For folder scans, check that Android asks you to choose a folder; never test deletion on irreplaceable files.
- Play music and video and verify transport, rotation, and swipe gestures still work.
- Open **Settings → Private browsing** on Android 9+; confirm the session is separate. Android 7–8 should show an accurate limitation message.
- Open **Settings → Backup & restore**; export a backup, then review the restore confirmation using a disposable settings profile.
- Switch **Library → Downloads → Wi-Fi only** on and off; retry a test download with Wi-Fi available.
- Open **Cleaner → Large files**, select a test folder and verify files below 50 MB do not appear. Never test deletion on personal files.
- Start a song, navigate to Library, and check the bottom mini-player and playlist search. Reorder the queue by swiping a row vertically.
- Play a local video and test PiP (Android 8+) and an SRT subtitle file. Not all devices/codecs support every format.

Report reproducible device issues or the newest GitHub build log before preparing a release APK.

## Updates without reinstalling each version

See `RELEASE_UPDATES_GUIDE.md` for the **same-key signed release** build, separate public updates repository, update checking and the initial debug-to-release signature limitation.

## Private Vault safety (v9.5.8)

Vault data is encrypted and intentionally excluded from normal Android backups. **An uninstall erases it.** This matters when switching APK signing keys: never uninstall without first exporting the vault's **encrypted backup** from inside the vault, keeping its password, and verifying a restore on a disposable test installation. The existing bookmarks/settings backup does not back up vault contents.

After building the APK in GitHub Actions, test password setup, fingerprint enrolment, import, encrypted backup, uninstall/reinstall **with disposable test files**, restore and password access. See `V9_5_8_PRIVATE_VAULT_SECURITY.md`. The offline unit tests are not a substitute for an independent security review.
