"""Prevent accidentally compiling library ZXing resources against the app's non-transitive R class."""
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'android/app/src/main/java/com/shorts/downloader/ShortsQrCaptureActivity.java'
GRADLE = ROOT / 'android/app/build.gradle'

class QrResourcesHotfixTests(unittest.TestCase):
    def test_scanner_references_owning_zxing_resource_namespace(self):
        code = JAVA.read_text()
        prefix = 'com.google.zxing.client.android.R'
        self.assertIn(prefix + '.layout.zxing_capture', code)
        self.assertIn(prefix + '.id.zxing_barcode_scanner', code)
        self.assertNotRegex(code, r'(?<![.\w])R\.(?:id\.zxing_barcode_scanner|layout\.zxing_capture)')
        self.assertIn('R.drawable.ic_nav_back', code)
        self.assertIn('extends EdgeToEdgeCaptureActivity', code)
        capture_base = (JAVA.parent / 'EdgeToEdgeCaptureActivity.java').read_text()
        self.assertIn('extends CaptureActivity', capture_base)

    def test_embedded_scanner_version_is_available(self):
        gradle = GRADLE.read_text()
        self.assertIn("implementation 'com.journeyapps:zxing-android-embedded:4.3.0'", gradle)

if __name__ == '__main__':
    unittest.main()
