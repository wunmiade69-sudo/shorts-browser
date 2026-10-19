# Shorts Browser 9.2.0 — Stability & Experience

## New and improved

- **Downloads:** tap a download row for Open, Retry failed download, Cancel pending/running,
  or Remove. Retry requests use the saved original link; expired links may fail. Android
  DownloadManager manages its own network pauses. It does **not** expose reliable manual
  Pause/Resume controls; the app does not pretend otherwise.
- **Cleaner:** review selected filenames and estimated bytes before a destructive operation.
  Compatible Android media is moved to Android Trash, recoverable through the phone's
  Files or Gallery Trash where available. Files in a chosen folder may be deleted permanently.
- **Tabs:** restores up to 12 tab URLs on launch and the last active tab; includes Close all
  with confirmation. Only URLs, not page snapshots, are restored.
- **Videos:** saves a local playback position and adds Continue watching to Library.
  On-screen controls can be locked/unlocked while videos play.
- **Music:** favourites, recently played, named saved playlists, optional embedded album
  artwork, and artist information. Background playback, queue, shuffle, repeat and timer remain.
- **Privacy:** Browser menu → Site settings shows connection security and access policy,
  with a way to clear website data. Camera, microphone and location are never granted
  automatically. This release does not add a private-browser mode.
- **Visual polish:** native dialogs follow the dark/gold theme with responsive existing
  layouts, accessible descriptions, 44dp+ browser buttons and video lock SVG icons.
- **Updates:** signed release builds verify their APK signatures; optional signer SHA-256
  pin protects against accidental key changes. Check for updates still uses public
  GitHub Releases and Android's consent-based installer.

## Compatibility and limitations

- No Node.js. Java 17, AndroidX, Android Gradle Plugin and SDK 34 are used.
- minSdk 24 (Android 7+). Real-device behaviour varies by version, vendor and file codec.
- Code checks and tests run offline. A successful GitHub Actions Android compilation and
  on-device tests are required before claiming production readiness.
- Existing v9.1 debug APK signatures from different GitHub runners may not match. For
  seamless future updates, switch to a permanent signing key with the release guide.
- Browser downloads only work for direct links the website actually offers for permitted use.
