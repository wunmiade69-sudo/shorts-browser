# Termux — apply Shorts Browser v9.5.36 source update

This ZIP is **source code, not an installable APK**. Applying it and pushing to GitHub allows the existing GitHub Actions workflow to build the APK.

## 1. Prepare Termux

```bash
termux-setup-storage
pkg update
pkg install unzip python git openjdk-17 gh
```

Make sure the downloaded archive is at:

```bash
ls -lh /sdcard/Download/shorts_browser_v9_5_36_cleaner_vault_fixes.zip
unzip -t /sdcard/Download/shorts_browser_v9_5_36_cleaner_vault_fixes.zip
```

## 2. Back up and inspect the existing project

```bash
cd ~/shorts-project/shorts_upgraded
git status --short
```

If `git status` shows local changes you still need, stop and commit or copy those changes somewhere safe before applying the archive. Then make a backup:

```bash
cd ~/shorts-project
tar --exclude='.git' -czf "$HOME/shorts-upgraded-backup-$(date +%Y%m%d-%H%M%S).tar.gz" shorts_upgraded
```

## 3. Extract and apply

```bash
mkdir -p "$HOME/shorts-v9536-stage"
unzip -o /sdcard/Download/shorts_browser_v9_5_36_cleaner_vault_fixes.zip -d "$HOME/shorts-v9536-stage"
```

Confirm the staged project exists, then copy the source files:

```bash
test -d "$HOME/shorts-v9536-stage/shorts_upgraded" || { echo 'Expected shorts_upgraded folder was not found'; exit 1; }
cp -a "$HOME/shorts-v9536-stage/shorts_upgraded/." "$HOME/shorts-project/shorts_upgraded/"
cd ~/shorts-project/shorts_upgraded
```

## 4. Run the checks

```bash
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
mkdir -p "$HOME/tmp/shorts-java-syntax"
javac -d "$HOME/tmp/shorts-java-syntax" tests/java/JavaSyntaxAudit.java
java -cp "$HOME/tmp/shorts-java-syntax" JavaSyntaxAudit android/app/src/main/java
git diff --check
grep -n 'versionCode\|versionName' android/app/build.gradle
git status --short
git diff --stat
```

Expected release metadata: `versionCode 61`, `versionName "9.5.36"`. Do not push if checks fail or unexpected files are changed.

## 5. Commit and run GitHub Actions

```bash
git add -A
git commit -m "Add Storage Cleaner undo and harden vault biometric status"
git push origin main
gh run list --repo wunmiade69-sudo/shorts-browser --limit 5
```

Copy the actual latest run ID and watch it:

```bash
gh run watch FULL_RUN_ID --repo wunmiade69-sudo/shorts-browser
```

If it fails, retrieve the error:

```bash
gh run view FULL_RUN_ID --repo wunmiade69-sudo/shorts-browser --log-failed
```

Install an APK only after the workflow succeeds and verify its signing certificate matches the installed Shorts Browser build. A different signing key cannot update the app in place.

## 6. Phone checks

Open Storage Cleaner → Junk review and confirm suspicious files are only candidates until selected and reviewed. Confirm App cache only shows app cache files. Move a test file to Trash and restore it; repeat once with the original folder no longer accessible to verify the Downloads fallback. Do not permanently empty Trash until the restored file has been checked. For Private Vault, test the fingerprint status after changing enrolled fingerprints and test PIN cooldown after changing the phone clock; also test a reboot before a new PIN attempt.
