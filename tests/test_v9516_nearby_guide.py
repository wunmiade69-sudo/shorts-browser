"""v9.5.17 Nearby/Quick Share handoff and locally bundled animated guide."""
import re
import unittest
from pathlib import Path
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT/'android/app/src/main'
APP = SRC/'java/com/shorts/downloader'
HTML = (SRC/'assets/browser.html').read_text()
JS = (SRC/'assets/browser.js').read_text()
CSS = (SRC/'assets/browser.css').read_text()
MAIN = (APP/'MainActivity.java').read_text()
TRANSFER = (APP/'NearbyTransferActivity.java').read_text()

class NearbyGuideTests(unittest.TestCase):
    def test_release_number(self):
        gradle=(ROOT/'android/app/build.gradle').read_text()
        self.assertIn('versionCode 82',gradle)
        self.assertIn('versionName "9.5.57"',gradle)
        self.assertIn('Version 9.5.57', HTML)
    def test_transfer_activity_registered_not_exported(self):
        root=ET.fromstring((SRC/'AndroidManifest.xml').read_text())
        ns='{http://schemas.android.com/apk/res/android}'
        matches=[item for item in root.find('application').findall('activity')
                 if item.attrib.get(ns+'name')=='.SystemShareActivity']
        self.assertEqual(1,len(matches))
        self.assertEqual('false',matches[0].attrib[ns+'exported'])
    def test_only_user_selected_files_and_no_vault_export(self):
        self.assertIn('Intent.ACTION_OPEN_DOCUMENT',TRANSFER)
        self.assertIn('Intent.CATEGORY_OPENABLE',TRANSFER)
        self.assertIn('Intent.EXTRA_ALLOW_MULTIPLE,true',TRANSFER)
        self.assertIn('getContentResolver().openInputStream(sendingNow.get(index).uri)',TRANSFER)
        self.assertIn('new AlertDialog.Builder(this).setTitle("Accept incoming files?")',TRANSFER)
        self.assertNotIn('VaultStorage.',TRANSFER)
        self.assertNotIn('MANAGE_EXTERNAL_STORAGE',TRANSFER)
    def test_local_wifi_and_qr_flow(self):
        self.assertIn('new ServerSocket(0)',TRANSFER)
        self.assertIn('startLocalOnlyHotspot(',TRANSFER)
        self.assertIn('WifiNetworkSpecifier.Builder()',TRANSFER)
        self.assertIn('QRCodeWriter()',TRANSFER)
        self.assertIn('IntentIntegrator(this)',TRANSFER)
        self.assertIn('TransferSession established=new TransferSession(',TRANSFER)
        self.assertIn('TransferWire.verifyHash(', (APP/'TransferSession.java').read_text())
        self.assertIn('transfer',TRANSFER.lower())
    def test_home_settings_browser_menu_routes(self):
        self.assertIn('href="shorts://nearby"',HTML)
        self.assertIn('href="shorts://nearby"',HTML)
        self.assertIn('"nearby".equals(action)',MAIN)
        self.assertIn('new Intent(this, SystemShareActivity.class)',MAIN)
        self.assertIn('"File sharing"',MAIN)
        self.assertIn('Send files directly over local Wi-Fi',JS)
    def test_eight_latest_steps_in_guide(self):
        titles=re.findall(r"\{title: '([^']+)', description: .*?icon: '#icon-",JS)
        self.assertEqual(['Browse and search','Download files','Organize your library',
            'Send and receive','Read the KJV Bible','Read the Quran',
            'Keep church and study notes','Protect your private files',
            'Edit photos and videos','Draw an animation','Make text easier to read','Make it yours'],titles)
        self.assertIn('shorts-browser-guide-done-v2',JS)
        self.assertIn("$('#guideProgress')",JS)
        self.assertIn('id="guideStep"',HTML)
        self.assertIn('guideTouchStart',JS)
    def test_guide_access_and_reduced_motion(self):
        self.assertIn('id="openFullGuide"',HTML)
        self.assertIn("$('#openFullGuide').addEventListener('click', openGuide)",JS)
        self.assertIn('prefers-reduced-motion:no-preference',CSS)
        self.assertIn('prefers-reduced-motion:reduce',CSS)
        self.assertIn('guide-icon-in',CSS)
        self.assertIn('max-height:min(780px,calc(100dvh - 38px))',CSS)
    def test_no_new_media_permissions_needed(self):
        manifest=(SRC/'AndroidManifest.xml').read_text()
        self.assertNotIn('MANAGE_EXTERNAL_STORAGE',manifest)
        self.assertIn('NEARBY_WIFI_DEVICES',manifest)
        self.assertIn('ACCESS_FINE_LOCATION',manifest)
        self.assertIn('CAMERA',manifest)
    def test_sponsored_games_not_misrepresented(self):
        self.assertNotIn('Sponsored games are available',HTML)
        self.assertNotIn('Automatic receiving enabled',HTML)

if __name__=='__main__': unittest.main()
