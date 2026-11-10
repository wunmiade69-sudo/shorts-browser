# Termux installation and Git push — Shorts Browser v9.5.56

Download `Shorts_Browser_v9_5_56.zip` and its `.sha256` file into Android Downloads.

## 1. Verify the ZIP

```bash
termux-setup-storage
cd ~/storage/downloads
sha256sum -c Shorts_Browser_v9_5_56.zip.sha256
```

Continue only if the checksum reports `OK`.

## 2. Back up the current project

```bash
cd ~/shorts-project
cp -a shorts_upgraded "shorts_upgraded_backup_v9556_$(date +%Y%m%d_%H%M%S)"
```

## 3. Extract v9.5.56

```bash
unzip -o ~/storage/downloads/Shorts_Browser_v9_5_56.zip -d ~/shorts-project
cd ~/shorts-project/shorts_upgraded
```

The archive contains the `shorts_upgraded/` project folder.

## 4. Run validation

```bash
python -m unittest discover -s tests -q
node --check android/app/src/main/assets/browser.js
python scripts/check_browser_only.py
bash -n scripts/install_android_sdk.sh
```

To run the Java syntax audit when a JDK is installed:

```bash
mkdir -p "$HOME/.cache/shorts-java-syntax"
javac -d "$HOME/.cache/shorts-java-syntax" tests/java/JavaSyntaxAudit.java
java -cp "$HOME/.cache/shorts-java-syntax" JavaSyntaxAudit android/app/src/main/java
```

## 5. Push to GitHub

```bash
git status --short
git remote -v
git add -A
git commit -m "Polish Shorts Browser v9.5.56 compact mobile UI"
git push origin HEAD:main
```

Expected origin:

`https://github.com/wunmiade69-sudo/shorts-browser.git`

Do not use `git push --force`. If the push is rejected, stop and inspect the message before attempting any merge.

## 6. GitHub Actions and APK

Open the repository's Actions tab and inspect the new Android build. The source tests should pass before the workflow proceeds. The KJV validator currently reports 0 of 66 complete book files in this ZIP, so the CI preparation step must obtain and validate the complete corpus before Gradle packaging.

The ZIP is source code, not an APK. A successful Android Gradle build and physical-device test are still required before release.
