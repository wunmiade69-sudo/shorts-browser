# Shorts Browser v9.5.18 — compile hotfix

## Fixed

`NearbyTransferActivity.java` used the removed method `showSendReady()` in
its error dialog (reported at line 725 of the GitHub Actions Java compiler
log). This update removes the obsolete callback; the OK action now dismisses
the informational error dialog without altering the active transfer session.

## Scope

Only the Java activity, a focused regression test, and these release notes
have changed from the v9.5.18 source ZIP. No application ID, signing
configuration, Private Vault code, or download logic has been changed.

## Validation

Run `python -m unittest discover -s tests -q` and
`python scripts/check_browser_only.py` from `shorts_upgraded/`.
Full Android APK assembly and phone-to-phone transfer testing still must
succeed in GitHub Actions and on Android devices.
