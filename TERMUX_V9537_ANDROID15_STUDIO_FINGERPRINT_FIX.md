# Termux guide — Shorts Browser v9.5.37

This is source code, not an APK. Back up the repository, extract this ZIP, inspect the diff, run all checks, then push for GitHub Actions to build. No Node.js is required.

```bash
termux-setup-storage
pkg update
pkg install unzip python git openjdk-17 gh

ls -lh /sdcard/Download/shorts_browser_v9_5_37_android15_studio_fingerprint_fix.zip
unzip -t /sdcard/Download/shorts_browser_v9_5_37_android15_studio_fingerprint_fix.zip

cd ~/shorts-project/shorts_upgraded
git status
cd ~/shorts-project
tar --exclude='.git' -czf "$HOME/shorts-upgraded-backup-$(date +%Y%m%d-%H%M%S).tar.gz" shorts_upgraded

mkdir -p "$HOME/shorts-v9537-stage"
unzip -o /sdcard/Download/shorts_browser_v9_5_37_android15_studio_fingerprint_fix.zip -d "$HOME/shorts-v9537-stage"
test -d "$HOME/shorts-v9537-stage/shorts_upgraded" || { echo 'ZIP layout incorrect'; exit 1; }
cp -a "$HOME/shorts-v9537-stage/shorts_upgraded/." "$HOME/shorts-project/shorts_upgraded/"
cd ~/shorts-project/shorts_upgraded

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

Proceed only when tests pass and the diff contains the expected Video Studio, vault, release metadata, and test changes. Then commit and push:

```bash
git add -A
git commit -m "Fix Android 15 Video Studio crash and fingerprint enrollment"
git push origin main

gh run list --repo wunmiade69-sudo/shorts-browser --limit 5
```

Take the actual latest run ID from that list and watch it with `gh run watch RUN_ID --repo wunmiade69-sudo/shorts-browser`. On failure, use `gh run view RUN_ID --repo wunmiade69-sudo/shorts-browser --log-failed`. Do not install until the build succeeds and the APK signer matches the installed app.
