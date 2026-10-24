# Termux guide — Shorts Browser v9.5.39 Storage Cleaner UI

Source ZIP: `shorts_browser_v9_5_39_storage_cleaner_help_ui.zip`

Repository: `wunmiade69-sudo/shorts-browser`

This is source code, not an APK. No Node.js is required.

## 1. Download and check the ZIP

Download the ZIP into Android Downloads, then run in Termux:

```bash
termux-setup-storage
pkg update
pkg install unzip python git openjdk-17 gh
ls -lh /sdcard/Download/shorts_browser_v9_5_39_storage_cleaner_help_ui.zip
unzip -t /sdcard/Download/shorts_browser_v9_5_39_storage_cleaner_help_ui.zip
```

Continue only when `unzip -t` reports no errors.

## 2. Verify and back up the existing repo

```bash
cd ~/shorts-project/shorts_upgraded
git status
git remote -v
```

Confirm the remote is the expected Shorts Browser repository and review any uncommitted work. Preserve or commit work you need before overlaying the ZIP.

```bash
cd ~/shorts-project
tar --exclude='.git' -czf \
  "$HOME/shorts-upgraded-backup-$(date +%Y%m%d-%H%M%S).tar.gz" \
  shorts_upgraded
```

## 3. Extract and apply

```bash
mkdir -p "$HOME/shorts-v9539-stage"
unzip -o /sdcard/Download/shorts_browser_v9_5_39_storage_cleaner_help_ui.zip \
  -d "$HOME/shorts-v9539-stage"
test -d "$HOME/shorts-v9539-stage/shorts_upgraded" \
  && echo "Source folder found" \
  || echo "ERROR: expected shorts_upgraded folder not found"
```

If the folder check succeeds:

```bash
cp -a "$HOME/shorts-v9539-stage/shorts_upgraded/." \
  "$HOME/shorts-project/shorts_upgraded/"
cd ~/shorts-project/shorts_upgraded
```

## 4. Test before pushing

```bash
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
mkdir -p "$HOME/tmp/shorts-java-syntax"
javac -d "$HOME/tmp/shorts-java-syntax" tests/java/JavaSyntaxAudit.java
java -cp "$HOME/tmp/shorts-java-syntax" JavaSyntaxAudit android/app/src/main/java
grep -n 'versionCode\|versionName' android/app/build.gradle
git diff --check
git status --short
git diff --stat
```

Expected version: `versionName "9.5.39"`, `versionCode 64`. Review the status and diff before adding files. Stop if any test fails or unexpected files appear.

## 5. Commit and push

```bash
git add -A
git commit -m "Declutter Storage Cleaner and add in-app help page"
git push origin main
```

If GitHub authentication is required:

```bash
gh auth login
gh auth setup-git
git push origin main
```

Do not paste access tokens into chats or commit them to the repository.

## 6. Monitor GitHub Actions

```bash
gh run list --repo wunmiade69-sudo/shorts-browser --limit 5
```

Use the actual ID of the newest run:

```bash
gh run watch FULL_RUN_ID --repo wunmiade69-sudo/shorts-browser
```

If it fails:

```bash
gh run view FULL_RUN_ID --repo wunmiade69-sudo/shorts-browser --log-failed
```

Install only after the workflow succeeds and you confirm APK signing compatibility with the currently installed app. The source tests do not replace a physical-phone test of the Help navigation and Storage Cleaner layout.
