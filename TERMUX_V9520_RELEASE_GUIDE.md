# Termux release guide — Shorts Browser v9.5.20 (consolidated compile-fix package)

This guide matches `shorts_browser_v9_5_20_complete_updates_compile_fixed.zip`.

## 1. Extract and copy the consolidated source

Download the ZIP to Android Downloads, then run:

```sh
termux-setup-storage
pkg install -y git python unzip gh
mkdir -p ~/shorts-v9520-complete
unzip -o ~/storage/downloads/shorts_browser_v9_5_20_complete_updates_compile_fixed.zip -d ~/shorts-v9520-complete
```

Before copying, verify the intended checkout:

```sh
cd ~/shorts-project/shorts_upgraded
git status
git remote -v
git branch --show-current
```

Confirm that `git remote -v` points to the correct Shorts Browser repository. Back up local edits if needed, then copy the complete update:

```sh
git diff > ~/shorts-before-v9520.patch
cp -a ~/shorts-v9520-complete/shorts_upgraded/. .
```

Do not run `git init`, do not use `git push --force`, and do not uninstall the installed app to bypass a signing mismatch.

## 2. Run validation

```sh
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
python scripts/check_scripture_assets.py
git diff --check
```

The source now includes the fixes for the two compiler errors previously reported:
- `MainActivity.java`: iterate the raw WebStorage origin keys as `Object` and explicitly convert to `String`.
- `BibleActivity.java`: rename the conflicting backup-export local variable to `exportError`.

These source checks do not replace the actual Gradle build. GitHub Actions must still confirm APK compilation.

The complete KJV bundle is downloaded and validated in CI. `KJV: 0/66` in the local source archive means the complete verse files have not been included in that archive; do not treat it as a completed offline KJV APK. The Quran bundle has 114 surahs and 6,236 ayahs.

## 3. Commit and push

```sh
git status
git add -A
git commit -m "Fix v9.5.20 Java compilation and consolidate updates"
git push -u origin "$(git branch --show-current)"
```

If Git says there is nothing to commit, inspect `git status` and the Java diff. Do not assume a push changed the remote when the working tree was clean. If push is rejected, inspect the remote branch; never force-push to resolve it blindly.

## 4. Confirm GitHub build

```sh
gh run list --limit 5
gh run view --log-failed
```

Check that the complete KJV bundling step and `Assemble debug APK (no Node.js)` both pass. The release-signed APK is only produced when the required signing secrets/certificate configuration are available.

## 5. Protect app data

If Android refuses an in-place update because the APK signature differs, do not uninstall the existing app or clear app data. Obtain an APK signed with the same certificate as the installed version to protect Private Vault data and local reading notes.

## 6. Device smoke test after a successful build

- Open Send & Receive and confirm the Android picker/chooser opens without the old QR pairing screen.
- Test sharing a file between two real phones, including Bluetooth where supported.
- With Wi-Fi and mobile data disabled, open Genesis 1 and Revelation 22 in KJV, and Al-Fatihah and An-Nas in the Quran.
- Create a note, export a backup, modify the note, and import the backup.
- Check Back navigation, Settings → Guide, downloads, and Private Vault.

If the app still crashes, capture relevant `adb logcat` output around the crash with private information removed; the generic Android crash dialog alone cannot identify the exception.
