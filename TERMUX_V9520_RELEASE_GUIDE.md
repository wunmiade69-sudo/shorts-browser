# Termux release guide — Shorts Browser v9.5.20

## Install source on top of your checked-out project

Download `shorts_browser_v9_5_20_stability_reading_source.zip` to Downloads. Then:

```sh
termux-setup-storage
pkg install -y git python unzip
mkdir -p ~/shorts-v9520-stage
unzip -o ~/storage/downloads/shorts_browser_v9_5_20_stability_reading_source.zip -d ~/shorts-v9520-stage
cd ~/shorts-project/shorts_upgraded
# Confirm this is your existing project/repository before copying anything:
git status
git remote -v
# Back up local uncommitted changes before copying (do not delete app data):
git diff > ~/shorts-before-v9520.patch
cp -a ~/shorts-v9520-stage/shorts_upgraded/. .
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
python scripts/check_scripture_assets.py
```

The last command will print `KJV: 0/66` until GitHub's full-content bundle step runs. **This is normal for the source archive; it is not a finished offline-KJV APK.**

## Push safely

```sh
cd ~/shorts-project/shorts_upgraded
git status
git remote -v
git branch --show-current
git add -A
git commit -m "Ship v9.5.20 Android sharing, reader backup and updated guide"
git push -u origin "$(git branch --show-current)"
gh run list --limit 5
```

If `git status` says "not a git repository", **stop** rather than run `git init`. Copy the update into your actual GitHub checkout. If push is rejected, first inspect the remote branch; do not use `--force`.

## GitHub APK validation

GitHub workflow downloads all 66 KJV books, validates the verse count, assembles debug APK and optionally builds a release-signed APK when required signing secrets are present. The offline-KJV source fetch requires GitHub network access; network failures are surfaced as failed builds rather than producing an incomplete APK.

```sh
gh run list --limit 5
gh run view --log-failed
```

**Before you install**: if the new APK is signed with a different key, Android will refuse an in-place upgrade. **Do not uninstall the old APK or clear app data to get around that**, because Private Vault contents and unsaved notes may be lost.

## On-device smoke test

- Launch `Send & Receive` → `Choose files to send`. Confirm the **Android file picker** opens and you can choose Bluetooth or another installed service. No QR pairing page should appear.
- On another phone, enable Bluetooth, accept the transfer, and open the received file from Downloads.
- Open Reading Library → KJV → Genesis 1 and Revelation 22 with Wi-Fi and mobile data switched off. Open Quran → Al-Fatihah and An-Nas offline.
- Create a notepad entry, export JSON to a private folder, edit the note, then import the backup. Confirm existing data is preserved.
- Verify browser Back, Settings → Guide, Vault unlock, fingerprint (if supported), and saved downloads after the in-place update.

If the Send screen still crashes, capture the log with USB debugging and `adb logcat -d -v time -t 500` and remove private information before sharing it; a screenshot of the generic Android crash dialog is insufficient to pinpoint the exception.
