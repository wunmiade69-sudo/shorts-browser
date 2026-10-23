# Shorts Browser v9.5.26 — Termux install, test, and Git push

This is a source update for the existing Android project. It uses **no Node.js and no backend**. It is not an APK; GitHub Actions compiles the APK.

## 1. Download and extract

Download `shorts_browser_v9_5_26_animated_reader.zip` to Android **Downloads**. In Termux:

```bash
termux-setup-storage
pkg update -y
pkg install -y git python unzip gh
mkdir -p ~/shorts-v9526-stage
unzip -o ~/storage/downloads/shorts_browser_v9_5_26_animated_reader.zip -d ~/shorts-v9526-stage
```

## 2. Copy into your existing Git checkout

```bash
cd ~/shorts-project/shorts_upgraded
git status
git remote -v
cp -a ~/shorts-v9526-stage/shorts_upgraded/. .
```

Check `git remote -v` and `git status` before pushing. The copy updates files in your existing checkout; it does not run `git init`. If you have local edits, back them up or commit them before copying.

## 3. Run source checks

```bash
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
python scripts/check_scripture_assets.py
```

The source test suite should report **309 tests**. The local scripture checker may report `0/66` KJV files because this ZIP does not include the large chapter-text corpus. The GitHub Actions workflow downloads the official KJV source files and performs strict validation before building the APK. A release is not ready if that workflow step fails.

Node.js is not required. If you happen to have Node installed, `node --check android/app/src/main/assets/reading/reader.js` is an optional extra syntax check, not an app build.

## 4. Commit and push

```bash
git add -A
git commit -m "Add animated reading and accessibility upgrades"
git push -u origin "$(git branch --show-current)"
```

If authentication is required, run `gh auth login` and follow the prompts. Do not push API tokens, keystores, passwords, or signing secrets.

## 5. Confirm the GitHub build

```bash
gh run list --limit 5
gh run watch
```

When the latest workflow run finishes successfully, download the debug APK artifact:

```bash
gh run list --limit 5
gh run download <RUN_ID> -n shorts-browser-debug-apk -D ~/storage/downloads/shorts-browser-debug-apk
```

Replace `<RUN_ID>` with the run ID shown by `gh run list`. A debug APK signed with a temporary GitHub runner key may not update over an app signed by a different key. For a durable upgrade path, keep the same signing key. Do not uninstall an existing app before backing up data.

## 6. Before calling it ready

Install the APK, then check browser navigation, Reading Library choice screen, Continue reading, verse search/highlights, theme persistence, notes/backup, Quran navigation, Send & Receive on two trusted phones, and games. Check both normal motion and Android's reduced-motion/accessibility setting. This source update has not been physically tested on your phone and the APK build must still be confirmed by GitHub Actions.
