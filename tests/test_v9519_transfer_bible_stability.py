"""Regression guards for v9.5.19 transfer stability and the offline Bible reading room.
Full Gradle APK build and paired Android phone testing remain separately required.
"""
from pathlib import Path
import re
import unittest
import xml.etree.ElementTree as ET
from html.parser import HTMLParser

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT/'android/app/src/main'
JAVA = SRC/'java/com/shorts/downloader'
BIBLE = SRC/'assets/reading'

class IDParser(HTMLParser):
    def __init__(self):
        super().__init__()
        self.ids = set()
    def handle_starttag(self, tag, attrs):
        self.ids.update(v for k,v in attrs if k == 'id' and v)

class TransferAndBibleTests(unittest.TestCase):
    def test_shutdown_keeps_wire_goodbye_off_caller_thread(self):
        code = (JAVA/'TransferSession.java').read_text()
        closing = code.split('@Override public void close() {',1)[1]
        self.assertIn('Thread goodbye = new Thread(', closing)
        self.assertIn('channel.sendText("DISCONNECT2")',closing)
        self.assertIn('goodbye.start();',closing)
        self.assertIn('goodbye.join(500)',closing)
        self.assertIn('socket.close()',closing)
        self.assertLess(closing.index('goodbye.start();'),closing.index('listener.disconnected();'))

    def test_receiver_background_does_not_return_unannounced_home(self):
        transfer = (JAVA/'NearbyTransferActivity.java').read_text()
        on_stop = transfer.split('@Override protected void onStop()',1)[1].split('@Override protected void onDestroy()',1)[0]
        self.assertIn('showDisconnected()',on_stop)
        self.assertNotIn('showHome()',on_stop)
        self.assertIn('Waiting for receiver approval',transfer)

    def test_radar_animation_is_released_on_rebuild(self):
        transfer=(JAVA/'NearbyTransferActivity.java').read_text()
        self.assertIn('if (radar != null) { radar.stop(); radar = null; }',transfer)
        self.assertIn('motion.removeAllUpdateListeners()',transfer)
        self.assertEqual(1,transfer.count('void stop() {'))
        self.assertEqual(1,transfer.count('@Override protected void onDetachedFromWindow()'))

    def test_bible_route_and_manifest(self):
        xml = ET.parse(SRC/'AndroidManifest.xml').getroot()
        ns='{http://schemas.android.com/apk/res/android}'
        bible = [a for a in xml.find('application').findall('activity') if a.get(ns+'name')=='.BibleActivity']
        self.assertEqual(1,len(bible))
        self.assertEqual('false',bible[0].get(ns+'exported'))
        self.assertIn('"bible".equals(action)',(JAVA/'MainActivity.java').read_text())
        self.assertIn('href="shorts://reading"',(SRC/'assets/browser.html').read_text())

    def test_bible_webview_uses_offline_assets_and_no_bridge(self):
        code=(JAVA/'BibleActivity.java').read_text()
        for bit in ('WebViewAssetLoader','WebViewAssetLoader.AssetsPathHandler',
                    'setAllowFileAccess(false)','setAllowContentAccess(false)',
                    'setDomStorageEnabled(true)', 'shouldOverrideUrlLoading'):
            self.assertIn(bit,code)
        self.assertNotIn('addJavascriptInterface(',code)
        self.assertNotIn('setAllowUniversalAccessFromFileURLs(true)',code)

    def test_reading_room_controls_exist_and_are_bound(self):
        html=(BIBLE/'index.html').read_text()
        js=(BIBLE/'reader.js').read_text()
        parser=IDParser();parser.feed(html)
        referenced=set(re.findall(r"\$\(['\"]([A-Za-z][\w-]*)['\"]\)",js))
        self.assertFalse(referenced-parser.ids,'Unmatched Bible element IDs')
        for feature in ('bookmark','search','readerNote','saveReaderNote','items','chapterBack','noteSave'):
            self.assertIn(feature,parser.ids)
        self.assertIn('localStorage.setItem',js)
        self.assertIn('66-book',html.lower())
        self.assertIn('King James Version',html)
        self.assertIn('Quran',html)
        self.assertIn('Notepad',html)

    def test_previous_private_vault_code_remains_unmodified(self):
        self.assertNotIn('VaultStorage.',(JAVA/'BibleActivity.java').read_text())
        self.assertNotIn('VaultStorage.',(JAVA/'NearbyTransferActivity.java').read_text())
        self.assertIn('com.google.zxing.client.android.R.layout.zxing_capture',
                      (JAVA/'ShortsQrCaptureActivity.java').read_text())

if __name__=='__main__': unittest.main()
