# Shorts Browser v9.5.19 — Scanner, Library & Refresh Refinement

## Changes

- **Portrait QR scanner**: branded Shorts Transfer camera screen with a top-left Back control, short pairing guidance, and locked portrait orientation. QR decoding remains handled by ZXing Embedded. Back returns to Nearby Transfer without changing an active file transfer.
- **Media library selection**: date-section checkboxes are hidden during ordinary Videos/Music browsing. They appear only while selection mode is enabled. Tapping a date checkbox selects or deselects that entire date group. File menus and Select all remain available.
- **Media presentation**: cleaner rounded date headers and more intentional file-action affordances consistent with the dark/gold interface.
- **Pull-to-refresh**: downward swipe from the top of a genuine HTTP(S) webpage reloads the current tab; horizontal gestures and local home/settings screens are excluded. A thin gold progress indicator appears while loading and connection-error feedback suggests reconnecting and pulling down to retry.
- **Guide**: updated browsing and QR-pairing text, matching the new behavior.
- **Version**: Android versionName 9.5.19, versionCode 44, refreshed bundled-asset cache keys.

## Safety and compatibility

- No changes to Private Vault crypto, keys, PIN, biometric authentication, encrypted files, or signing configuration.
- No change to local transfer encryption, the wire protocol, transfer queues, or media deletion permission prompts.
- The source includes tests for scanner manifest wiring, selection-mode behavior, and browser-refresh guards.
- Tests and source syntax checks do not replace a full Gradle build or real-device UI verification.

## Android test checklist

1. Open Shorts Transfer > Send > Scan; verify the scanner stays portrait with a visible top-left Back button. Tap Back and verify it returns without scanning.
2. Pair two phones and transfer a small file, then verify the active connection and Disconnect flow.
3. Open Videos and Music; verify no date-heading checkboxes in normal mode. Open the overflow menu > Select all; verify the date-heading checkboxes appear. Use the date checkbox to deselect/reselect the date's files, and exit selection mode.
4. Search for a public webpage, switch off network, then reconnect and pull down from the top of the page; verify reload and progress indicator. Try an ordinary upward scroll and horizontal gesture; neither should reload.
5. Test desktop-mode websites, the built-in home and Settings panels, multiple tabs, downloads, video playback, and Private Vault unlock.
6. Install only over a compatible existing APK signed with the **same certificate**; do not uninstall or clear data, especially if you use Private Vault.

## Compile in GitHub Actions

Run `python -m unittest discover -s tests -q` and `python scripts/check_browser_only.py`, then push to the existing Git repository. Wait for the Gradle `assembleDebug` or signed-release step to pass before installing. If it fails, use the failing run's full ID from `gh run list --json databaseId,conclusion` and view its `--log-failed` output.
