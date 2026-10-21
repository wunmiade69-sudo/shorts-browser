# Shorts Browser v9.5.19 — Send/Receive Android Go hardening + KJV Bible reader

This is a SOURCE update, not an APK. VersionName remains 9.5.19 and versionCode remains 44 to preserve this project's current release baseline. Android APK/physical phone crash diagnosis is still required.

## Transfer work
- Removes the infinite radar animation from the Send connection screen; substitutes a low-cost static pairing emblem.
- Detects low-memory Android phones (Android low-RAM flag or <=128 MB app memory class) and disables cosmetic animations/uses static connection graphics.
- Throttles UI updates during file streaming to about 4 updates/sec, avoiding large piles of main-thread progress callbacks.
- Performs metadata queries for files chosen with Android's document picker off the UI thread.
- Makes socket/ServerSocket shutdown asynchronous, so UI navigation doesn't wait on slow network teardown.
- Adds guards for QR scanner initialization/result failure; keeps ZXing library resource hotfix and portrait scanner intact.
- Defends Wi-Fi connection callbacks against races after cancellation and avoids stale callbacks starting sessions.
- Reduces the generated QR bitmap to 288x288 and uses batch pixel setting to use less CPU/memory.
- Retains same-Wi-Fi connection, user-approved hotspot joining, and manual Wi-Fi fallback for older Android.
- Keeps encrypted local sockets with receiver approval and content hashing. No change to Private Vault code.

## Bible work
- Replaces the KJV reader layout with a responsive, dark, premium text-first interface designed to fit narrow phone screens.
- Adds a prominent **Back to Shorts Browser Home** control on every reader view. Android hardware Back also exits to the browser.
- Removes the external public-domain Bible link and external Bible asset fetching.
- Adds persistent A-/A+ text-size controls alongside saved passages, private notes and seven-day plan.
- The bundled library contains 12 **selected King James Version (KJV) passages**, not an entire 66-book Bible. No claim of a complete offline Bible.
- Quran reader is **not** included in this release; planned as a separate, equally prominent optional reading section, subject to an authorized text source.

## Validation performed here
- `python -m unittest discover -s tests -q` => **266 tests passed** (on a host with a JDK).
- `python scripts/check_browser_only.py` => **passed**.
- Additional functional JVM loopback harness: encrypted TCP handshake, 175,541-byte transfer, consent, content verification, reverse-direction transfer on same socket => **passed**.
- Missing in this environment: Android SDK/Gradle APK compilation, Logcat stack trace from affected device, QR camera test, actual dual-phone test and Pop 2F device test.

A screenshot reading **'Shorts Browser keeps stopping'** indicates a crash, not a proven ANR. No stack trace has been provided, so these changes harden plausible failure paths but do not prove the exact crash is resolved.

## Android compatibility
- Android app minSdk: 24, transfer feature min API 26 (Android 8.0). `WifiNetworkSpecifier` automated local Wi-Fi joining requires API 29 (Android 10), so older Android phones use same-Wi-Fi or manual join. Local-only hotspots start with API 26 subject to device support.
- Camera access and local Wi-Fi capabilities depend on actual hardware permissions and vendor behavior; not every handset supports local-only hotspots.
- Both phones must have the same compatible build and remain on the same reachable local network. This is **not** Android Quick Share and needs no mobile data for local file transport.

## Device test checklist
1. Install a signed APK with the **same signing certificate** over the installed app; do not uninstall or clear app data.
2. On a low-memory TECNO/Android Go handset: open Home → Send → back → Send several times, checking that no crash occurs.
3. On a second compatible handset: Receive; scan its QR with Sender; send a 10 KB TXT file and a 1 MB picture. Approve each batch on the receiving phone.
4. Reverse the send direction on the still-connected session; verify both file hashes/byte sizes match on disk.
5. Try connection interruption, cancelled QR, receiver declining a batch, app backgrounding, and manual hotspot join on Android 8/9.
6. Open Bible → read selected Psalm → Save → A+ → private note → Back to library → Back to browser. Reopen and check settings persist.
7. If crash remains, collect the **Fatal Exception** block from Android Logcat around the crash, without passwords, QR codes, or private files.

## Collecting the exact crash trace from a computer (Android developer mode)
1. Enable USB debugging and connect the handset to a computer with Android platform-tools installed; approve USB debugging.
2. Run `adb logcat -c`, reproduce tapping Send, then run `adb logcat -b crash -d > shorts-send-crash.txt`.
3. Share the **FATAL EXCEPTION** section naming `com.shorts.downloader` after removing private details. Do not post the entire log publicly.

The full Android workflow remains under `.github/workflows/android.yml`. No Node.js is required.
