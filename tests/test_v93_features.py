"""v9.3 feature contracts; do not treat source checks as an Android APK build."""
from pathlib import Path
import re
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'android/app/src/main/java/com/shorts/downloader'


def src(name):
    return (JAVA / name).read_text(encoding='utf-8')


class Release93Tests(unittest.TestCase):
    def test_private_webview_uses_separate_android_process(self):
        manifest = ET.parse(ROOT / 'android/app/src/main/AndroidManifest.xml').getroot()
        ns = '{http://schemas.android.com/apk/res/android}'
        app = manifest.find('application')
        self.assertEqual('.BrowserApp', app.attrib.get(ns + 'name'))
        private = next(item for item in app.findall('activity') if item.attrib.get(ns + 'name') == '.PrivateBrowserActivity')
        self.assertEqual(':private', private.attrib.get(ns + 'process'))
        self.assertEqual('false', private.attrib.get(ns + 'exported'))
        self.assertIn('WebView.setDataDirectorySuffix("private")', src('BrowserApp.java'))
        self.assertIn('Build.VERSION.SDK_INT < 28', src('PrivateBrowserActivity.java'))
        self.assertIn('removeAllCookies(null)', src('PrivateBrowserActivity.java'))
        self.assertIn('WebStorage.getInstance().deleteAllData()', src('PrivateBrowserActivity.java'))
        self.assertIn('request.deny()', src('PrivateBrowserActivity.java'))

    def test_private_search_does_not_persist_history(self):
        private = src('PrivateBrowserActivity.java')
        self.assertNotIn('addBrowserHistory', private)
        self.assertNotIn('saveTabSessions', private)
        self.assertIn('Uri.encode(raw)', private)
        self.assertIn('setAcceptThirdPartyCookies(browser, false)', private)

    def test_backup_uses_android_file_picker_and_requires_restore_confirmation(self):
        backup = src('BackupActivity.java')
        for key in ('ACTION_CREATE_DOCUMENT', 'ACTION_OPEN_DOCUMENT', 'MAX_BACKUP',
                    'shorts-browser-backup', 'setTitle("Restore this backup?")',
                    'setNegativeButton("Cancel"', 'getJSONArray("bookmarks")',
                    'getJSONArray("playlists")', 'validatedTracks', 'https'):
            self.assertIn(key, backup)
        self.assertNotIn('browser_history_json', backup)
        self.assertNotIn('CookieManager', backup)

    def test_wifi_only_applies_to_new_and_retried_downloads(self):
        main = src('MainActivity.java')
        library = src('LibraryActivity.java')
        policy = src('DownloadPolicy.java')
        self.assertIn('request.setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI)', main)
        self.assertIn('request.setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI)', library)
        self.assertIn('Wi-Fi only for new downloads', (ROOT / 'android/app/src/main/assets/browser.html').read_text())
        self.assertIn('DownloadPolicy.setWifiOnly', main)
        self.assertNotIn('CheckBox wifi =', library)
        self.assertIn('stats.getAvailableBytes()', policy)
        self.assertIn('getSharedPreferences', policy)
        self.assertNotIn('setPauseDownload', library)

    def test_pip_and_subtitles_have_platform_gates_and_picker(self):
        video = src('VideoPlayerActivity.java')
        manifest = (ROOT / 'android/app/src/main/AndroidManifest.xml').read_text()
        for term in ('PictureInPictureParams', 'enterPictureInPictureMode(', 'onUserLeaveHint()',
                     'isInPictureInPictureMode()', 'onPictureInPictureModeChanged(',
                     'ACTION_OPEN_DOCUMENT', 'MEDIA_MIMETYPE_TEXT_SUBRIP',
                     'setOnTimedTextListener(', 'getTrackInfo()', 'choosingSubtitle'):
            self.assertIn(term, video)
        self.assertIn('android:supportsPictureInPicture="true"', manifest)
        ET.parse(ROOT / 'android/app/src/main/res/drawable/ic_player_pip.xml')

    def test_storage_dashboard_and_large_files_stay_scoped(self):
        cleaner = src('StorageCleanerActivity.java')
        self.assertIn('storageOverview()', cleaner)
        self.assertIn('StatFs', cleaner)
        self.assertIn('"Large files"', cleaner)
        self.assertIn('50L * 1024L * 1024L', cleaner)
        self.assertIn('entries.sort(', cleaner)
        self.assertIn('chooseFolder()', cleaner)
        self.assertIn('MediaStore.createTrashRequest', cleaner)
        self.assertNotIn('MANAGE_EXTERNAL_STORAGE', cleaner)
        self.assertNotIn('chosen.get(i).name', cleaner)

    def test_library_miniplayer_uses_existing_service(self):
        library = src('LibraryActivity.java')
        for term in ('MusicPlaybackService.snapshot()', 'miniTicker', 'miniPlayer',
                     'refreshMiniPlayer()', 'ACTION_TOGGLE', 'ACTION_NEXT',
                     'onResume()', 'onPause()', 'openCurrentMusic()'):
            self.assertIn(term, library)
        self.assertIn('MusicPlaybackService.class', library)

    def test_queue_reordering_and_equipment_panel(self):
        player = src('MusicPlayerActivity.java')
        service = src('MusicPlaybackService.java')
        self.assertIn('ACTION_MOVE', service)
        self.assertIn('moveTrack(int from, int to)', service)
        self.assertIn('uris.add(to, movedUri)', service)
        self.assertIn('names.add(to, movedName)', service)
        self.assertIn('if (index == from) index = to', service)
        self.assertIn('setOnTouchListener', player)
        self.assertIn('requestDisallowInterceptTouchEvent', player)
        self.assertIn('showEqualizer()', player)
        self.assertIn('AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL', player)
        self.assertIn('showPlaylists()', player)
        self.assertIn('Find playlist', player)
        self.assertEqual(1, player.count('intent.putStringArrayListExtra("queueUris", uris);'))

    def test_update_feed_publication_only_after_signed_tag(self):
        workflow = (ROOT / '.github/workflows/android.yml').read_text()
        for term in ('SHORTS_UPDATES_TOKEN', 'SHORTS_KEYSTORE_BASE64',
                     'SHORTS_RELEASE_CERT_SHA256', 'gh release create',
                     'gh release upload', 'startsWith(github.ref,', 'SIGNED_RELEASE_READY'):
            self.assertIn(term, workflow)
        self.assertIn('tags:', workflow)
        self.assertNotIn('npm install', workflow)
        self.assertNotIn('setup-node', workflow)

    def test_settings_routes_and_release_version(self):
        html = (ROOT / 'android/app/src/main/assets/browser.html').read_text()
        js = (ROOT / 'android/app/src/main/assets/browser.js').read_text()
        main = src('MainActivity.java')
        gradle = (ROOT / 'android/app/build.gradle').read_text()
        for item in ('openBackup', 'openPrivateBrowsing', 'openUpdates'):
            self.assertIn('id="' + item + '"', html)
            self.assertIn("$('#" + item + "').addEventListener", js)
        self.assertIn('"backup".equals(action)', main)
        self.assertIn('"private".equals(action)', main)
        self.assertIn('versionCode 62', gradle)
        self.assertIn('versionName "9.5.37"', gradle)
        self.assertIn('minSdk 24', gradle)
        self.assertIn('Version 9.5.37', html)
        self.assertNotIn('MANAGE_EXTERNAL_STORAGE', (ROOT / 'android/app/src/main/AndroidManifest.xml').read_text())

    def test_source_no_raw_illegal_regex_escape(self):
        for file in JAVA.glob('*.java'):
            with self.subTest(file=file.name):
                self.assertIsNone(re.search(r'(?<!\\)\\\.', file.read_text()))


if __name__ == '__main__':
    unittest.main()
