# Shorts Browser 9.5.19 — Transfer Stability + Bible Reader

## Scope
- All previous source files and package identity preserved; no changes to any `Vault*` file.
- Retains the v9.5.19 portrait ZXing QR scanner resource hotfix.
- **Transfer responsiveness:** `TransferSession.close()` now sends the existing `DISCONNECT2` message from a daemon worker instead of attempting network I/O on Android's UI thread. A 500 ms watchdog closes stalled sockets.
- **Transfer navigation:** backgrounding an unpaired receiver displays a disconnected state rather than silently returning to Home. Sending a batch no longer forces an immediate connected-screen rebuild.
- **Radar lifetime:** cancels and removes infinite animator listeners when the view is replaced or detached.
- **Bible reading room:** a separate, offline WebViewAssetLoader page with selected public-domain King James Version Scripture, scripture search limited to the included passages, today's reading, bookmarks, a seven-day plan, and personal notes saved locally. The **complete Bible is not included offline**; a link opens the free full Bible online.

## Validation and remaining risk
- Python/JVM regression tests, Java syntax audit and standalone browser consistency can run locally without Node.js.
- Real Android Gradle APK compilation **not confirmed** by the offline source tests; use GitHub Actions.
- Actual ANR root cause has **not been confirmed** by logcat. A device log is needed if the freeze happens again.
- Two-phone transfer success/reconnection and Bible storage persistence require physical testing.
- Install only with the same signing key and application ID to retain installed app data. Keep backups of your important files. Never uninstall or clear app storage before confirming compatibility.

## How to locate Bible
Open Shorts Browser → Browse → Explore → Bible, or Settings → Bible reader.

## Reproduce and capture an Android ANR (only if the problem persists)
1. Open Nearby Transfer on two phones, connect by QR and attempt a small file transfer.
2. Note whether the freeze happens when selecting files, tapping Send, or disconnecting.
3. Capture a redacted Android bug report/`adb logcat` around `ANR in com.shorts.downloader` for targeted diagnosis. Remove personal file names, URLs, QR pairing data, or access tokens before sharing.
