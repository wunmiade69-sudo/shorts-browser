# Shorts Browser 9.5.1 — Cleaner and update interface

- Six Cleaner tools remain on a single screen: Videos, Music, Files, ZIPs, Temp files and Choose files.
- Native two-column/three-column rounded category cards replace cramped horizontal tabs.
- Cleaner flow: choose category → scan → select → review → Android Trash / provider delete confirmation.
- Scan spinner, restrained 190 ms content transition, touch ripples and haptic feedback (where available).
- Important warning text has been shortened into plain application language. No automatic file removal.
- Cleaner selection requires explicit confirmation, and duplicate checks still require keeping one matching copy.
- Settings includes one **Check for updates** link. Native screen checks the public GitHub release feed, downloads an APK via Android Download Manager, and asks Android for installation approval.
- GitHub Actions supports an OPTIONAL stable signed release APK when signing secrets are set. Existing debug builds remain for testing.
- Source and public update release repositories are kept separate; setup required as described in `RELEASE_UPDATES_GUIDE.md`.

Offline checks do not establish real-device or full Android build success. Test on a small phone, tablet, Android 7/8 and current Android where possible.
