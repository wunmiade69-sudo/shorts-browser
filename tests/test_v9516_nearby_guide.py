"""v9.5.16 Nearby/Quick Share handoff and locally bundled animated guide."""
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
        self.assertIn('versionCode 41',gradle)
        self.assertIn('versionName "9.5.16"',gradle)
        self.assertIn('Version 9.5.16', HTML)
    def test_transfer_activity_registered_not_exported(self):
        root=ET.fromstring((SRC/'AndroidManifest.xml').read_text())
        ns='{http://schemas.android.com/apk/res/android}'
        matches=[item for item in root.find('application').findall('activity')
                 if item.attrib.get(ns+'name')=='.NearbyTransferActivity']
        self.assertEqual(1,len(matches))
        self.assertEqual('false',matches[0].attrib[ns+'exported'])
    def test_sends_only_user_selected_documents(self):
        self.assertIn('Intent.ACTION_OPEN_DOCUMENT', TRANSFER)
        self.assertIn('Intent.CATEGORY_OPENABLE', TRANSFER)
        self.assertIn('Intent.EXTRA_ALLOW_MULTIPLE, true', TRANSFER)
        self.assertIn('Intent.ACTION_SEND_MULTIPLE', TRANSFER)
        self.assertIn('Intent.ACTION_SEND', TRANSFER)
        self.assertIn('Intent.EXTRA_STREAM', TRANSFER)
        self.assertIn('Intent.FLAG_GRANT_READ_URI_PERMISSION', TRANSFER)
        self.assertIn('Intent.createChooser', TRANSFER)
        self.assertIn('new ClipData.Item(files.get(i))', TRANSFER)
        self.assertIn('if (files.size() > 100)', TRANSFER)
        self.assertNotIn('new java.net.ServerSocket(', TRANSFER)
        self.assertNotIn('MANAGE_EXTERNAL_STORAGE', TRANSFER)
        self.assertNotIn('VaultStorage.', TRANSFER)
    def test_receive_explains_os_owned_flow(self):
        self.assertIn('Quick Settings',TRANSFER)
        self.assertIn('Check the sender/device details',TRANSFER)
        self.assertIn('Android controls pairing and transfer progress',TRANSFER)
    def test_home_settings_browser_menu_routes(self):
        self.assertIn('href="shorts://nearby"',HTML)
        self.assertIn('id="openNearby"',HTML)
        self.assertIn('"nearby".equals(action)',MAIN)
        self.assertIn('new Intent(this, NearbyTransferActivity.class)',MAIN)
        self.assertIn('"Nearby Transfer"',MAIN)
        self.assertIn("location.href = 'shorts://nearby'",JS)
    def test_six_latest_steps_in_guide(self):
        titles=re.findall(r"\{title: '([^']+)', description: .*?icon: '#icon-",JS)
        self.assertEqual(['Browse and search','Download with control','Manage your library',
                          'Eight offline games','Share to another phone','Keep personal files private'],titles)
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
        self.assertNotIn('NEARBY_WIFI_DEVICES',manifest)
        self.assertNotIn('ACCESS_FINE_LOCATION',manifest)
    def test_sponsored_games_not_misrepresented(self):
        self.assertNotIn('Sponsored games are available',HTML)
        self.assertNotIn('Automatic receiving enabled',HTML)

if __name__=='__main__': unittest.main()
