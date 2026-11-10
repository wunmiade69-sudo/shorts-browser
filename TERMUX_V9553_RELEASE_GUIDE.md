# Termux install / Git push — v9.5.53

Download `shorts_browser_v9_5_53_data_battery_saver.zip` to your Android Downloads folder, then run:

```bash
cd ~/shorts-project
cp -a shorts_upgraded "shorts_upgraded_backup_$(date +%Y%m%d_%H%M%S)"
unzip -o ~/storage/downloads/shorts_browser_v9_5_53_data_battery_saver.zip -d ~/shorts-project
cd ~/shorts-project/shorts_upgraded
python -m unittest tests.test_v9553_data_battery_saver -v
python scripts/check_browser_only.py
node --check android/app/src/main/assets/browser.js

git status --short
git add -A
git commit -m "Upgrade Shorts Browser v9.5.53 data and battery saver"
git push origin HEAD:main
```

Do not use `git push --force`. If Git reports a conflict or rejected push, stop and inspect `git status` before proceeding. The ZIP is source code, not an APK. Build and install through the project's Android CI/SDK path, then test normal browsing, image blocking, private browsing, background/foreground transitions, and the reload warning before enabling background network restriction during form entry or checkout.

All three saver controls are off by default. Data Saver blocks network images and prefers cached pages. Battery Saver pauses website audio/video when tabs or the app are backgrounded. Background network restriction pauses all WebView network requests while the app is backgrounded; affected pages ask before reloading because unsent form entries may be lost.
