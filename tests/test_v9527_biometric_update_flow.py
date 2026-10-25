"""v9.5.28 regression contracts for legacy fingerprint diagnostics and one-action updates."""
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "android/app/src/main/java/com/shorts/downloader"

class FingerprintAndUpdateFlowTests(unittest.TestCase):
    def test_fingerprint_diagnostics_keep_pin_fallback_and_crypto_protection(self):
        biometric = (JAVA / "VaultBiometrics.java").read_text()
        vault = (JAVA / "VaultActivity.java").read_text()
        for expected in (
            "diagnosticSummary(Activity activity, boolean vaultFingerprintEnabled)",
            "isHardwareDetected()", "hasEnrolledFingerprints()", "isDeviceSecure()",
            "AES/CBC/NoPadding", "setUserAuthenticationRequired(true)",
            "BiometricPrompt.CryptoObject(cipher)", "AUTH_BIOMETRIC_STRONG",
        ):
            self.assertIn(expected, biometric)
        self.assertIn('"Check fingerprint compatibility"', vault)
        self.assertIn('Error type: ', vault)
        self.assertIn('fingerprintStateLabel()', vault)
        self.assertIn('VaultBiometrics.storedKeyUsable(record)', vault)
        self.assertIn('Repair fingerprint', vault)
        self.assertNotIn("store.resetVault()", vault)

    def test_update_button_checks_downloads_and_launches_android_installer(self):
        updater = (JAVA / "UpdateActivity.java").read_text()
        for expected in (
            'control("Check & update"', 'DownloadManager.Request',
            'if (!file.isEmpty()) startDownload();', 'INSTALL_PROMPTED_ID',
            'promptInstall();', 'Intent.ACTION_VIEW', 'canRequestPackageInstalls()',
            'same app ID and signing key',
        ):
            self.assertIn(expected, updater)
        self.assertIn('versionCode 66', (ROOT / 'android/app/build.gradle').read_text())
        self.assertIn('versionName "9.5.41"', (ROOT / 'android/app/build.gradle').read_text())

    def test_update_installer_activity_remains_internal(self):
        manifest = ET.parse(ROOT / 'android/app/src/main/AndroidManifest.xml').getroot()
        ns = '{http://schemas.android.com/apk/res/android}'
        app = manifest.find('application')
        activity = next(a for a in app.findall('activity') if a.get(ns + 'name') == '.UpdateActivity')
        self.assertEqual(activity.get(ns + 'exported'), 'false')

if __name__ == '__main__':
    unittest.main()
