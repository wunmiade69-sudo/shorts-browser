# Shorts Browser 9.5.10 — Fingerprint enrollment diagnostics hotfix

This update addresses a v9.5.9 report: **Fingerprint needs attention** when enrolling fingerprint access to the encrypted Private Vault.

Changes:
- If a previous **incomplete** biometric enrollment left an unused Android Keystore alias, a new enrollment deletes **only that orphan fingerprint alias** while the PIN/password-unlocked vault master key stays unchanged.
- Fingerprint failures identify which stage failed and show the exception category without revealing the vault PIN, recovery password, filenames or cryptographic key.
- Android fingerprint prompt error codes appear in the user-facing message when the platform returns them.
- Strong biometric authentication with Android Keystore CryptoObject remains mandatory. Phones unable to authorize it must use the vault PIN.
- Source versionCode increases to 35 so a properly signed new APK is eligible to upgrade existing v9.5.9 installations.

**Do not uninstall the installed app just to try this update.** Uninstall can delete on-device vault data. Verify an encrypted backup and recovery password first. The installed APK and update APK must use the same signing certificate. Replacing the signing key may require migration, but backups should be tested with disposable files before use.

**Device validation required:** source tests cannot prove that this particular phone's fingerprint hardware/Keystore supports strong biometric cryptography. Install a successfully compiled APK over the existing app, unlock the vault with PIN, open Vault security, and retry Enable fingerprint. If a detailed error remains, report the exact phase and error type/code (not secrets). Never send your PIN, vault password, or backup.

The app has no cloud fingerprint enrollment and does not read or store biometric templates.
