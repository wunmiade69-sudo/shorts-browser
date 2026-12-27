"""v9.5.23 release guards for active Android share routing and notes backup."""
import unittest
from pathlib import Path
import xml.etree.ElementTree as ET
from html.parser import HTMLParser

ROOT=Path(__file__).resolve().parents[1]
JAVA=ROOT/'android/app/src/main/java/com/shorts/downloader'
ASSETS=ROOT/'android/app/src/main/assets'

class Ids(HTMLParser):
    def __init__(self): super().__init__(); self.seen=set()
    def handle_starttag(self,tag,attrs):
        for key,value in attrs:
            if key=='id': self.seen.add(value)

class ReleaseShareGuideTests(unittest.TestCase):
    def test_active_share_is_android_owned_and_legacy_disabled(self):
        main=(JAVA/'MainActivity.java').read_text()
        share=(JAVA/'SystemShareActivity.java').read_text()
        manifest=ET.parse(ROOT/'android/app/src/main/AndroidManifest.xml').getroot()
        ns='{http://schemas.android.com/apk/res/android}'
        names={node.get(ns+'name'):node for node in manifest.find('application').findall('activity')}
        self.assertIn('new Intent(this, SystemShareActivity.class)',main)
        self.assertNotIn('new Intent(this, NearbyTransferActivity.class)',main)
        self.assertIn('.SystemShareActivity',names)
        self.assertEqual('false',names['.SystemShareActivity'].get(ns+'exported'))
        self.assertNotIn('.NearbyTransferActivity',names)
        self.assertIn('Intent.ACTION_OPEN_DOCUMENT',share)
        self.assertIn('ServerSocket',share)
        self.assertIn('Socket',share)
        self.assertIn('DataInputStream',share)
        self.assertIn('DataOutputStream',share)
        self.assertIn('Intent.createChooser(send',share)
        self.assertIn('Intent.ACTION_SEND_MULTIPLE',share)
        self.assertIn('FLAG_GRANT_READ_URI_PERMISSION',share)
        self.assertIn('Downloads/Shorts Browser',share)
        self.assertIn('awaitUserApproval',share)
        self.assertIn('copyExactly',share)
        self.assertIn('MAX_FILES = 30',share)
        self.assertNotIn('QRCodeWriter(',share)
        self.assertNotIn('WifiNetworkSpecifier(',share)

    def test_receive_fallback_and_back_navigation(self):
        share=(JAVA/'SystemShareActivity.java').read_text()
        for keyword in ('Settings.ACTION_WIFI_SETTINGS','Open Downloads','finish();','setContentDescription("Back to browser")',
                        'chosen.size() > MAX_FILES','"content".equals(uri.getScheme())','Start receiving','Stop receiving'):
            self.assertIn(keyword,share)

    def test_notes_export_import_require_user_picker(self):
        activity=(JAVA/'BibleActivity.java').read_text()
        for required in ('Intent.ACTION_CREATE_DOCUMENT','Intent.ACTION_OPEN_DOCUMENT',
                         'MAX_BACKUP_BYTES','openOutputStream','openInputStream',
                         'new AlertDialog.Builder(this).setTitle("Export reading notes")',
                         'new AlertDialog.Builder(this).setTitle("Restore reading notes")',
                         'JSONObject.quote(contents)'):
            self.assertIn(required,activity)
        self.assertNotIn('addJavascriptInterface(',activity)
        self.assertNotIn('MANAGE_EXTERNAL_STORAGE',activity)

    def test_notes_merge_not_overwrite_and_encrypted_vault_unchanged(self):
        reader=(ASSETS/'reading/reader.js').read_text()
        ui=(ASSETS/'reading/index.html').read_text()
        ids=Ids();ids.feed(ui)
        self.assertTrue({'exportBackup','importBackup','noteEditor','noteSave'}<=ids.seen)
        self.assertIn('const previous=changes.map(',reader)
        self.assertIn('if(note.updated>notes[i].updated)',reader)
        self.assertIn("'shorts://backup/import'",reader)
        self.assertIn("'shorts://backup/export'",reader)
        self.assertIn('Backups are not encrypted',ui)
        self.assertNotIn('VaultStorage.',reader)

    def test_guide_covers_every_new_feature(self):
        code=(ASSETS/'browser.js').read_text()
        expected=['Send and receive','Read the KJV Bible','Read the Quran',
                  'Keep church and study notes','Protect your private files']
        for title in expected: self.assertIn("title: '"+title+"'",code)
        self.assertEqual(12,code.count("{title: '"))  # 11 help topics and one welcome-only page
        self.assertIn('shorts-browser-guide-done-v2',code)
        self.assertIn('Version 9.5.57',(ASSETS/'browser.html').read_text())

    def test_version_increment_and_content_gate_preserved(self):
        gradle=(ROOT/'android/app/build.gradle').read_text()
        ci=(ROOT/'.github/workflows/android.yml').read_text()
        self.assertIn('versionCode 82',gradle)
        self.assertIn('versionName "9.5.57"',gradle)
        self.assertIn('python scripts/prepare_kjv.py',ci)
        self.assertIn('python scripts/check_scripture_assets.py --complete-kjv',ci)
        self.assertIn('SHORTS_RELEASE_CERT_SHA256',ci)
        self.assertIn('gradle -p android assembleDebug',ci)

if __name__=='__main__':unittest.main()
