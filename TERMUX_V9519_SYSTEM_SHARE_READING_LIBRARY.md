# Shorts Browser 9.5.19 — System Share + Reading Library

This package is an **Android source project**, not a built or device-tested APK. No Node.js is needed to build or push it.

## What changed

- Home → **Send & Receive** opens a lightweight Android system share interface, not the previously crashing custom QR pairing flow.
- **Send** uses Android's file picker followed by the standard Android Sharesheet (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`). Bluetooth and other installed sharing services handle discovery and transport.
- **Receive** explains using Bluetooth and Quick Share receiving controls, opens Android Bluetooth settings and Downloads. Quick Share availability varies by handset and Google services. **Files are received by the Android service**, not stored in Shorts Browser's original app-private transfer directory.
- **Reading Library** has KJV Bible, Quran, Notepad and Saved tabs. KJV includes all 66 book indexes and loads one book at a time. Quran includes all 114 surahs and 6,236 Arabic ayahs, bundled offline. The notepad stores notes in app storage; notes from the old 12-passage KJV reader are migrated.
- Home and in-reader back controls; text size and bookmarks; removes the duplicate older Bible reader screen and duplicate Settings shortcuts.
- `Clear website data` now preserves the local built-in Reading Library origin so notes are not erased by a normal browser data clear.
- Private Vault, QR source hotfix, and Android signing settings remain unchanged.
- Version name/code remain **9.5.19 / 44**.

## Important KJV content requirement

The source ZIP contains the list of 66 Bible books, but **not the 66 complete KJV JSON books yet**: the complete text is retrieved in the GitHub Actions build by `python scripts/prepare_kjv.py`. That script checks the expected 66 books, 1,189 chapters, and 31,102 verses and stops the build if content is incomplete. Once the GitHub APK succeeds, the complete KJV is bundled **offline in the APK**. For an offline source checkout, run that command once while connected to the Internet, *before* making a local Android build.

## Termux installation

Download the provided ZIP to your phone's Downloads folder.

```bash
termux-setup-storage
pkg install -y python git unzip
mkdir -p ~/shorts-system-share-stage
unzip -o ~/storage/downloads/shorts_browser_v9_5_19_android_share_reading_library.zip -d ~/shorts-system-share-stage
cd ~/shorts-project/shorts_upgraded
cp -a ~/shorts-system-share-stage/shorts_upgraded/. .
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
python scripts/check_scripture_assets.py
```

**Do not use `git init`** if the folder isn't already a clone. Verify the correct GitHub remote first:

```bash
git status
git remote -v
git branch --show-current
```

If these are correct and the remote points to your Shorts Browser repository:

```bash
git add -A
git commit -m "Use Android sharing and add complete Scripture build plus notepad"
git push -u origin "$(git branch --show-current)"
gh run list --limit 5
```

`gh run view --log-failed` shows build errors if the run fails. The release workflow downloads the full KJV before compiling the APK; a successful source-only Python test does not prove that a phone crash was fixed.

## Android device validation

1. **Do not uninstall or clear storage of your current app**. Use a new APK signed with the same certificate, or install as a separate tester on a spare device.
2. Try Home → Send & Receive → Send. Select one text file. Confirm the Android chooser opens without closing Shorts Browser.
3. Choose Bluetooth if Quick Share is absent. Pair or select the receiving Android phone; accept the transfer there. Verify the file appears in Android Downloads.
4. Repeat with several photos and a smaller device such as TECNO Pop 2F (Android 8.1 Go). Confirm Android's file picker and Bluetooth sharing service are available.
5. From the Reading Library, check KJV Genesis 1 and Revelation 22 after GitHub APK compilation. Turn mobile data/Wi-Fi off to confirm the KJV and Quran read offline.
6. Open Quran, check Al-Faatiha, Al-Baqara, At-Tawba and An-Naas. Verify Arabic is right-to-left and Basmala displays properly.
7. Create a new note, save a reader note, bookmark a chapter, exit and reopen the app. Use Settings → Clear website data and reopen notes to confirm they persist.

If **Send** still crashes, the root cause requires the Android `FATAL EXCEPTION` stack trace from the affected phone. A screenshot alone does not name the failing method. Do not publish logs containing personal filenames, QR secrets or private data.
