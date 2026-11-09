# Shorts Browser v9.5.4 — Navigation and update-channel improvements

**Updated Android Java source, no Node.js.**

## Navigation / Library

- Library search is a compact magnifying-glass icon in the top-right header. Tap to expand a 42dp filename search field; X closes the field and clears filtering. Search uses current media, downloaded-file, or selected-folder listing.
- Back, **Home**, Forward and a numbered Tabs button are always available. On phones narrower than 420dp, navigation gets a compact dedicated row, keeping the editable website address visible.
- The Tabs icon shows the total count of active **regular** browser tabs, with an X on each tab preview; it updates after opening/closing tabs, and reflects sessions restored after relaunch. Private browsing is a separate process/session and is not included in this regular-tab count.
- One final tab is always kept: close it by navigating to Home instead of destroying the last WebView.

## Why earlier APKs had to be uninstalled

A GitHub Actions default debug APK is signed with a temporary Android debug keystore. A new runner may generate a DIFFERENT key, making Android reject the new APK as an update. The updater cannot bypass Android signature verification. Neither changing version numbers nor adding an Install button repairs a mismatch.

### A. Development testers: permanent TEST signing key

1. Create a SEPARATE **test** keystore locally, never the production release keystore. On a trusted Termux device with OpenJDK installed:

```bash
keytool -genkeypair -keystore "$HOME/shorts-debug-test.p12" \
  -storetype PKCS12 -alias shorts-test -keyalg RSA -keysize 3072 -validity 10000
base64 -w 0 "$HOME/shorts-debug-test.p12" > "$HOME/shorts-debug-test.b64"
```

2. In your **private** GitHub source repository's Settings → Secrets and variables → Actions, set all four secrets:
   - `SHORTS_DEBUG_KEYSTORE_BASE64`: contents of the local `.b64` file
   - `SHORTS_DEBUG_KEYSTORE_PASSWORD`: the test keystore password
   - `SHORTS_DEBUG_KEY_ALIAS`: `shorts-test`
   - `SHORTS_DEBUG_KEY_PASSWORD`: the key password (usually the same for PKCS12)
3. Push the update to `main`. The Android workflow detects all four secrets, decrypts the test keystore in the temporary runner folder, signs `assembleDebug` consistently, and deletes the temporary key file after compilation. All four values must be present; partially configured signing fails safely.
4. **One-time migration:** The old APK signed with a different key cannot be overwritten. First export important in-app data and back up any app-private state. After removing the old test APK, install the first **stable-test-key-signed** debug APK. Later debug APKs signed with the same test key and increasing version codes can normally be installed over it without uninstalling.
5. Keep the original test keystore and its password backed up safely outside GitHub. If lost, future debug APKs cannot replace earlier builds signed with it.

Never send the keystore, secret values or passwords into chat, commit them, or use the production release keystore for a debuggable/test APK.

### B. Users: permanent RELEASE signing key

For production installs, set the five existing `SHORTS_KEYSTORE_*` and `SHORTS_RELEASE_CERT_SHA256` secrets as documented in `RELEASE_UPDATES_GUIDE.md`; install an initial release-signed APK, then publish newer signed `app-release.apk` assets under version tags in the PUBLIC `shorts-browser-updates` GitHub Releases repository. `Settings → Check for updates` reads that public feed. A stable test/debug APK and a release APK intentionally use different signing keys and do NOT upgrade over one another.

`Settings → App updates` now labels your installed build as **TEST BUILD** or **RELEASE BUILD**, provides a link to the appropriate test builds, checks the latest public release, and refreshes the Install button when a new release APK finishes downloading. For an installed test build, public signed-release APKs are not presented as compatible in-place upgrades.

The **Android installer always requires user approval**, and it verifies app identity and signature. If the public updates repository contains no latest stable release with an APK, the checker cannot find an update. Signed release publication and on-device acceptance tests are still required.

## Quality checks

```bash
python -m unittest discover -s tests -v
python scripts/check_browser_only.py
```

Offline tests and syntax checks are not substitutes for compiling `assembleDebug` on GitHub Actions or testing install-over-existing with the **same** signing key on an actual device.
