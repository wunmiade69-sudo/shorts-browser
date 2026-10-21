# Shorts Browser v9.5.13 — Media library and downloads

This is **updated Android source code**, not a compiled APK. The ZIP still builds with the Android Gradle/Java workflow and does not require Node.js. It preserves the previous version's browser-selection and fingerprint source changes.

## Library: Music and Videos

- Top-bar actions: search, list/grid switch and overflow menu with **Sort by**, **Select all**, **Cancel selection**. Date-sorted lists show day headings with a quick select-day control.
- File overflow menus now provide **Select**, **Share**, **Rename**, **Compress to ZIP**, **File info**, and **Delete**. Opening a thumbnail continues to launch the appropriate player. A selected-file bar allows bulk sharing or deletion.
- On Android 11+, file deletion and rename use Android MediaStore confirmation where required. Bulk delete prompts once and only shows **File deleted** after the Android operation succeeds. The app cannot delete files outside its Android permissions.
- ZIP creation uses the system Save As picker and streams data off the UI thread. ZIPs often **do not significantly reduce MP4/MKV/MP3 file size**, which is already compressed.
- Media is queried with scoped Android permissions, not all-files access. Grid preview loading remains with MediaPreviewCache.

## Downloads

- In Downloads, each item displays a three-dot options button. Completed downloads can be opened, shared, copied to another name/location, compressed to ZIP, inspected or deleted. A delete confirmation precedes removal; **File deleted** is shown on success.
- **Select all** is scoped to the displayed download filter (All, Active, Completed or Failed) and current search. Bulk delete/cancel requires confirmation.
- New direct HTTP/HTTPS links go through an app-managed foreground download service. Pause stores the partial file; Resume requests the remaining bytes using HTTP `Range` and verifies `Content-Range`. If the server ignores Range it safely **restarts from byte zero**, rather than pretending to resume. Wi-Fi-only policy is respected; if a transfer is interrupted, reopen Downloads and tap Resume.
- Older downloads queued by previous builds still use Android DownloadManager: they can be shared and deleted, but Android does **not** expose a manual pause/resume operation for them. These items say so in their download menu.
- Successful new downloads on Android 10+ are published through MediaStore into **Downloads / Shorts Browser**. On Android 7–9, completed items remain in the app's externally scoped folder and are shareable through FileProvider. Partial files remain private until finished.
- No automatic deletion, no hidden broad storage permissions, and no file is deleted simply by removing a download record.

## Direct video links

Page Downloads now offers **All / Videos / Music / Files** category tabs. Video detection includes directly offered MP4, M4V, WebM, MOV, MKV, AVI and 3GP files, supported media tags, and explicitly marked download links.

To download a video, open a website that **offers a direct, permitted video download**, tap the browser's download icon and choose **Videos**. If none appear, the site did not expose a direct video link; the browser cannot turn a search-results page or a streaming-only/DRM-protected video into a downloadable file. Copy-pasting a direct file URL still works.

## Validation and device checks

- Existing source/JVM regression tests, plus new resume-range tests: **210 passed**.
- Java parser syntax audit: **34 files**, **0 syntax errors**.
- `python scripts/check_browser_only.py`: passes.
- **Gradle APK compilation and actual Android phone testing are pending.** There is no Android SDK/Gradle installation in this editing environment. Compilation may reveal issues not caught by syntax/tests.

On your phone, confirm: download → pause → resume → open; share; rename; ZIP; delete and success message; multi-select media delete with system confirmation; list/grid switching; filter Videos on a site offering a legal MP4; switch between Wi-Fi/mobile policy; and recover an interrupted transfer. Test Android 10 and Android 14+ where possible.

**Preserve the existing Private Vault:** do not uninstall the earlier APK or clear app data. Install an APK signed with the **same signing certificate** over the old installation after making a verified vault backup. Keep your PIN and recovery password.
