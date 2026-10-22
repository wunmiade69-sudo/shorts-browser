SHORTS BROWSER v9.5.20 — COMPLETE UPDATE PACKAGE

This ZIP contains the consolidated source tree, current Guide, regression tests,
scripture validation/build scripts, Android workflow, and the two fixes for the
Java compilation errors reported by GitHub Actions.

IMPORTANT
- This is source code, not an APK.
- The complete KJV text is downloaded and validated during the GitHub Actions
  build. The source archive itself can report KJV 0/66; do not install an APK
  unless the complete-KJV workflow step and APK build both succeed.
- The Quran bundle contains 114 surahs / 6,236 ayahs.
- The build must still be confirmed by GitHub Actions and tested on real devices.
- Do not uninstall the installed app or clear its data to work around signing
  mismatches; this can risk Private Vault files and local data.

TERMUX QUICK START
1. Download this ZIP to ~/storage/downloads/.
2. Extract to a staging directory, not directly over the project:

   termux-setup-storage
   pkg install -y git python unzip gh
   mkdir -p ~/shorts-v9520-complete
   unzip -o ~/storage/downloads/shorts_browser_v9_5_20_complete_updates_compile_fixed.zip -d ~/shorts-v9520-complete

3. Copy into the existing Git checkout only after checking its remote:

   cd ~/shorts-project/shorts_upgraded
   git status
   git remote -v
   git branch --show-current
   cp -a ~/shorts-v9520-complete/shorts_upgraded/. .

   If this is not the correct Git checkout, stop. Do not run git init and do not
   push to an unknown repository.

4. Test and commit:

   python -m unittest discover -s tests -q
   python scripts/check_browser_only.py
   python scripts/check_scripture_assets.py
   git diff --check
   git add -A
   git commit -m "Fix v9.5.20 Java compilation and consolidate updates"
   git push -u origin "$(git branch --show-current)"

5. Check the actual APK build:

   gh run list --limit 5
   gh run view --log-failed

The ZIP path above is the downloaded filename. If your phone renames downloads,
use the actual filename shown by: ls ~/storage/downloads/*.zip
