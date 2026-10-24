"""New v9.5.12 download/music safety contracts + JVM progress arithmetic."""
import subprocess
import tempfile
import unittest
from pathlib import Path
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
J = ROOT / 'android/app/src/main/java/com/shorts/downloader'
ASSETS = ROOT / 'android/app/src/main/assets'


class V952DownloadsAndMusic(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.library = (J / 'LibraryActivity.java').read_text()
        cls.receiver = (J / 'DownloadCompletionReceiver.java').read_text()
        cls.open_activity = (J / 'DownloadOpenActivity.java').read_text()
        cls.store = (J / 'DownloadStore.java').read_text()
        cls.main = (J / 'MainActivity.java').read_text()
        cls.manifest = (ROOT / 'android/app/src/main/AndroidManifest.xml').read_text()

    def test_downloads_screen_only_reads_app_tracked_ids(self):
        begin = self.library.index('private void renderDownloads()')
        end = self.library.index('private static final class DownloadCardState', begin)
        method = self.library[begin:end]
        self.assertIn('DownloadStore.list(this)', method)
        self.assertNotIn('queryMedia(', method)
        self.assertNotIn('MediaStore.', method)
        self.assertIn('Only Shorts Browser downloads', method)

    def test_filters_and_live_progress_refreshed_in_place(self):
        for expected in ('"All", "Active", "Completed", "Failed"',
                         'miniHandler.postDelayed(this, 1500)',
                         'refreshDownloadCards()', 'row.stateLabel.setText(detail)',
                         'row.amountLabel.setText(', 'row.percentLabel.setText(',
                         'row.bar.setProgress(progress)', 'row.speedLabel.setText(speed)',
                         'DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR',
                         'DownloadManager.COLUMN_TOTAL_SIZE_BYTES'):
            self.assertIn(expected, self.library)

    def test_ticker_stops_when_library_leaves_screen(self):
        self.assertIn('downloadTickerEnabled = false;', self.library)
        self.assertIn('miniHandler.removeCallbacks(downloadTicker)', self.library)

    def test_vector_is_actual_tray_with_rounded_down_arrow(self):
        icon = ROOT / 'android/app/src/main/res/drawable/ic_nav_download.xml'
        root = ET.parse(icon).getroot()
        self.assertEqual(root.tag, 'vector')
        self.assertEqual(len(root.findall('path')), 2)
        html = (ASSETS / 'browser.html').read_text()
        self.assertIn('id="icon-download"', html)
        self.assertIn('stroke-width="2.2"', html)

    def test_completion_receiver_registered_with_protected_sender_permission(self):
        ET.fromstring(self.manifest)
        self.assertIn('android:name=".DownloadCompletionReceiver"', self.manifest)
        self.assertIn('android:permission="android.permission.SEND_DOWNLOAD_COMPLETED_INTENTS"', self.manifest)
        self.assertIn('android.intent.action.DOWNLOAD_COMPLETE', self.manifest)
        self.assertIn('android:name=".DownloadOpenActivity" android:exported="false"', self.manifest)

    def test_completion_must_be_our_successful_download(self):
        for term in ('DownloadStore.find(context, id)',
                     'DownloadManager.STATUS_SUCCESSFUL',
                     'downloads.getUriForDownloadedFile(id)',
                     'Manifest.permission.POST_NOTIFICATIONS',
                     'areNotificationsEnabled()',
                     'DownloadStore.markCompletionNotified(context, id)'):
            self.assertIn(term, self.receiver)

    def test_notification_launches_safe_file_opener(self):
        self.assertIn('.setContentTitle("Download complete")', self.receiver)
        self.assertIn('PendingIntent.FLAG_IMMUTABLE', self.receiver)
        self.assertIn('DownloadOpenActivity.EXTRA_DOWNLOAD_ID', self.receiver)
        self.assertIn('DownloadStore.find(this, id)', self.open_activity)
        self.assertIn('manager.getUriForDownloadedFile(id)', self.open_activity)
        self.assertIn('Intent.FLAG_GRANT_READ_URI_PERMISSION', self.open_activity)
        self.assertIn('putExtra("section", "downloads")', self.open_activity)

    def test_no_duplicate_system_completed_alert(self):
        self.assertIn('DownloadManager.Request.VISIBILITY_VISIBLE', self.main)
        self.assertNotIn('Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED', self.main)
        self.assertIn('"notified_" + id', self.store)
        self.assertIn('.commit()', self.store)

    def test_music_x_stops_real_service_and_hides_card(self):
        for term in ('miniClose.setContentDescription("Stop music and close mini-player")',
                     'miniClose.setOnClickListener(v -> stopMiniPlayback())',
                     'stopService(new Intent(this, MusicPlaybackService.class))',
                     'miniPlayer.setVisibility(View.GONE)'):
            self.assertIn(term, self.library)
        self.assertIn('static final String ACTION_STOP', (J / 'MusicPlaybackService.java').read_text())

    def test_download_tab_keeps_mini_player_off_and_hides_open_file(self):
        self.assertIn('active && !"downloads".equals(section)', self.library)
        self.assertIn('libraryTabs.setVisibility("downloads".equals(section) ? View.GONE : View.VISIBLE)', self.library)
        self.assertIn('screenTitle.setText("downloads".equals(section)', self.library)

    def test_progress_math_runs_on_java_vm(self):
        java = ROOT / 'tests/java/DownloadProgressTest.java'
        helper = J / 'DownloadProgress.java'
        with tempfile.TemporaryDirectory() as target:
            subprocess.run(['javac', '-d', target, str(java), str(helper)], check=True,
                           capture_output=True, text=True)
            result = subprocess.run(['java', '-cp', target, 'com.shorts.downloader.DownloadProgressTest'],
                                    check=True, capture_output=True, text=True)
        self.assertIn('13 passed', result.stdout)

    def test_version_and_node_free(self):
        gradle = (ROOT / 'android/app/build.gradle').read_text()
        self.assertIn('versionCode 60', gradle)
        self.assertIn('versionName "9.5.35"', gradle)
        self.assertFalse((ROOT / 'package.json').exists())


if __name__ == '__main__':
    unittest.main()
