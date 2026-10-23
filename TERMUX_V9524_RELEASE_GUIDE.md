# Shorts Browser v9.5.24 — Termux release guide

This release adds **offline hymn pack import/export** to the Reading Library. The 26 bundled English public-domain hymn-text entries and 10 original Yoruba hymn selections are available offline immediately. Extra authorized English/Yoruba packs can be imported and exported. C&S hymn lyrics can be read offline after importing a licensed `Shorts Browser Hymn Pack` JSON. The online C&S links themselves require internet and are not scraped automatically.

## 1. Download and extract

Download `shorts_browser_v9_5_24_offline_hymn_packs.zip` into Android's Downloads folder, then run in Termux:

```bash
termux-setup-storage
pkg install -y git python unzip gh
mkdir -p ~/shorts-v9524-stage
unzip -o ~/storage/downloads/shorts_browser_v9_5_24_offline_hymn_packs.zip -d ~/shorts-v9524-stage
```

## 2. Update the existing checkout

```bash
cd ~/shorts-project/shorts_upgraded
git status
git remote -v
cp -a ~/shorts-v9524-stage/shorts_upgraded/. .
```

Confirm `git remote -v` shows your Shorts Browser repository before committing. Do not run `git init` inside your existing checkout.

## 3. Run checks

```bash
node --check android/app/src/main/assets/reading/reader.js
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
python scripts/check_scripture_assets.py
```

The unit suite currently contains 299 tests. The scripture check locally reports that KJV files are missing from the source archive; the GitHub workflow downloads and validates them before building the APK. A source test pass is not proof that the Android app compiles.

## 4. Commit and push

```bash
git add -A
git commit -m "Add offline hymn packs v9.5.24"
git push -u origin "$(git branch --show-current)"
```

If Git says `nothing to commit`, first check `git status` and confirm you copied the new files into this checkout.

## 5. Confirm GitHub build

```bash
gh run list --limit 5
gh run view --log-failed
```

Wait for **Assemble debug APK** to pass and verify the complete KJV validation step. Use an APK signed with the same certificate as the installed app to preserve update compatibility. Do not uninstall the app or clear its data while testing.

## 6. Use offline hymn packs

- **Yoruba Hymns / English Hymns:** these texts are already bundled, labelled `Available offline`. Use **Export offline pack** to save a JSON copy, or **Import hymn pack** to add more authorized material.
- **C&S Hymns:** open Christian Section → C&S Hymns → **Import C&S hymn pack**. Choose a valid JSON pack in the `Shorts Browser Hymn Pack` format documented in `V9_5_24_OFFLINE_HYMNS.md`. Imported entries appear in the searchable offline list and remain in local WebView storage. **Export offline C&S hymns** backs up the imported pack.
- Packs are unencrypted; don't share them unless you have the rights to redistribute the lyrics. C&S songbook editions and arrangements can be copyrighted, so this release does not automatically bulk-download or re-publish them from the linked websites.

## 7. Device test checklist

1. Open the Reading Library, then Christian Section → C&S Hymns.
2. Import an authorized test pack, search one hymn, open it, bookmark it, close the Reader, and reopen it with Wi-Fi/data off.
3. Export that C&S pack and import it on a second test device.
4. Check Yoruba and English hymns without internet; these bundles should work at first launch.
5. Re-test Bible navigation, church notes and the Muslim Section/Quran.
6. Verify Private Vault data remains after same-signature APK update.

The APK build, pack import/export on Android, and two-device transfer still require verification on GitHub and physical devices.
