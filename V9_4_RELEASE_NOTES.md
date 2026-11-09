# Shorts Browser v9.4.0 — Security & reliability

## Changes

- **Download actions match their labels.** Remove from list does not delete a downloaded file or cancel a transfer. Cancel an incomplete download and Delete downloaded file use separate confirmation dialogs. Retry still requires a direct supported website URL; protected streams are not supported.
- **Better download diagnostics.** The Downloads tab distinguishes waiting for Wi-Fi, offline waits, Android auto-retry, permission errors, expired links, server failures and rate limiting.
- **Cleaner safeguards.** Before permanent deletion from a chosen folder, recheck write access, current file size and, for detected duplicates, the exact SHA-256 fingerprint. Changed or inaccessible items are kept. Never auto-delete; Android system Trash still needs user approval.
- **Website privacy.** Normal browser blocks third-party cookies by default. Toggle this once in Settings when a login page requires cross-site cookies. Third-party cookies can carry cross-site tracking; enabling them reduces privacy.
- **App diagnostics.** A local report shows app version, Android API, System WebView version and broad capability information. The user may copy it. It does not include browsing history, URLs, bookmarks or file names and is not uploaded to a server.
- **History cleanup.** Clearing history from Settings also clears active tab navigation histories. Cookies are cleared separately under Clear cookies and website data. Bookmarks remain.
- **Update safety.** Signed builds require the same release key and a pinned certificate fingerprint. A partially configured release workflow or mismatched version tag fails instead of making a misleading release. Android still requires installation consent.
- **No Node.js.** Android Java + bundled HTML/CSS/JS, Gradle/JDK/SDK only.

## What still needs verification

The 100 offline regression/source tests, Java parser, XML parser and browser audit cannot compile or run the full Android APK. GitHub Actions must complete `assembleDebug`, then real Android devices should test Android 7–current supported versions, small and large screens, download failures, third-party cookie login flows, media services, PiP, Cleaner Trash/document deletion and signed update installation.

## Update procedure

Extract `shorts_browser_v9_4_security_reliability.zip` over `~/shorts-project`, remove obsolete migration artifacts, run tests, then commit and push. See `ANDROID_BUILD_GUIDE.md` for exact commands. Do not uninstall the current working APK until the replacement build succeeds; signed upgrades require the same certificate.
