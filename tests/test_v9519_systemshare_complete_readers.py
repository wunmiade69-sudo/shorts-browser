"""Regression checks for native Android sharing and single Scripture / notes library."""
import json
import unittest
from html.parser import HTMLParser
from pathlib import Path
from sys import path as syspath

ROOT=Path(__file__).resolve().parents[1]
ASSETS=ROOT/'android/app/src/main/assets'
JAVA=ROOT/'android/app/src/main/java/com/shorts/downloader'
syspath.insert(0,str(ROOT/'scripts'))
from prepare_kjv import check_book
from check_scripture_assets import validate

class UIIds(HTMLParser):
    def __init__(self):super().__init__();self.ids=set()
    def handle_starttag(self,tag,attrs):
        for key,value in attrs:
            if key=='id':self.ids.add(value)

class SimplifiedBrowserTests(unittest.TestCase):
    def test_android_native_share_default_screen(self):
        src=(JAVA/'NearbyTransferActivity.java').read_text()
        self.assertIn('showSystemHome();',src[src.index('@Override public void onCreate'):src.index('private int d(')])
        self.assertIn('Intent.ACTION_OPEN_DOCUMENT',src)
        self.assertIn('Intent.ACTION_SEND_MULTIPLE',src)
        self.assertIn('Intent.createChooser(share,"Send with")',src)
        self.assertIn('share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)',src)
        self.assertIn('new ClipData.Item(items.get(i))',src)
        self.assertIn('Settings.ACTION_BLUETOOTH_SETTINGS',src)
        self.assertIn('"system-receive".equals(mode)',src)

    def test_home_has_unique_reader_route_and_no_duplicate_settings_link(self):
        page=(ASSETS/'browser.html').read_text()
        self.assertEqual(1,page.count('href="shorts://reading"'))
        self.assertEqual(1,page.count('href="shorts://nearby"'))
        self.assertIn('KJV · Quran · Notes',page)
        self.assertNotIn('Scan to pair',page)
        self.assertNotIn('id="openNearby"',page)

    def test_single_reader_screen_and_notes_controls(self):
        ui=ASSETS/'reading/index.html'
        self.assertTrue(ui.is_file())
        html=ui.read_text()
        reader=ASSETS/'reading/reader.js'
        code=reader.read_text()
        doc=UIIds();doc.feed(html)
        for element in ('library','chapter','notes','saved','chapterChoice','readerNote','saveReaderNote',
                        'noteEditor','noteTitle','noteBody','noteSave','noteDelete','back-home'):
            if element=='back-home':self.assertIn('href="shorts://home"',html)
            else:self.assertIn(element,doc.ids)
        self.assertIn("'quran'",code)
        self.assertIn('localStorage.setItem(',code)
        self.assertIn("'../scripture/kjv/'",code)
        self.assertIn("'../quran/surahs/'",code)
        self.assertFalse((ASSETS/'bible/index.html').exists(),'Unused duplicate reader should be removed')

    def test_quran_counts_114_and_6236(self):
        validate()
        surahs=json.loads((ASSETS/'quran/index.json').read_text())
        self.assertEqual((1,114),(surahs[0]['number'],surahs[-1]['number']))
        self.assertEqual((7,6),(surahs[0]['ayahCount'],surahs[-1]['ayahCount']))
        self.assertEqual(6236,sum(x['ayahCount'] for x in surahs))
        first=json.loads((ASSETS/'quran/surahs/1.json').read_text())
        self.assertTrue(first['ayahs'][0].startswith('بِسْمِ'))
        self.assertEqual(129, json.loads((ASSETS/'quran/surahs/9.json').read_text())['number'] and surahs[8]['ayahCount'])

    def test_kjv_book_index_and_integrity_checker(self):
        specs=json.loads((ASSETS/'scripture/kjv/books.json').read_text())
        self.assertEqual(66,len(specs))
        self.assertEqual(1189,sum(x['chapters'] for x in specs))
        self.assertEqual(('Genesis','Revelation'),(specs[0]['name'],specs[-1]['name']))
        data={'book':'Example','chapters':[{'chapter':'1','verses':[{'verse':'1','text':'Original KJV sample.'}]}]}
        self.assertEqual(1,check_book(data,{'name':'Example','chapters':1}))
        data['chapters'][0]['verses'][0]['text']=''
        with self.assertRaises(ValueError):check_book(data,{'name':'Example','chapters':1})
        self.assertIn('python scripts/prepare_kjv.py',(ROOT/'.github/workflows/android.yml').read_text())
        self.assertIn('python scripts/check_scripture_assets.py --complete-kjv',(ROOT/'.github/workflows/android.yml').read_text())

    def test_private_vault_and_qr_hotfix_untouched(self):
        qr=(JAVA/'ShortsQrCaptureActivity.java').read_text()
        self.assertIn('com.google.zxing.client.android.R.layout.zxing_capture',qr)
        self.assertIn('com.google.zxing.client.android.R.id.zxing_barcode_scanner',qr)
        self.assertIn('android:name=".VaultActivity"',(ROOT/'android/app/src/main/AndroidManifest.xml').read_text())

if __name__=='__main__':unittest.main()
