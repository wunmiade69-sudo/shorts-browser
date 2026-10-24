"""Eight-digit device-bound vault PIN, biometric strong compatibility and import UX."""
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
JAVA=ROOT/'android/app/src/main/java/com/shorts/downloader'

class VaultPinUpgrade(unittest.TestCase):
    def test_pin_cryptography_with_java(self):
        with tempfile.TemporaryDirectory() as tmp:
            cmd=['javac','-d',tmp,str(JAVA/'VaultCrypto.java'),str(JAVA/'VaultPinCrypto.java'),str(ROOT/'tests/java/VaultPinCryptoTest.java')]
            run=subprocess.run(cmd,capture_output=True,text=True,timeout=25)
            self.assertEqual(run.returncode,0,run.stderr)
            output=subprocess.run(['java','-cp',tmp,'com.shorts.downloader.VaultPinCryptoTest'],capture_output=True,text=True,timeout=40)
            self.assertEqual(output.returncode,0,output.stderr)
            self.assertIn('PIN cryptography checks passed',output.stdout)

    def test_pin_double_wrapped_keystore_and_throttle(self):
        pin=(JAVA/'VaultPin.java').read_text()
        crypto=(JAVA/'VaultPinCrypto.java').read_text()
        for fragment in ('getNoBackupFilesDir()', 'AndroidKeyStore','AES/GCM/NoPadding',
                         'VaultPinCrypto.wrap', 'VaultPinCrypto.unwrap','retryAfterMillis',
                         'recordFailure','SharedPreferences', '30_000L'):
            self.assertIn(fragment,pin)
        for fragment in ('pin.length != 8','PBKDF2WithHmacSHA1','320_000','VaultCrypto.encrypt','VaultCrypto.decrypt'):
            self.assertIn(fragment,crypto)
        self.assertNotIn('getExternalFilesDir(',pin)

    def test_pin_cooldown_is_monotonic_and_fingerprint_state_checks_keystore(self):
        pin=(JAVA/'VaultPin.java').read_text()
        biometric=(JAVA/'VaultBiometrics.java').read_text()
        vault=(JAVA/'VaultActivity.java').read_text()
        self.assertIn('SystemClock.elapsedRealtime()', pin)
        self.assertIn('Settings.Global.BOOT_COUNT', pin)
        self.assertIn('retry_after_elapsed', pin)
        self.assertIn('retry_boot_count', pin)
        self.assertIn('Math.min(5, steps)', pin)
        self.assertNotIn('pref.getLong("retry_after",', pin)
        self.assertIn('storedKeyUsable(byte[][] record)', biometric)
        self.assertIn('ciphertext.length != 48', (JAVA/'VaultStorage.java').read_text())
        self.assertIn('VaultBiometrics.storedKeyUsable(record)', vault)
        self.assertIn('Needs setup', vault)

    def test_private_local_import_and_ux(self):
        activity=(JAVA/'VaultActivity.java').read_text()
        for fragment in ('Add photos','Add videos','Add music or files',
                         'Intent.ACTION_OPEN_DOCUMENT','Intent.EXTRA_ALLOW_MULTIPLE',
                         'askSetPin','askPin','Use recovery password','formPanel',
                         'styledNotice','FLAG_SECURE','askChangePassword'):
            self.assertIn(fragment,activity)
        self.assertNotIn('MediaPreviewCache',activity)
        storage=(JAVA/'VaultStorage.java').read_text()
        self.assertIn('importFile(Context context, Uri source, byte[] key)',storage)
        self.assertIn('getNoBackupFilesDir()',storage)

    def test_hardware_strong_and_no_insecure_fallback(self):
        biometric=(JAVA/'VaultBiometrics.java').read_text()
        for fragment in ('BIOMETRIC_STRONG','canAuthenticate','CryptoObject','AndroidKeyStore',
                         'setUserAuthenticationRequired(true)','setInvalidatedByBiometricEnrollment(true)'):
            self.assertIn(fragment,biometric)
        self.assertNotIn('getFingerprint(',biometric)
        self.assertNotIn('DeviceCredential',biometric)

if __name__=='__main__':unittest.main()
