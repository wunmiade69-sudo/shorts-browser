"""Fingerprint compatibility regression contracts: no master key reset, no silent failure."""
import unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
JAVA=ROOT/'android/app/src/main/java/com/shorts/downloader'

class BiometricFixChecks(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.activity=(JAVA/'VaultActivity.java').read_text()
        cls.biometrics=(JAVA/'VaultBiometrics.java').read_text()
        cls.storage=(JAVA/'VaultStorage.java').read_text()

    def test_only_orphan_biometric_key_is_reset(self):
        self.assertIn('if (!store.hasBiometricKey()) VaultBiometrics.deleteKey();', self.activity)
        self.assertIn('store.hasBiometricKey()', self.activity)

    def test_failure_is_actionable_and_key_safe(self):
        # Failures retry once, then reach showBiometricFailure with the step name.
        self.assertIn('handleEnrollFailure("Creating fingerprint key", e, retried)', self.activity)
        self.assertIn('showBiometricFailure(step, cause)', self.activity)
        self.assertIn('failureExplanation("Decrypting vault key", e)', self.activity)
        self.assertIn('Your PIN and private files are still safe', self.biometrics)
        self.assertNotIn('store.resetVault()', self.activity)

    def test_crypto_authentication_still_required(self):
        self.assertIn('.setUserAuthenticationRequired(true)', self.biometrics)
        self.assertIn('KeyProperties.AUTH_BIOMETRIC_STRONG', self.biometrics)
        self.assertIn('BiometricPrompt.CryptoObject(cipher)', self.biometrics)
        self.assertIn('authenticatedCipher.doFinal(sessionKey)', self.activity)
        self.assertIn('VaultBiometrics.prompt(this, encrypt, callback)', self.activity)
        self.assertIn('store.saveBiometricCompatible(iv, encrypted, tag)', self.activity)

    def test_password_and_pin_remain_available(self):
        self.assertIn('askSetPin', self.activity)
        self.assertIn('pinUnlock', self.activity)
        self.assertIn('Change recovery password', self.activity)

if __name__ == '__main__': unittest.main()
