# Shorts Browser v9.5.27 — fingerprint diagnosis and in-app update guide

This is Android source, not an APK. It uses Java/Gradle and the Android SDK only: **no Node.js and no backend**.

## What's changed

- Settings → App updates now has **Check & update**. It checks the public stable release feed, downloads a newer trusted APK automatically, then opens Android's package installer. Android still requires user approval.
- Retry download is available if downloading fails.
- Private Vault → Vault settings now has **Check fingerprint compatibility**. It reports Android version/API, secure screen-lock status, fingerprint hardware detection/enrollment, whether a vault fingerprint wrapper is stored, and a plain-language compatibility status.
- Android supplies a bounded error code/text when fingerprint authentication stops; enrollment/setup failures also show the failed phase and exception type. This helps diagnose device-specific failures without revealing PINs, passwords, key material or biometric templates.
- Android version is `9.5.27`, `versionCode` is `52`.

## 1. Download and extract

Download `shorts_browser_v9_5_27_fingerprint_update.zip` into the phone's Downloads folder. In Termux:

```bash
termux-setup-storage
pkg update -y
pkg install -y git python unzip gh
mkdir -p ~/shorts-v9527-stage
unzip -o ~/storage/downloads/shorts_browser_v9_5_27_fingerprint_update.zip -d ~/shorts-v9527-stage
```

## 2. Copy into the existing checkout

```bash
cd ~/shorts-project/shorts_upgraded
git status
git remote -v
cp -a ~/shorts-v9527-stage/shorts_upgraded/. .
```

Confirm `git remote -v` is the right private source repository. Back up or commit local work before copying. The ZIP does not include a `.git` directory, so this keeps your existing checkout and remote.

## 3. Run the checks

```bash
python -m unittest discover -s tests -q
python scripts/check_browser_only.py
python scripts/check_scripture_assets.py
```

Expected local result: **312 tests pass** and the browser-source checker passes. The local scripture checker still reports 0/66 full KJV text files in this archive; the GitHub Actions build downloads and validates the KJV corpus before creating an APK. Do not install an APK if the workflow's complete-KJV validation or Android build fails.

## 4. Push source to GitHub

```bash
git add -A
git commit -m "Improve fingerprint diagnostics and in-app updates"
git push -u origin "$(git branch --show-current)"
```

If needed, authenticate using `gh auth login`. Never commit a signing key, password, base64 keystore or access token.

## 5. Configure permanent release signing (required for in-app updates)

Android accepts an in-place APK upgrade only when the application ID matches, the signing certificate matches (or has a valid proof-of-rotation), and the new version code is not lower. The app ID is `com.shorts.downloader`. A button cannot bypass Android's signature check.

Create a permanent release signing key **once** in Termux. Keep the original keystore and password backed up securely outside your project:

```bash
pkg install openjdk-17 coreutils gh
keytool -genkeypair -v \
  -keystore "$HOME/shorts-release.p12" \
  -storetype PKCS12 \
  -alias shorts-browser \
  -keyalg RSA -keysize 3072 -validity 10000

base64 "$HOME/shorts-release.p12" | tr -d '\n' > "$HOME/shorts-release.b64"
keytool -list -v -keystore "$HOME/shorts-release.p12" -alias shorts-browser
```

Write down the `SHA256` certificate fingerprint printed by `keytool`. Do not send the keystore, passwords or base64 data in chat, and do not put them inside the repository.

In the **private source repository** on GitHub, open **Settings → Secrets and variables → Actions** and add these repository secrets:

| Secret | Value |
|---|---|
| `SHORTS_KEYSTORE_BASE64` | Contents of `~/shorts-release.b64` |
| `SHORTS_KEYSTORE_PASSWORD` | Keystore password you chose |
| `SHORTS_KEY_ALIAS` | `shorts-browser` |
| `SHORTS_KEY_PASSWORD` | The signing-key password (use the same value if that's how you created it) |
| `SHORTS_RELEASE_CERT_SHA256` | SHA-256 fingerprint printed by `keytool` (remove spaces/colons if convenient) |

Keep that exact key for all future release APKs. If lost, future APKs cannot normally update the installed app.

## 6. Publish the update feed

The app checks the latest stable release in the public repository `wunmiade69-sudo/shorts-browser-updates`. That repository must exist and have a public, non-draft, non-prerelease release with an APK attached.

For automatic publishing from a version tag, create a fine-grained GitHub token scoped only to the updates repository with **Contents: Read and write**, then add it to the private source repository's Actions secrets as `SHORTS_UPDATES_TOKEN`. Never commit or paste this token.

After the source push succeeds and all signing secrets are configured, tag this version:

```bash
git tag v9.5.27
git push origin v9.5.27
```

Watch the workflow in GitHub Actions. It must build the **signed release APK**, verify the release certificate, pass complete-KJV validation, and publish the APK to the public update feed. A successful debug artifact alone is not enough for in-app update checking.

If you do not configure `SHORTS_UPDATES_TOKEN`, download the signed release APK artifact from the successful workflow and manually attach it to a GitHub Release in `wunmiade69-sudo/shorts-browser-updates`, using tag `v9.5.27`. Keep the repository public because the installed app queries the latest release anonymously.

## 7. Important: moving from your current installed APK

Open **Settings → App updates** in the currently installed Shorts Browser and check its **Build type** before replacing anything.

- If it says **RELEASE BUILD**, installing `9.5.27` over the app should retain data if the release certificate is the same as the installed certificate.
- If it says **TEST BUILD (debuggable)**, it cannot install a differently signed release APK over it. The previous workflow logs indicated the default temporary GitHub debug key was being used, so a key mismatch is likely. There is no safe code trick to bypass this.

**Do not uninstall yet.** If a one-time move to the first permanent release is required, first export and verify your encrypted Private Vault backup, keep its recovery password, export any notes/bookmarks the app supports, and copy important downloads to shared storage. Uninstalling removes app-private data. Proceed with a migration only when your backups are verified and you accept that some local preferences may need to be set up again.

Once the phone has the first permanent release-signed build, future updates should follow this path: **Settings → App updates → Check & update → approve Android's installer prompt.** You should not need to uninstall between compatible releases.

## 8. Fingerprint troubleshooting on your phone

1. Open **Private Vault → Vault settings → Check fingerprint compatibility**.
2. If Screen lock says not set, configure a phone PIN, pattern or password in Android Settings.
3. If Sensor says not detected, first confirm Android Settings itself offers fingerprint unlock and can read a saved fingerprint; an app cannot fix missing or broken hardware.
4. If Phone fingerprint enrolled says no, enroll a fingerprint in Android Settings.
5. If basic checks pass but setup still fails, unlock the vault with its PIN, disable **fingerprint only** (do not reset the vault), then try Enable fingerprint again. Read the phase/error type shown on failure.
6. If Android's Keystore rejects the cryptographic operation on this firmware, keep using the vault PIN and report the diagnostic result. Shorts Browser deliberately does not replace encrypted fingerprint protection with a fake/local-only check.

The code has legacy FingerprintManager support for older Android versions, but only a real-device test can establish whether that phone's sensor and Android Keystore support the required cryptographic operation. Do not share the vault PIN, recovery password, private files or backup in a troubleshooting message.

## 9. Final release checks

After the first signed release is installed, check that the About section shows `9.5.27`, use the update screen to confirm the installed build channel and update status, open the Private Vault with the existing PIN, inspect the fingerprint compatibility details, and test a newer dummy release before relying on automatic updates. This workspace has not compiled the final APK or tested it on the physical phone; GitHub Actions and real-device validation are still required.
