# Termux install / Git push — v9.5.52

Back up the current project before extracting the update. The ZIP contains a `shorts_upgraded/` folder.

```bash
cd ~/shorts-project
cp -a shorts_upgraded shorts_upgraded_backup_v9551
unzip -o ~/storage/downloads/shorts_browser_v9_5_52_memory_performance.zip -d ~/shorts-project
cd ~/shorts-project/shorts_upgraded
node --check android/app/src/main/assets/browser.js
python -m unittest tests.test_v9552_memory_management -v
python scripts/check_browser_only.py
```

After the checks pass, inspect Git before pushing:

```bash
git status
git add -A
git commit -m "Upgrade Shorts Browser v9.5.52 memory performance"
git push origin HEAD:main
```

Do not force-push. If Git reports conflicts or a rejected push, stop and inspect `git status` before resolving.
