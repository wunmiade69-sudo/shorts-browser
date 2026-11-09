"""Behavioral contract for the v9.5.19 scanner, media and refresh refinements."""
from pathlib import Path
import re
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'android/app/src/main/java/com/shorts/downloader'
MANIFEST = ROOT / 'android/app/src/main/AndroidManifest.xml'

class ScannerMediaRefreshTests(unittest.TestCase):
    def test_portrait_scanner_and_visible_back_button(self):
        code = (JAVA / 'ShortsQrCaptureActivity.java').read_text()
        transfer = (JAVA / 'NearbyTransferActivity.java').read_text()
        root = ET.parse(MANIFEST).getroot()
        xmlns = '{http://schemas.android.com/apk/res/android}'
        qr = next(e for e in root.find('application').findall('activity')
                  if e.get(xmlns+'name') == '.ShortsQrCaptureActivity')
        self.assertEqual('portrait', qr.get(xmlns+'screenOrientation'))
        self.assertEqual('false', qr.get(xmlns+'exported'))
        self.assertIn('extends EdgeToEdgeCaptureActivity',code)
        capture_base = (JAVA / 'EdgeToEdgeCaptureActivity.java').read_text()
        self.assertIn('extends CaptureActivity', capture_base)
        self.assertIn('com.google.zxing.client.android.R.layout.zxing_capture', code)
        self.assertIn('com.google.zxing.client.android.R.id.zxing_barcode_scanner', code)
        self.assertIn('Back to Nearby Transfer',code)
        self.assertIn('finish();',code)
        self.assertIn('setCaptureActivity(ShortsQrCaptureActivity.class)',transfer)
        self.assertIn('.setOrientationLocked(true)',transfer)
        self.assertNotIn('.setOrientationLocked(false)',transfer)
    def test_selection_controls_only_when_requested(self):
        lib = (JAVA / 'LibraryActivity.java').read_text()
        block = lib.split('private void addMediaDateHeading(',1)[1].split('private void addMediaRow(',1)[0]
        self.assertIn('if (selectingMedia) {', block)
        self.assertIn('heading.addView(select,',block)
        self.assertIn('else selectedMedia.add',block)
        self.assertNotIn('heading.addView(select, new LinearLayout.LayoutParams(dp(43)',block)
    def test_swipe_down_network_refresh_only_for_real_pages(self):
        code=(JAVA/'MainActivity.java').read_text()
        self.assertIn('installWebPullToRefresh(view)',code)
        self.assertIn('case MotionEvent.ACTION_DOWN:',code)
        self.assertIn('case MotionEvent.ACTION_UP:',code)
        self.assertIn('page.getScrollY() <= dp(3)',code)
        self.assertIn('isHttpPage(target) && !isTrustedAppPage(target.toString())',code)
        self.assertIn('dy > dp(105)',code)
        self.assertIn('page.reload()',code)
        self.assertIn('pageLoadingIndicator.setVisibility(View.VISIBLE)',code)
        self.assertIn('Reconnect, then pull down to retry.', code)

if __name__ == '__main__': unittest.main()
