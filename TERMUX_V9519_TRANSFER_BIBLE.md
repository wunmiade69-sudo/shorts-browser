# Termux: apply v9.5.19 Transfer & Bible revision (no Node.js)

## Before installing
- **Do not uninstall Shorts Browser, delete app storage or remove your Private Vault.**
- The application ID, version (`9.5.19` / `versionCode 44`), and signing configuration are unchanged in this source. The installed app can be updated in place only when the Android APK is signed using the same key as the existing installation.
- The included `.github/workflows/android.yml` builds an Android APK using Java, Gradle and the Android SDK. The ZIP itself is source, not an APK.

## Copy the updated source

Place `shorts_browser_v9_5_19_transfer_bible_stability_source.zip` in the Android Downloads folder, then use Termux:

```sh
termux-setup-storage
pkg install -y unzip git python
mkdir -p ~/shorts-release-stage
unzip -o ~/storage/downloads/shorts_browser_v9_5_19_transfer_bible_stability_source.zip -d ~/shorts-release-stage

# Replace the existing project source without deleting its .git directory.
mkdir -p ~/shorts-project/shorts_upgraded
cp -a ~/shorts-release-stage/shorts_upgraded/. ~/shorts-project/shorts_upgraded/
cd ~/shorts-project/shorts_upgraded

python -m unittest discover -s tests -q
python scripts/check_browser_only.py
```

## Push using an existing Git repository

```sh
cd ~/shorts-project/shorts_upgraded
git status
# Check git remote -v first and ensure it points to your Shorts Browser repository.
git remote -v
git add .
git commit -m "Stabilize Shorts Transfer and add Bible reader"
git push origin "$(git branch --show-current)"
```

If `git status` says **not a git repository**, do not run `git push` from this folder. First clone your existing Shorts Browser repo in Termux to a separate folder, copy the extracted `shorts_upgraded` project contents into that clone, and push from the clone. Do **not** initialize a new repository over an existing remote without reviewing its history.

After pushing, open GitHub Actions for the correct repository to inspect APK build results. Use a build signed with the same key as the installed app and install without wiping app data. If Google/Android reports a signature mismatch, stop rather than uninstalling the installed app.

## Phone tests
1. Open **Nearby Transfer** on two Android phones, scan QR, and send a small file (for example, a photo). Check that no Home redirect or freeze occurs.
2. Send files in both directions; reject one request and retry; disconnect and reconnect.
3. Open **Bible** from Browse → Explore; save a passage, save a note, mark a plan day, close and reopen the screen to confirm they persist.
4. Verify QR portrait orientation, Back button, existing downloads, browser default chooser, and your existing vault PIN/fingerprint unlock.

If transfer still freezes, collect the device's ANR/crash stack trace, removing any personal information before sharing it. Static tests cannot reproduce every OEM Android/network issue.
