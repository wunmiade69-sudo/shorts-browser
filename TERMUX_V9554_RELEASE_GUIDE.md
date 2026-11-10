# Termux install / Git push — v9.5.54

Back up your current project before replacing it.

```bash
cd ~/shorts-project
cp -a shorts_upgraded shorts_upgraded_backup_v9553
# Extract shorts_browser_v9_5_54_privacy_shield_animated_ux.zip into ~/shorts-project
cd ~/shorts-project/shorts_upgraded
python -m unittest tests.test_v9554_privacy_shield_animated_ux -v
node --check android/app/src/main/assets/browser.js
python scripts/check_browser_only.py
git status --short
git add -A
git commit -m "Upgrade Shorts Browser v9.5.54 privacy shield and animated UX"
git push origin HEAD:main
```

Do not use force push. If Git reports conflicts, stop and inspect `git status` before resolving them. Build/install the APK only after the 66 KJV assets are restored and the Android SDK/Gradle toolchain is available.
