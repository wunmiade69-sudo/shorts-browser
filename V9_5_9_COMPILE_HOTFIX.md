# Shorts Browser v9.5.9 Android compilation hotfix

## Failure
GitHub Actions `:app:compileDebugJavaWithJavac` failed in
`VaultActivity.java`, method `askRestorePassword(Uri)`, when nested
`AlertDialog` callbacks reused outer lambda parameters `(d,w)`.

## Correction
Rename the nested `Set PIN` callback arguments to `(dialog,which)`.
This is a compile-only fix; it does not change vault cryptography,
passwords, PIN settings, fingerprints, backup, or restore semantics.

## Validation
`python -m unittest discover -s tests -q`
`python scripts/check_browser_only.py`

The complete Android APK compilation, fingerprint unlock, and backup
recovery still need GitHub Actions and real-device verification.
Do not uninstall the current app if it contains vault files unless
an encrypted backup has been verified and you know your recovery password.
