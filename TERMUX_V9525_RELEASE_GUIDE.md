# Shorts Browser v9.5.25 — Termux install, test, and Git push

This is the complete Android source project. It does not require Node.js or a new backend. The included hymn content is a small public-domain English set plus original Yoruba compositions; the C&S Hymns rights holder has said its collection cannot be redistributed, so the official C&S collection is not bundled.

## 1. Put the ZIP in Downloads
Download `shorts_browser_v9_5_25_rights_clarification.zip` to your phone's Downloads folder.

## 2. Extract a staging copy
```bash
termux-setup-storage
pkg update -y
pkg install -y git python unzip gh
mkdir -p ~/shorts-v9525-stage
unzip -o ~/storage/downloads/shorts_browser_v9_5_25_rights_clarification.zip -d ~/shorts-v9525-stage
```

## 3. Copy into the existing Git checkout
```bash
cd ~/shorts-project/shorts_upgraded
git status
git remote -v
cp -a ~/shorts-v9525-stage/shorts_upgraded/. .
```

Confirm `git remote -v` shows the intended Shorts Browser repository before pushing. Do not run `git init` if this folder is already a Git repository. This rights clarification changes documentation only; Android app version remains 9.5.25 / versionCode 50.

## 4. Run source checks (no Node.js)
```bash
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
python scripts/check_scripture_assets.py
```

A passing Python/source check is not proof that the APK compiles or that every feature works on a physical phone. The supplied source may still lack all 66 full KJV book files; review the scripture checker output and do not publish an APK if the workflow's required KJV validation fails.

## 5. Commit and push
```bash
git add -A
git commit -m "Clarify offline hymn content rights"
git push -u origin "$(git branch --show-current)"
```

If Git says there is nothing to commit, run `git status` and check that the copy command used the correct staging path. If authentication is required, use `gh auth login` and follow its prompts.

## 6. Check GitHub Actions
```bash
gh run list --limit 5
gh run view --log-failed
```

Wait for the Android workflow to finish. Do not claim an APK was built until the workflow reports success. Install updates over an existing app only when the package ID and signing key are compatible. Keep a backup of the project before replacing files.
