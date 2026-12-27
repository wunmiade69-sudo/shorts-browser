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
        self.assertIn('doc.querySelectorAll', scanner)
        self.assertIn("a[href],video[src],audio[src],source[src]", scanner)
        self.assertIn('MAX_RESULTS = 100', scanner)
        self.assertIn('currentSrc', scanner)
        self.assertIn('download', scanner)
        self.assertIn('String kind = item.optString("kind", "link")', scanner)
        self.assertIn('showDownloadSelectionSheet(current, scannedUrl, found)', main)
        self.assertIn('selectAll.setOnCheckedChangeListener', main)
        self.assertIn('download.setEnabled(count > 0)', main)
        self.assertIn('download.setOnClickListener', main)
        self.assertIn('showPageDownloads()', main)
        self.assertIn('evaluateJavascript(PageMediaScanner.JS', main)
        self.assertIn('enqueueBrowserDownload(', main)
        self.assertIn('setDownloadListener(', main)
        self.assertIn('m3u8|mpd', scanner)  # Explicitly rejects streaming playlists
        self.assertNotIn('yt-dlp', scanner)

    def test_download_manager_items_are_tracked_and_rendered(self):
        main, library, stored = source('MainActivity.java'), source('LibraryActivity.java'), source('DownloadStore.java')
        self.assertIn('DownloadStore.add(this, id, name, url, userAgent, mimeType, referer)', main)
        self.assertIn('DownloadStore.list(this)', library)
        self.assertIn('manager.query(query)', library)
        self.assertIn('getUriForDownloadedFile', library)
        self.assertIn('getMimeTypeForDownloadedFile', library)
        self.assertIn('STATUS_RUNNING', library)
        self.assertIn('COLUMN_REASON', library)
        self.assertIn('downloadFailureReason', library)
        self.assertIn('DOWNLOAD_SERIAL.incrementAndGet()', main)
        self.assertIn('setDestinationInExternalPublicDir', main)
        self.assertIn('Refresh download status', library)
        self.assertIn('refreshDownloadCards()', library)
        self.assertIn('private static final int LIMIT = 80', stored)
        self.assertNotIn('MANAGE_EXTERNAL_STORAGE', main)

    def test_music_player_has_actual_transport_actions_and_navigation(self):
        library, player = source('LibraryActivity.java'), source('MusicPlayerActivity.java')
        service = source('MusicPlaybackService.java')
        for word in ('Previous song', 'Next song', 'Rewind 10 seconds',
                     'Forward 10 seconds', 'Pause music', 'Back to library',
                     'queueUris', 'queueNames'):
            with self.subTest(word=word):
                self.assertIn(word, player)
        self.assertIn('prepareAsync()', service)
        self.assertIn('setOnCompletionListener', service)
        self.assertIn('putStringArrayListExtra("queueUris"', library)
        self.assertIn('folderMusic', library)
        self.assertIn('visibleMusic', library)

    def test_video_portrait_controls_follow_picture(self):
        video = source('VideoPlayerActivity.java')
        self.assertIn('portraitControls = !landscape', video)
        self.assertIn('availableHeight - stage', video)
        self.assertIn('new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)', video)
        self.assertIn('Gravity.TOP | Gravity.CENTER_HORIZONTAL', video)
        self.assertIn('renderedWidth', video)
        self.assertIn('handler.postDelayed(hideControls, CONTROLS_TIMEOUT_MS)', video)  # v9.5.12 hides controls after playback starts
        self.assertIn('getVideoWidth()', video)
        self.assertIn('getVideoHeight()', video)
        self.assertIn('addOnLayoutChangeListener', video)
        self.assertIn('frame.post(this::updateLayoutForOrientation)', video)
        self.assertIn('SCREEN_ORIENTATION_SENSOR_LANDSCAPE', video)
        main = source('MainActivity.java')
        self.assertIn('SCREEN_ORIENTATION_SENSOR', main)
        self.assertIn('setRequestedOrientation(previousOrientation)', main)
        manifest = (ROOT/'android/app/src/main/AndroidManifest.xml').read_text()
        self.assertIn('smallestScreenSize|screenLayout|keyboardHidden|uiMode', manifest)

    def test_bottom_music_dock_and_swipe_navigation(self):
        music = source('MusicPlayerActivity.java')
        self.assertIn('player.addView(dock, new LinearLayout.LayoutParams(-1, -2))', music)
        self.assertIn('controlScroll.addView(dock)', music)
        self.assertIn('coverColumn.addView(dock', music)
        self.assertIn('new LinearLayout.LayoutParams(-1, 0, 1f)', music)
        self.assertIn('installCoverSwipe(cover)', music)
        self.assertIn('send(dx < 0 ? MusicPlaybackService.ACTION_NEXT : MusicPlaybackService.ACTION_PREVIOUS)', music)
        self.assertIn('MusicPlaybackService.ACTION_PREVIOUS', music)
        self.assertIn('MusicPlaybackService.ACTION_NEXT', music)
        self.assertIn('HapticFeedbackConstants.VIRTUAL_KEY', music)
        self.assertIn('onDestroy()', music)
        self.assertNotIn('player.release()', music)  # Leaving the screen does not stop audio.

    def test_library_tabs_have_horizontal_scroll(self):
        library = source('LibraryActivity.java')
        self.assertIn('HorizontalScrollView', library)
        self.assertIn('updateSectionTabs()', library)

if __name__ == '__main__':
    unittest.main()
