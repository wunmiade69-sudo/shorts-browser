"""Direct-file download reliability contracts. Android download completion requires device tests."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'android/app/src/main/java/com/shorts/downloader'

class Version951DownloadReliability(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.main = (JAVA / 'MainActivity.java').read_text()
        cls.scanner = (JAVA / 'PageMediaScanner.java').read_text()
        cls.library = (JAVA / 'LibraryActivity.java').read_text()

    def test_scanner_handles_explicit_download_buttons_without_extension(self):
        for tag in ('isDownloadAction(el)', 'el.hasAttribute(\\"download\\")',
                    'kind=\\"download\\"', 'doc.querySelectorAll(', 'filename:String(fileName||'):
            self.assertIn(tag, self.scanner)

    def test_metadata_media_tags_and_embedded_same_origin_frames(self):
        for text in ('meta[property],meta[name]', 'og:video', 'og:audio',
                     'el.contentDocument', 'scan(el.contentDocument)', 'doc.baseURI'):
            self.assertIn(text, self.scanner)

    def test_only_public_http_links_and_no_playlist_extraction(self):
        self.assertIn('!/^https?:$/.test(u.protocol)', self.scanner)
        self.assertIn('m3u8|mpd', self.scanner)
        self.assertIn('isStreamingPlaylist(uri)', self.main)
        self.assertNotIn('yt-dlp', self.scanner + self.main)
        self.assertNotIn('shouldInterceptRequest', self.scanner)

    def test_scan_preserves_filename_mime_hints(self):
        self.assertIn('final String filenameHint;', self.scanner)
        self.assertIn('final String mime;', self.scanner)
        self.assertIn('file.filenameHint.isEmpty()', self.main)
        self.assertIn('file.mime, pageUrl', self.main)
        self.assertIn('URLUtil.guessFileName(url, contentDisposition, mimeType)', self.main)

    def test_paste_direct_file_link_is_discoverable(self):
        self.assertIn('case 11: showDirectDownloadPrompt(); break;', self.main)
        self.assertIn('setTitle("Download from link")', self.main)
        self.assertIn('setPositiveButton("Paste file link"', self.main)
        self.assertIn('Uri uri = safeUri(link);', self.main)

    def test_reports_actual_enqueue_not_selected_count(self):
        self.assertIn('private boolean enqueueBrowserDownload(', self.main)
        self.assertIn('if (enqueueBrowserDownload(file.url', self.main)
        self.assertIn('file.mime, pageUrl)) queued++;', self.main)
        self.assertIn('return true;', self.main)
        self.assertIn('return false;', self.main)
        self.assertIn('if (queued > 0) openLibrary("downloads")', self.main)

    def test_real_transfer_remains_with_android_manager(self):
        self.assertIn('manager.enqueue(request)', self.main)
        self.assertIn('DownloadStore.add(this, id, name, url, userAgent, mimeType, referer)', self.main)
        self.assertIn('CookieManager.getInstance().getCookie(url)', self.main)
        self.assertIn('!isTrustedAppPage(referer)', self.main)
        self.assertIn('showDownloadActions(manager, item, model.state, model.detail)', self.library)
        self.assertIn('downloadFailureReason(reason)', self.library)

    def test_patch_version(self):
        build = (ROOT/'android/app/build.gradle').read_text()
        html = (ROOT/'android/app/src/main/assets/browser.html').read_text()
        self.assertIn('versionName "9.5.32"', build)
        self.assertIn('versionCode 57', build)
        self.assertIn('Version 9.5.32', html)

if __name__ == '__main__':
    unittest.main()
