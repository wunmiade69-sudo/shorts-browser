"""Source contract checks for media UI and downloadable-file handling.

These checks do not replace a full Android build or device tests.
"""
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'android/app/src/main/java/com/shorts/downloader'

def source(name):
    return (JAVA / name).read_text(encoding='utf-8')

class MediaWorkflowTests(unittest.TestCase):
    def test_gradle_androidx_is_enabled(self):
        config = (ROOT / 'android/gradle.properties').read_text()
        self.assertRegex(config, r'(?m)^android\.useAndroidX=true\s*$')
        self.assertEqual(1, len(re.findall(r'(?m)^android\.useAndroidX=', config)))

    def test_page_media_scan_explicit_and_direct_only(self):
        scanner = source('PageMediaScanner.java')
        main = source('MainActivity.java')
        self.assertIn('document.querySelectorAll', scanner)
        self.assertIn("a[href],video[src],audio[src],source[src]", scanner)
        self.assertIn('MAX_RESULTS = 40', scanner)
        self.assertIn('showPageDownloads()', main)
        self.assertIn('evaluateJavascript(PageMediaScanner.JS', main)
        self.assertIn('enqueueBrowserDownload(', main)
        self.assertIn('setDownloadListener(', main)
        self.assertNotIn('m3u8', scanner)
        self.assertNotIn('yt-dlp', scanner)

    def test_download_manager_items_are_tracked_and_rendered(self):
        main, library, stored = source('MainActivity.java'), source('LibraryActivity.java'), source('DownloadStore.java')
        self.assertIn('DownloadStore.add(this, id, name)', main)
        self.assertIn('DownloadStore.list(this)', library)
        self.assertIn('manager.query(query)', library)
        self.assertIn('getUriForDownloadedFile', library)
        self.assertIn('getMimeTypeForDownloadedFile', library)
        self.assertIn('STATUS_RUNNING', library)
        self.assertIn('Refresh downloads', library)
        self.assertIn('private static final int LIMIT = 80', stored)
        self.assertNotIn('MANAGE_EXTERNAL_STORAGE', main)

    def test_music_player_has_actual_transport_actions_and_navigation(self):
        library, player = source('LibraryActivity.java'), source('MusicPlayerActivity.java')
        for word in ('Previous song', 'Next song', 'Rewind 10 seconds',
                     'Forward 10 seconds', 'Pause music', 'Back to library',
                     'prepareAsync()', 'OnCompletionListener', 'queueUris', 'queueNames'):
            with self.subTest(word=word):
                self.assertIn(word, player)
        self.assertIn('putStringArrayListExtra("queueUris"', library)
        self.assertIn('folderMusic', library)
        self.assertIn('visibleMusic', library)

    def test_video_portrait_controls_follow_picture(self):
        video = source('VideoPlayerActivity.java')
        self.assertIn('portraitControls = !landscape', video)
        self.assertIn('top + stage + dp(12)', video)
        self.assertIn('if (portraitControls) visible = true', video)
        self.assertIn('getVideoWidth()', video)
        self.assertIn('getVideoHeight()', video)

    def test_library_tabs_have_horizontal_scroll(self):
        library = source('LibraryActivity.java')
        self.assertIn('HorizontalScrollView', library)
        self.assertIn('updateSectionTabs()', library)

if __name__ == '__main__':
    unittest.main()
