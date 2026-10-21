# Shorts Browser v9.5.18 — Persistent Sharing & App Links

## Purpose

Android-to-Android Shorts Transfer now uses a **persistent, bidirectional** local-Wi-Fi connection. Both phones must have **v9.5.18**. A v9.5.17 sender/receiver cannot participate in the upgraded STX2 session.

## How to test on two phones

1. Install the new build on **both** Android phones, keeping the existing signature and private data intact.
2. Put both phones on the same trusted Wi-Fi (simplest first test).
3. On phone B, open Shorts Transfer > **Receive** and wait for the QR.
4. On phone A, open Shorts Transfer > **Send** and scan B's QR. Verify that both screens animate a rocket and display **Connected** plus the other phone's device name.
5. On A, tap **Photos**, **Videos**, **Music**, **Files**, **Apps (APK files)** or **Contacts (exported .vcf files)**. The Android document picker permits explicit user selection. Do not expect the app to extract installed apps or contacts without consent.
6. Tap **Send files**. B must review and approve the batch. Check that the resulting files open and have the correct contents.
7. Without reconnecting, send a second batch from A. Then select files on B and send a batch back to A. Try overlapping sends.
8. Open **Received Files** and **History**, then return to the active session. These views must not disconnect either phone.
9. Tap **Disconnect** on either device. Both phones should show a disconnected state. Repeat with Wi-Fi manually disabled (may take up to ~90 seconds to detect a silent link failure).
10. Repeat the tests using **Create temporary Wi-Fi hotspot**; test Android approval and gateway connectivity.

## Browser link tests

- Search for a Telegram public group and tap `https://t.me/...` from a search result. Shorts Browser should offer **Open in Telegram** or **Stay in browser**.
- Test a Telegram `tg://` redirect and a supported `intent://` deep link with Telegram installed. A secure confirmation is required before leaving Shorts Browser.
- Try an ordinary link and verify it still stays in the browser. Try `file://` and arbitrary intent redirections; these must not be executed.
- Repeat with WhatsApp and Discord website links. Telegram and WhatsApp app prompts are also included in private mode (with explicit privacy warning).
- Verify behavior when the app is **not installed**; it should not silently claim success.

## Limits and security notes

- The STX2 wire format is built from the earlier authenticated AES-GCM local-Wi-Fi framing. It has JVM loopback tests, **not** independent security certification.
- The in-app categories launch Android's scoped document picker for selection; a full MediaStore thumbnail gallery, installed-app export, and direct Contacts app integration are **not** part of this release.
- Wi-Fi pairing uses QR codes containing temporary session credentials; **never publish the QR**. The receiving phone must approve each batch. No Private Vault integration is provided.
- Background transfer service, interrupted-batch resume, cross-platform iOS implementation, and fully automatic nearby device discovery are **not yet available**. Both apps should remain open while sharing.
- Incomplete files are kept separate and deleted after interruption; previously completed files may remain on disk if a later file in the same batch fails. Sender and receiver must reconcile after a failure.
- Android SDK/Gradle APK compilation and actual two-phone Wi-Fi interoperability **must be verified on GitHub and hardware** before deployment. Successful JVM tests are not a substitute.

## Release verification

- `python -m unittest discover -s tests -q`
- `python scripts/check_browser_only.py`
- `javac` plus `java TransferSessionTest` checks multi-batch, reverse direction, overlapping sends, and disconnect on JVM sockets.
- Android source syntax audit includes 38 `.java` files; Android app compilation pending GitHub.

## No Node.js

The project continues to use standalone Android Java and Gradle. This update does not add Node.js or a cloud backend for file transfer.
