# Shorts Browser v9.5.6 — Updates and signing

This project remains **Node.js-free**. Android builds use Java 17, Gradle and the Android SDK.

## What appears in the app

Go to **Settings → Check for updates**. The native Updates screen checks the latest stable GitHub Release for `wunmiade69-sudo/shorts-browser-updates`. It compares the version with the installed APK. If a newer release includes an `.apk` file, the user can choose to download it. Android's package installer then asks for explicit approval before installation. Neither download nor installation is automatic. The release feed must exist and be public; a private code repository cannot be queried anonymously from a mobile app.

## One-time signing setup

Use ONE persistent release signing key for all installed release APKs. A debug APK built on a fresh GitHub runner uses a different debug key, and cannot safely install over an app signed by another key.

On your personal phone in Termux, with `openjdk-17` installed:

```bash
keytool -genkeypair -v -keystore "$HOME/shorts-release.jks" -storetype PKCS12 -alias shorts-browser -keyalg RSA -keysize 3072 -validity 10000
base64 -w 0 "$HOME/shorts-release.jks" > "$HOME/shorts-release.b64"
```

Choose a strong keystore password and securely back up the `.jks` file and passwords *outside GitHub*. Do not upload the JKS, plaintext passwords or base64 value to your repository or share them in a chat. If the key is lost, future updates will not be able to replace APKs signed with it.

In your **private source repository → Settings → Secrets and variables → Actions**, create these five repository secrets:

| Secret | Value |
| --- | --- |
| `SHORTS_KEYSTORE_BASE64` | Contents of `~/shorts-release.b64` |
| `SHORTS_KEYSTORE_PASSWORD` | Keystore password |
| `SHORTS_KEY_ALIAS` | `shorts-browser` |
| `SHORTS_KEY_PASSWORD` | Signing-key password (normally same as keystore password for PKCS12) |
| `SHORTS_RELEASE_CERT_SHA256` | SHA-256 digest of the signing certificate, obtained from a **trusted local keystore** |

The GitHub Actions workflow always builds the debug APK. When all five secrets exist, it ALSO builds `shorts-browser-signed-update-apk` using the same release key. Check the build succeeds; the update APK will be inside that artifact.

## Publish the update feed

### Optional automated tagged releases

When you have created the public `wunmiade69-sudo/shorts-browser-updates` repository and configured all five signing secrets, create a **fine-grained GitHub personal access token** limited to the updates repository with **Contents: Read and write** permission. Store it as an Actions secret named `SHORTS_UPDATES_TOKEN` on the *source* `shorts-browser` repository. Do not paste the token into Termux chat logs or commit it.

Once the matching release version is committed to `main`, trigger publishing with:

```bash
git tag v9.5.6
git push origin v9.5.6
```

The tag runs GitHub Actions. If release signing is configured and the update token exists, the workflow builds a signed release APK, checks the signer, and publishes `app-release.apk` and `SHA256SUMS.txt` under that tag in the public updates repo. An ordinary `main` push only creates build artifacts. A missing token or missing signing secrets **does not** publish an update. Do not reuse a tag for changed source; release a newer version instead.

### Manual publishing alternative

Create a separate **public** repository named `shorts-browser-updates` under the `wunmiade69-sudo` account. It can be empty apart from GitHub Releases; your app's source repository can remain private. Do not publish secrets or private user data there.

1. Download the signed update artifact from the successful build in the **private** repository. Extract `app-release.apk` from it.
2. In the public `shorts-browser-updates` repository, make a GitHub Release with the tag `v9.5.6` (or the exact newer `versionName`).
3. Attach `app-release.apk` to that Release. Mark it as the latest **stable** release (not draft/prerelease).
4. Subsequent versions must increase `versionCode` and `versionName`, use the same app ID (`com.shorts.downloader`) and be signed with the **same** release key.
5. In Shorts Browser, open **Settings → Check for updates**. A newer public release can then be downloaded and installed with Android approval.

To create a Release from Termux after downloading the signed artifact and extracting it to `~/shorts-apk`:

```bash
gh release create v9.5.6 "$HOME/shorts-apk/app-release.apk" \
  --repo wunmiade69-sudo/shorts-browser-updates \
  --title "Shorts Browser 9.5.6" \
  --notes "Android update and cleaner interface improvements"
```

If your public release repository has not been created, or has no release assets yet, the in-app checker shows an appropriate message. The first v9.5.6 signed APK is your baseline; the checker will show an update when a version newer than 9.5.6 is published.

## About your currently installed debug APK

**Important:** If the installed APK came from earlier GitHub Actions debug builds, it almost certainly has a different signing key. Android will reject installing the first release-signed APK over it. You may need to export/back up important app data and uninstall the old debug app *one time* before installing the first signed release. This is an Android signature requirement, not something an updater can bypass. After switching to consistent signed releases, newer signed versions can install over existing versions and normally keep app data. Files stored in public Downloads are not the same as browser history stored in app-private data.

## Android device support

- Minimum Android API 24 (Android 7.0); builds target API 34. Not every phone, vendor skin, media codec or Android version is covered by offline tests.
- Cleaner uses responsive two-column mode cards (three on 600dp+ screens), scrollable results and a visible action footer.
- Haptic feedback is given on supported taps; devices with vibration disabled or no vibrator remain usable.
- Short transitions honour Android's reduced-motion setting on API 26+.
- The cleaner scans only selected folders and granted media. Older Android versions show an alternative to the Android 11+ media-trash API.
- Android 8+ may request **Allow from this source** for sideloaded APKs. Installation is always confirmed by the user.

If you later distribute through Google Play, replace this APK-sideload updater with Play In-App Updates and review the store's `REQUEST_INSTALL_PACKAGES` policy.

## Verify the release key stays the same

The signed build now runs `apksigner verify --print-certs`. To pin the expected release key,
read the **Signer #1 certificate SHA-256 digest** from your trusted release keystore or a verified first signed build,
then store the digest as an Actions secret named `SHORTS_RELEASE_CERT_SHA256`. This is now required before **any** signed APK build; a partial signing setup fails the workflow rather than publishing an unexpected APK.
Later signed builds fail if a different signing certificate appears. Do not publish
keystore/password data. The public updates repository must have a stable signed APK
attached to the latest release; an Actions debug artifact is **not** an update feed.

Android always requests installation approval. The app does not silently replace itself.
A debug APK built on GitHub with a different temporary key cannot be upgraded over
with a release key without a one-time migration/reinstall, so back up what matters first.


## v9.5.6 signing safety

All five signing secrets are mandatory together: `SHORTS_KEYSTORE_BASE64`,
`SHORTS_KEYSTORE_PASSWORD`, `SHORTS_KEY_ALIAS`, `SHORTS_KEY_PASSWORD`, and
`SHORTS_RELEASE_CERT_SHA256` (the SHA-256 certificate fingerprint, not a private key).
A partially configured release build now fails rather than creating an unexpected APK.
Version tags must match Android `versionName`. No signed version can be silently installed;
Android asks the user, and only APKs with the same signing certificate can update the app.
Treat your keystore as irreplaceable: keep a secure backup outside GitHub.

## v9.5.6: stable TEST builds and the in-app check

If you use the GitHub Actions **debug** artifacts for development, add a separate persistent **test** keystore using the optional `SHORTS_DEBUG_KEYSTORE_BASE64`, `SHORTS_DEBUG_KEYSTORE_PASSWORD`, `SHORTS_DEBUG_KEY_ALIAS`, and `SHORTS_DEBUG_KEY_PASSWORD` repository secrets. The new workflow then signs debug APKs with that same **test** key across CI runs. Do **not** use the release keystore for debuggable APKs. See `V9_5_4_NAVIGATION_UPDATE_FIXES.md` for a safe setup procedure.

Once your phone is installed with a debug APK from an older GitHub runner, a **one-time app backup and key migration** may be necessary. No updater can install a different-signer APK over it. After you install the baseline debug APK with a stable test key, later same-key debug APKs can normally upgrade without uninstalling. Production update checking requires a newer public, stable GitHub Release and the SAME production release signing key.
