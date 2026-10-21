# Shorts Browser v9.5.20 — stability and reading update

## Change summary

- **Send & Receive:** Home and browser menu now open `SystemShareActivity`. This uses the system document picker plus Android Sharesheet, which can hand off to Bluetooth or another installed service. **The old QR/socket transfer activity is no longer registered in the Android manifest and cannot be launched from the browser.** Old transfer sources/tests remain for historical protocol regression coverage and can be deleted only after successful real-device rollout.
- **Low memory:** Native screen uses no animated radar, local Wi-Fi socket, polling service or QR pairing. Supports Android API 24+ source configuration, including Android 8.1 Go. Availability of Bluetooth/Quick Share depends on the phone.
- **Bible & Quran:** Reading Library retains the 66-book KJV index and the 114-surah Arabic Quran corpus. KJV's full book files are downloaded and validated on GitHub Actions; no complete KJV text is included in this standalone source ZIP. The build fails if all 31,102 KJV verses are not present. The Quran corpus is bundled locally.
- **Notepad:** Added explicit Android document export/import of notes and bookmarks. This backup is JSON and **not encrypted**. Restore combines bookmarks and preserves existing notes unless the imported note has a newer timestamp. Notes backup contains no Private Vault content.
- **In-app Guide:** Eight updated slides for browsing, downloads, library, Send/Receive, KJV, Quran, note backup and Vault safeguards. Reopen from Settings → View the app guide.
- **Version:** Android version name 9.5.20 and version code 45; existing app ID and release signing configuration remain unchanged.

## What these checks do not prove

- A successful full Gradle Android build and signed APK release have **not** been completed in this environment.
- A two-phone Bluetooth transfer, crash regression check on the user's phone, lower-end TECNO Pop 2F performance and private-vault preservation during an installed APK upgrade still require physical devices.
- Scripture text should be independently reviewed for source integrity even when count validation passes. The Quran includes Arabic text without translation.

## Release gating

1. GitHub Actions must successfully complete the offline-KJV content gate, Java source checks, and `assembleDebug`.
2. For installs over an existing release, use the **same signing certificate**; do not uninstall or clear application data.
3. Test Send with a small photo and a two-file batch; receive via Android Bluetooth and open files from Downloads. Verify cancel and back navigation.
4. Test complete KJV Genesis 1 and Revelation 22, Quran 1 and 114 fully offline. Verify bookmarks, notes export and import.
5. Test PIN and fingerprint Vault access, retained vault files and tab/download persistence through a signed APK upgrade.
6. On Android Go, check that pressing Send opens the document picker without crashing. Collect filtered logcat if not.

## Data precautions

- Browser's general Backup screen is **not** the same as Reading Library → Notepad → Export backup.
- Notes JSON export is unencrypted. Do not upload it publicly or treat it as a backup of Private Vault.
- Do not use a GitHub Actions APK with a new debug signing key to replace a previously installed app. Keep the existing installation until signing is verified.
