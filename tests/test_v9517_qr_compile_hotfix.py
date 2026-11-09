"""Guard the ZXing QR scanner integration imports against GitHub Javac failures."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ACTIVITY = ROOT / 'android/app/src/main/java/com/shorts/downloader/NearbyTransferActivity.java'
GRADLE = ROOT / 'android/app/build.gradle'


class QrScannerCompileHotfixTests(unittest.TestCase):
    def test_intent_scanner_classes_have_correct_package(self):
        source = ACTIVITY.read_text(encoding='utf-8')
        self.assertIn('import com.google.zxing.integration.android.IntentIntegrator;', source)
        self.assertIn('import com.google.zxing.integration.android.IntentResult;', source)
        self.assertNotIn('import com.journeyapps.barcodescanner.IntentIntegrator;', source)
        self.assertNotIn('import com.journeyapps.barcodescanner.IntentResult;', source)

    def test_zxing_430_qr_filter_uses_supported_constant(self):
        source = ACTIVITY.read_text(encoding="utf-8")
        self.assertIn("setDesiredBarcodeFormats(IntentIntegrator.QR_CODE)", source)
        self.assertNotIn("IntentIntegrator.QR_CODE_TYPES", source)

    def test_scanner_dependency_and_entrypoints_are_present(self):
        gradle = GRADLE.read_text(encoding='utf-8')
        source = ACTIVITY.read_text(encoding='utf-8')
        self.assertIn("implementation 'com.journeyapps:zxing-android-embedded:4.3.0'", gradle)
        self.assertIn('IntentIntegrator.parseActivityResult(', source)
        self.assertIn('new IntentIntegrator(this)', source)


if __name__ == '__main__':
    unittest.main()
