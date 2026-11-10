"""v9.5.12 targeted UI and real file-content classification regression tests."""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "android/app/src/main/java/com/shorts/downloader"
WEB = ROOT / "android/app/src/main/assets"

class DownloadUsabilityTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.library = (SRC / 'LibraryActivity.java').read_text()
        cls.main = (SRC / 'MainActivity.java').read_text()
        cls.music = (SRC / 'MusicPlayerActivity.java').read_text()
        cls.html = (WEB / 'browser.html').read_text()
        cls.js = (WEB / 'browser.js').read_text()

    def test_download_screen_hides_all_media_tabs(self):
        self.assertIn('libraryTabs.setVisibility("downloads".equals(section) ? View.GONE : View.VISIBLE)', self.library)
        self.assertIn('openFileButton.setText("downloads".equals(section) ? "Library" : "Open file")', self.library)

    def test_download_screen_does_not_scan_other_phone_media(self):
        method = self.library.split('private void renderDownloads()',1)[1].split('private static final class DownloadCardState',1)[0]
        self.assertIn('DownloadStore.list(this)', method)
        self.assertNotIn('queryMedia(', method)
        self.assertNotIn('CheckBox wifi', method)

    def test_wifi_only_is_now_in_main_settings(self):
        self.assertIn('id="wifiOnlyDownloads"', self.html)
        self.assertIn('shorts://downloadpolicy?wifi=', self.js)
        self.assertIn('DownloadPolicy.setWifiOnly(this, enabled)', self.main)
        self.assertIn('setNativeDownloadPolicy(', self.main)

    def test_completed_items_have_visible_open_control(self):
        for required in ('"Open file  ↗"', 'open.setOnClickListener(v -> openCompletedDownload(manager, item))',
                         'row.openButton.setVisibility(state == DownloadManager.STATUS_SUCCESSFUL',
                         'Intent.FLAG_GRANT_READ_URI_PERMISSION'):
            self.assertIn(required, self.library)

    def test_refresh_is_compact_not_full_width(self):
        self.assertIn('new LinearLayout.LayoutParams(dp(97), dp(38))', self.library)
        self.assertIn('"↻  Refresh"', self.library)
        self.assertNotIn('addSecondary("Refresh downloads"', self.library)

    def test_unknown_bin_does_not_become_false_video(self):
        self.assertIn('DownloadFileType.classify(', self.library)
        self.assertIn('WEBPAGE · Not media', (SRC / 'DownloadFileType.java').read_text())
        self.assertIn('application/octet-stream', self.library)

    def test_music_secondary_actions_grouped(self):
        self.assertIn('"More ···"', self.music)
        self.assertIn('showMusicActions()', self.music)
        self.assertIn('"Saved playlists"', self.music)
        self.assertIn('"Sleep timer"', self.music)
        self.assertNotIn('collectionRow.addView', self.music)

    def test_site_and_diagnostics_dialogs_are_structured(self):
        self.assertIn('settingsInfoView("DEVICE CHECK"', self.main)
        self.assertIn('private void showSiteSettings()', self.main)
        self.assertIn('Device permissions', self.main)
        self.assertIn('Manage stored website data', self.main)
        self.assertIn('Connection warning', self.main)
        self.assertNotIn('setTitle("Site settings · " + host)', self.main)

    def test_type_specific_vector_icons(self):
        import xml.etree.ElementTree as ET
        for name in ('ic_file_video.xml', 'ic_file_audio.xml', 'ic_file_document.xml'):
            icon = ROOT / 'android/app/src/main/res/drawable' / name
            self.assertEqual(ET.parse(icon).getroot().tag, 'vector')
        for name in ('ic_file_video', 'ic_file_audio', 'ic_file_document'):
            self.assertIn('R.drawable.' + name, self.library)

    def test_completed_notification_uses_verified_media_type(self):
        opener = (SRC / 'DownloadOpenActivity.java').read_text()
        self.assertIn('DownloadFileType.classify(', opener)
        self.assertIn('new Intent(this, MusicPlayerActivity.class)', opener)
        self.assertIn('new Intent(this, VideoPlayerActivity.class)', opener)
        self.assertIn('new Intent(this, PdfViewerActivity.class)', opener)
        self.assertIn('Intent.FLAG_GRANT_READ_URI_PERMISSION', opener)

    def test_jvm_type_detection(self):
        with tempfile.TemporaryDirectory() as folder:
            subprocess.run(['javac', '-d', folder, str(SRC/'DownloadFileType.java'),
                            str(ROOT/'tests/java/DownloadFileTypeTest.java')],
                           check=True, capture_output=True, text=True)
            output = subprocess.run(['java','-cp',folder,'com.shorts.downloader.DownloadFileTypeTest'],
                                    check=True, capture_output=True, text=True).stdout
            self.assertIn('12 passed', output)

if __name__ == '__main__': unittest.main()
