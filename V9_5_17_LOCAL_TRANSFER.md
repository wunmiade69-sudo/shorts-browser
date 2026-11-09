# Shorts Browser v9.5.17 — Local Wi-Fi transfer prototype

## What changed

- Original `NearbyTransferActivity` Quick Share handoff replaced with an independent Android-to-Android transfer client/server.
- Premium native dark UI: animated radar and gradient hero, large **Send**/**Receive** actions, scan-to-pair, received files, history, and in-feature Guide. Reduced-motion setting respected.
- **Receiver** starts a temporary listening socket only after tapping Receive. Receivers can use an existing local Wi-Fi network or request an Android LocalOnlyHotspot; a QR contains temporary Wi-Fi credentials where applicable and a fresh session secret.
- **Sender** selects up to 100 documents through Android's Storage Access Framework and scans the receiver's QR. Android 10+ may show a system-managed Wi-Fi join consent prompt. A manual join option is provided.
- No Node.js, cloud storage, sign-in, Firebase or Play services are needed by the transfer engine. QR camera scanning uses the ZXing embedded dependency via Maven Central.
- Each encrypted frame uses AES-256-GCM with separate sender and receiver keys, derived from a random one-session 256-bit pairing secret. The receiver approves the file manifest, chunks are bounded and sequence-authenticated, files are SHA-256 verified, and incomplete `.part` files are not shown as completed.
- Received files are inside app-specific storage under `Download/ShortsReceived`; open, share through a compatible Android app, or delete from the **Received files** section. Android does not automatically put them in the public MediaStore/Downloads library.
- Normal browser downloads, games and Vault storage are not altered. This feature cannot read the encrypted Private Vault directory by itself.

## First test — phones on the same Wi-Fi

1. Build and install the v9.5.17 APK on **both** Android phones (Android 8.0/API 26 or later required for transfer).
2. Connect the phones to the same Wi-Fi network; avoid VPNs and client-isolating guest networks.
3. Receiving phone: Shorts Browser → Nearby Transfer → **Receive**, confirm QR displays.
4. Sending phone: Nearby Transfer → **Send**, pick one small test file, **Scan receiver's QR code**; grant Camera when prompted.
5. Receiving phone: review displayed file names and size and tap **Accept**.
6. Check transfer completion on both screens. Open the saved item via **Received files**, compare the original bytes and confirm duplicate filenames do not overwrite files.
7. Test multiple files, decline, cancel, insufficient storage, wrong QR, screen-off/network interruption, and deletion.

## Second test — independent Wi-Fi hotspot

1. Receiver taps Receive → **Create temporary Wi-Fi hotspot**. Approve the Nearby Wi-Fi permission. A fresh hotspot QR should appear.
2. Sender selects files and scans the new QR. On Android 10+, approve the OS Wi-Fi connection prompt. On unsupported devices use the manual Wi-Fi join instructions.
3. Confirm the Android network connection succeeds even without internet access and the file appears under Received files. Test connection loss and hotspot closure.
4. If QR only works on the same WLAN, capture logs; Android LocalOnlyHotspot/WifiNetworkSpecifier support varies by manufacturer.

## Pending before any public/prod release

- A successful GitHub Actions Gradle build (`assembleDebug`) and APK installation using the **existing app signing certificate**.
- Interoperability tests with two actual Android devices and Android versions/API 26–34+.
- External security review of the custom v1 wire protocol and Android local-network permissions; do not use it for confidential/sensitive transfers before review.
- More thorough tests of large files, interrupted/resumable transfers, background behavior and device-specific hotspot permissions.
- Add Bonjour/mDNS-based optional discovery and an interoperable iOS client after protocol review; QR pairing is the only discovery/pairing mechanism implemented here.
- Add resumable chunk transfer and persistent progress only after interruption recovery is designed/tested; **v9.5.17 does not support resume**.

## Android app requirements and limitations

- Android v9.5.17 APK requires the existing Android SDK/Gradle setup from `.github/workflows/android.yml`, plus Gradle Maven Central dependencies `com.google.zxing:core:3.5.3` and `com.journeyapps:zxing-android-embedded:4.3.0`.
- Android permissions are requested on demand: Camera for QR scanning, Nearby Wi-Fi Devices for local-only hotspot on Android 13+, Fine Location for hotspot/join on older supported Android versions, and normal Wi-Fi state permissions.
- Android system approval is required for automatically joining a Wi-Fi network. The feature does not change Wi-Fi silently.
- Certain hotspots use WPA3 or custom IP routing incompatible with the initial WPA2 joining/gateway approach. If join fails, try same-Wi-Fi transfer and report device logs.
- No device migration of Private Vault, no APK auto-installation, no automatic device discovery, no unapproved background file server and no claims of iPhone compatibility in this release.
- Protect QR codes: scanning gives temporary access to the receiver session subject to recipient approval. Close Receive when finished.

## Verify source locally (Termux)

```bash
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
```

The tests exercise Java wire cryptography on the JVM and source consistency. They **do not compile an APK** in this environment.
