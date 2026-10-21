# Termux — v9.5.19 Lite Transfer & KJV source replacement

**Install the APK only when GitHub Actions has compiled and signed it successfully.** Before any installation, keep a safe backup of the current installed app and its data. Do not uninstall the old app or clear storage/Private Vault.

Assumes project checked out at `~/shorts-project/shorts_upgraded` and downloaded filename exactly as below:

```bash
termux-setup-storage
pkg install -y unzip git python
mkdir -p ~/shorts-v9519-stage
unzip -o ~/storage/downloads/shorts_browser_v9_5_19_lite_transfer_kjv_upgrade.zip -d ~/shorts-v9519-stage
cd ~/shorts-project/shorts_upgraded
# Copy source updates; do not delete your Git checkout or local signing files.
cp -a ~/shorts-v9519-stage/shorts_upgraded/. .
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
git status
git remote -v
# Only push if this is the correct Shorts Browser repository.
git add android/app/src/main/java/com/shorts/downloader/NearbyTransferActivity.java \
  android/app/src/main/java/com/shorts/downloader/BibleActivity.java \
  android/app/src/main/assets/bible \
  tests/java tests/test_v9519_lite_transfer_kjv.py \
  V9_5_19_LITE_TRANSFER_KJV_UPGRADE.md TERMUX_V9519_LITE_TRANSFER_KJV.md
git commit -m "Improve low-RAM transfers and KJV Bible navigation"
git push origin "$(git branch --show-current)"
gh run list --limit 3
```

Host Java loopback test is skipped if JDK isn't installed in Termux. The full build belongs in GitHub Actions. Check Actions logs for a successful APK.

If `git status` says **not a git repository**, do not run `git init` blindly in the copied directory; check out your actual GitHub repository first using `git clone <your Shorts Browser repository URL>`, then copy these files into that clone.

**Android phone crash:** If it still says "Shorts Browser keeps stopping", it is essential to inspect Android's `FATAL EXCEPTION` stack trace. This ZIP cannot prove the crash is fixed without device logs.
