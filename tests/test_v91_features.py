"""Focused regressions for storage bulk actions, music service, bookmarks and icons.

Source checks complement — and do not replace — GitHub's Android APK compilation.
"""
import re
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'android/app/src/main/java/com/shorts/downloader'
ASSETS = ROOT / 'android/app/src/main'


def read(name):
    return (JAVA / name).read_text(encoding='utf-8')


class Version91Features(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.cleaner = read('StorageCleanerActivity.java')
        cls.video = read('VideoPlayerActivity.java')
        cls.music = read('MusicPlayerActivity.java')
        cls.service = read('MusicPlaybackService.java')
        cls.browser = read('MainActivity.java')
        cls.scanner = read('PageMediaScanner.java')
        cls.manifest = (ASSETS / 'AndroidManifest.xml').read_text()

    def test_bulk_select_while_keeping_a_copy(self):
        for token in ('Select duplicates', 'selectExtraCopies()', 'selected.clear()',
                      'keep.add(entry.duplicateGroup)', 'syncChecks()',
                      'Leave one file unchecked', 'confirmSelection()'):
            self.assertIn(token, self.cleaner)
        self.assertNotIn('selected.addAll(visible)', self.cleaner)

    def test_zip_files_can_be_listed_not_just_duplicates(self):
        self.assertIn('"ZIP copies".equals(startedMode)', self.cleaner)
        self.assertIn('findDuplicates(entries);', self.cleaner)
        self.assertIn('matches = findDuplicates(entries);', self.cleaner)
        self.assertIn('lower.endsWith(".zip")', self.cleaner)
        self.assertIn('ZIP duplicates', self.cleaner)

    def test_folder_permission_can_be_remembered(self):
        for value in ('getPersistedUriPermissions()', 'cleaner_folder',
                      'takePersistableUriPermission', 'startScan(folderUri)',
                      'Choose another folder', 'Intent.ACTION_OPEN_DOCUMENT_TREE'):
            self.assertIn(value, self.cleaner)
        self.assertNotIn('MANAGE_EXTERNAL_STORAGE', self.cleaner)

    def test_bulk_deletion_requires_review(self):
        for value in ('new AlertDialog.Builder(this).setTitle("Review "',
                      'setPositiveButton(useAndroidTrash ?', 'createTrashRequest',
                      'DocumentsContract.deleteDocument'):
            self.assertIn(value, self.cleaner)

    def test_music_foreground_service_registration(self):
        for value in ('android.permission.FOREGROUND_SERVICE',
                      'android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK',
                      'android.permission.WAKE_LOCK',
                      'android:foregroundServiceType="mediaPlayback"',
                      'android:name=".MusicPlaybackService"'):
            self.assertIn(value, self.manifest)
        self.assertIn('startForeground(NOTIFICATION_ID, notification())', self.service)
        self.assertIn('startForegroundService(service)', self.music)
        self.assertNotIn('player.release()', self.music)

    def test_background_music_continuous_controls(self):
        for value in ('MediaSession', 'Notification.MediaStyle', 'setMediaSession',
                      'ACTION_NEXT', 'ACTION_PREVIOUS', 'ACTION_STOP',
                      'setOnCompletionListener', 'prepareAsync()', 'setWakeMode'):
            self.assertIn(value, self.service)
        self.assertIn('ACTION_TOGGLE', self.music)
        self.assertIn('setClipData(grants)', self.music)

    def test_shuffle_queue_repeat_and_sleep_timer(self):
        for value in ('ACTION_SHUFFLE', 'ACTION_REPEAT', 'ACTION_INDEX',
                      'ACTION_SLEEP', 'shuffle = !shuffle', 'repeat = (repeat + 1) % 3',
                      'history.push(index)', 'random.nextInt(remaining.size())', 'shuffledTracks.contains(i)'):
            self.assertIn(value, self.service)
        for value in ('showQueue()', 'showTimer()', '"Shuffle"', '"Repeat off"',
                      '"Queue"', '"Timer"'):
            self.assertIn(value, self.music)

    def test_bookmarks_open_and_remove_websites(self):
        for value in ('"OPEN WEBSITE"', '"REMOVE"', 'removeSavedPage(',
                      'webView.loadUrl(target.toString())',
                      'showSavedPagesDialog(KEY_BOOKMARKS'):
            self.assertIn(value, self.browser)
        self.assertIn('"Browser menu"', self.browser)
        self.assertIn('dialog.setContentView(sheet)', self.browser)

    def test_video_controls_use_vectors(self):
        for name in ('ic_player_previous', 'ic_player_next', 'ic_player_play',
                     'ic_player_pause', 'ic_player_rotate'):
            source = ASSETS / 'res/drawable' / (name + '.xml')
            self.assertTrue(source.is_file(), name)
            ET.parse(source)
            self.assertIn('R.drawable.' + name, self.video)
        self.assertIn('ImageButton previousButton', self.video)
        self.assertIn('ImageButton nextButton', self.video)
        self.assertIn('skip(-SEEK_STEP_MS)', self.video)
        self.assertIn('skip(SEEK_STEP_MS)', self.video)
        self.assertIn('chooseSpeed()', self.video)

    def test_page_scan_does_not_call_article_a_media_download(self):
        self.assertIn('add(location.href,document.title||', self.scanner)
        self.assertNotIn('looksDownloadText(document.title)', self.scanner)
        self.assertIn('m3u8|mpd', self.scanner)

    def test_no_java_illegal_period_escape(self):
        for path in JAVA.glob('*.java'):
            code = path.read_text(encoding='utf-8')
            self.assertIsNone(re.search(r'(?<!\\)\\\.', code), path.name)

    def test_zip_mode_lists_app_downloads_without_initial_folder_prompt(self):
        self.assertIn('enumerateTrackedZips()', self.cleaner)
        self.assertIn('DownloadStore.list(this)', self.cleaner)
        self.assertIn('getUriForDownloadedFile(id)', self.cleaner)
        self.assertIn('setFilterByStatus(DownloadManager.STATUS_SUCCESSFUL)', self.cleaner)
        self.assertIn('DownloadManager.STATUS_SUCCESSFUL', self.cleaner)
        self.assertIn('"ZIP copies".equals(mode)', self.cleaner)
        self.assertIn('manager.remove(item.downloadId)', self.cleaner)
        self.assertIn('DownloadStore.remove(this, item.downloadId)', self.cleaner)
        self.assertIn('DownloadStore.remove', self.cleaner)

    def test_programmatic_bulk_checkboxes_do_not_vibrate_for_every_file(self):
        self.assertIn('syncingChecks = true;', self.cleaner)
        self.assertIn('if (syncingChecks) return;', self.cleaner)
        self.assertIn('syncingChecks = false;', self.cleaner)

    def test_new_version_and_no_node_ci(self):
        gradle = (ROOT / 'android/app/build.gradle').read_text()
        workflow = (ROOT / '.github/workflows/android.yml').read_text()
        self.assertIn('versionCode 66', gradle)
        self.assertIn('versionName "9.5.41"', gradle)
        self.assertIn('assembleDebug', workflow)
        self.assertNotIn('setup-node', workflow)
        self.assertNotIn('npm install', workflow)


if __name__ == '__main__':
    unittest.main()
