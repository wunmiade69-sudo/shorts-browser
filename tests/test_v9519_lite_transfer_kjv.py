"""v9.5.19 low-RAM, Android navigation and KJV visual redesign safeguards."""
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path
from html.parser import HTMLParser

ROOT=Path(__file__).resolve().parents[1]
JAVA=ROOT/'android/app/src/main/java/com/shorts/downloader'
ASSET=ROOT/'android/app/src/main/assets/bible'

class LinkParser(HTMLParser):
    def __init__(self):
        super().__init__()
        self.links=[]
    def handle_starttag(self,tag,attrs):
        if tag == 'a':
            self.links.extend(v for k,v in attrs if k=='href')

class TransferKjvTests(unittest.TestCase):
    def test_low_memory_transfer_radar_fallback_and_progress_throttling(self):
        s=(JAVA/'NearbyTransferActivity.java').read_text()
        self.assertIn('memory.isLowRamDevice()',s)
        self.assertIn('memory.getMemoryClass() <= 128',s)
        self.assertIn('if (lowMemoryDevice',s)
        self.assertIn('scanArtwork()',s)
        self.assertIn('now-lastProgressMs < 220',s)

    def test_file_metadata_does_not_query_on_main_thread(self):
        s=(JAVA/'NearbyTransferActivity.java').read_text()
        scope=s[s.index('Thread prepare=new Thread('):s.index('prepare.start();')]
        self.assertIn('getContentResolver().query(',scope)
        self.assertIn('runOnUiThread(',scope)
        self.assertIn('"shorts-transfer-file-picker"',scope)

    def test_qr_camera_error_and_network_cleanup_are_guarded(self):
        s=(JAVA/'NearbyTransferActivity.java').read_text()
        self.assertIn('QR scanner launch failed',s)
        self.assertIn('QR scanner result failed',s)
        self.assertIn('shorts-transfer-socket-cleanup',s)
        self.assertIn('if(!cancelled && !active && !isFinishing())beginSending',s)

    def test_bible_home_link_and_android_back_both_exit_to_browser(self):
        ui=(JAVA/'BibleActivity.java').read_text()
        html=(ASSET/'index.html').read_text()
        self.assertIn('"home".equals(url.getHost())',ui)
        self.assertIn('BibleActivity.this::finish',ui)
        self.assertIn('@Override public void onBackPressed()',ui)
        self.assertIn('href="shorts://home"',html)
        self.assertIn('aria-label="Back to Shorts Browser Home"',html)

    def test_offline_kjv_no_external_bible_link_or_online_dependencies(self):
        html=(ASSET/'index.html').read_text()
        js=(ASSET/'reader.js').read_text()
        links=LinkParser();links.feed(html)
        self.assertEqual(['shorts://home','shorts://home'],links.links)
        self.assertNotIn('public-domain',html.lower())
        self.assertNotIn('https://',html)
        self.assertIn('King James Version',html)
        self.assertIn('fontMinus',html)
        self.assertIn('fontPlus',html)
        self.assertIn('fontSize',js)

    @unittest.skipUnless(shutil.which('javac') and shutil.which('java'),'JDK not installed on this device')
    def test_live_tcp_encrypted_transfer_loopback(self):
        with tempfile.TemporaryDirectory() as folder:
            sources=[JAVA/'TransferWire.java',JAVA/'TransferSession.java',
                     ROOT/'tests/java/com/shorts/downloader/TransferLoopbackTest.java']
            subprocess.run(['javac','-encoding','UTF-8','-d',folder,*map(str,sources)],
                           check=True,stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=30)
            subprocess.run(['java','-cp',folder,'com.shorts.downloader.TransferLoopbackTest'],
                           check=True,stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=25)
