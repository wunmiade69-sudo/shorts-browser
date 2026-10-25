"""Android 15 hotfix contracts for Video Studio and Private Vault biometric setup."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "android/app/src/main/java/com/shorts/downloader"

class Android15HotfixTests(unittest.TestCase):
    def test_texture_preview_does_not_set_unsupported_background(self):
        studio = (JAVA / "VideoStudioActivity.java").read_text()
        preview = (JAVA / "StudioVideoPreview.java").read_text()
        self.assertNotIn("videoView.setBackgroundColor(", studio)
        self.assertIn("playerFrame.setBackground(", studio)
        self.assertIn("setOpaque(false)", preview)
        self.assertIn("TextureView does not support background", studio)

    def test_new_fingerprint_enrollment_uses_crypto_object_and_cbc_wrapper(self):
        vault = (JAVA / "VaultActivity.java").read_text()
        biometric = (JAVA / "VaultBiometrics.java").read_text()
        start = vault.index("private void enableFingerprint()")
        end = vault.index("private void askChangePassword()", start)
        enrollment = vault[start:end]
        self.assertIn("VaultBiometrics.prepare(true, null, compatible)", enrollment)
        self.assertIn("VaultBiometrics.prompt(this, encrypt, callback)", enrollment)
        self.assertIn("store.saveBiometricCompatible(iv, encrypted, tag)", enrollment)
        self.assertNotIn("promptStrongFingerprint(this, callback)", enrollment)
        self.assertIn("builder.setAllowedAuthenticators(", biometric)
        # Keep backward compatibility for already-saved SVB3 vault wrappers.
        self.assertIn("prepareAfterStrongFingerprint(false, parts[0])", vault)
        self.assertIn("saveBiometricTimed(byte[] iv, byte[] ciphertext)",
                      (JAVA / "VaultStorage.java").read_text())

    def test_release_version_bumped(self):
        gradle = (ROOT / "android/app/build.gradle").read_text()
        self.assertIn("versionCode 68", gradle)
        self.assertIn('versionName "9.5.43"', gradle)

if __name__ == "__main__":
    unittest.main()
