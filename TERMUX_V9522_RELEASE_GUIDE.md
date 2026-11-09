# Shorts Browser v9.5.22 — Termux and Android Release Guide

This package combines the local Wi-Fi transfer UI, Reading Library updates, church-note metadata, English and Yoruba hymn sections, and Java build fixes.

## Before starting

Download the ZIP to Android's Downloads folder. Keep your current app installed and do not clear app data. Verify the repository remote before copying or pushing source.

## 1. Extract to a staging directory

```sh
termux-setup-storage
pkg update -y
pkg install -y git python unzip gh
mkdir -p ~/shorts-v9522-stage
unzip -o ~/storage/downloads/shorts_browser_v9_5_22_wifi_hymns_church_notes.zip -d ~/shorts-v9522-stage
```

## 2. Copy into the existing Git checkout

```sh
cd ~/shorts-project/shorts_upgraded
git status
git remote -v
git branch --show-current
```

Confirm the remote is your Shorts Browser repository. Back up any personal, uncommitted changes before copying. Then run:

```sh
cp -a ~/shorts-v9522-stage/shorts_upgraded/. .
```

Do not run `git init`, do not force-push, and do not uninstall the installed APK to get around a signature mismatch.

## 3. Validate source

```sh
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
python scripts/check_scripture_assets.py
node --check android/app/src/main/assets/browser.js
node --check android/app/src/main/assets/reading/reader.js
```

If any check fails, stop and read the first error before committing.

## 4. Wi-Fi file transfer guide

1. On the receiving phone, open **Send & Receive** → **Receive files over Wi-Fi**.
2. Connect both phones to the same trusted Wi-Fi network. If there is no router, turn on the receiver's personal hotspot in Android Settings and connect the sender to that hotspot.
3. Tap **Start receiving**. Keep Shorts Browser open. The screen shows the receiver's address, port and one-time code.
4. Tap **Copy connection details** on the receiving phone.
5. On the sending phone, choose files, then tap **Paste receiver details**. Tap **Send selected files**.
6. Approve the incoming file list on the receiving phone. The received files are saved under Downloads/Shorts Browser.

If local Wi-Fi cannot connect, return to Send & Receive and use **Open Android sharing** to use a compatible system service such as Quick Share or Bluetooth.

**Security note:** the custom local Wi-Fi transfer is not encrypted in transit. Use only a network or hotspot you trust; the receiver's approval is not encryption. Do not use public or untrusted Wi-Fi for sensitive files.

## 5. Church notes and reading library

Church Notes saves the date (defaults to today), time, church/fellowship, location, service type, speaker, Bible passage, theme, tags and notes. Search across the metadata to find prior services. Notes and bookmarks remain local to this app installation. Export a backup before changing phones or clearing app data. Backup files are not encrypted.

The Reading Library presents separate sections for KJV Bible, English Hymns, Yoruba Hymns, Quran, Church Notes and Saved Readings. This bundle contains the Quran's Arabic text (114 surahs / 6,236 ayahs), 10 English hymn selections and 10 original Yoruba-language hymn texts. The KJV index lists all 66 books; complete KJV text files are downloaded and validated by the GitHub workflow before APK compilation, and are not fully contained in this source ZIP.

## 6. Commit and push

```sh
git status
git add -A
git commit -m "Upgrade to v9.5.22 Wi-Fi transfer and reading library"
git push -u origin "$(git branch --show-current)"
```

If Git says there is nothing to commit, inspect `git status` and ensure the ZIP was copied into the actual repository checkout. Never force-push without understanding why Git rejected a normal push.

## 7. Verify the GitHub build

```sh
gh run list --limit 5
gh run view --log-failed
```

Confirm the complete-KJV bundle/validation step and `Assemble debug APK (no Node.js)` both pass. The actual APK build and transfer testing on two physical phones are required before calling the update verified.

## 8. Protect the installed app

Use an update APK signed with the same certificate as the app already installed. If Android reports a signature mismatch, do not uninstall or clear data; locate the correct signing key first. This helps protect Private Vault contents and local reading notes.
