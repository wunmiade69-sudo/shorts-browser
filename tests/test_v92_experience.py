"""v9.2 regression contracts. Runtime behaviour still needs GitHub APK and device testing."""
from pathlib import Path
import re
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'android/app/src/main/java/com/shorts/downloader'
ASSETS = ROOT / 'android/app/src/main/assets'


def src(name):
    return (JAVA / name).read_text(encoding='utf-8')


class Experience92Tests(unittest.TestCase):
    def test_download_retry_stores_provenance(self):
        main, stored, library = src('MainActivity.java'), src('DownloadStore.java'), src('LibraryActivity.java')
        self.assertIn('DownloadStore.add(this, id, name, url, userAgent, mimeType, referer)', main)
        for term in ['entry.put("url"', 'entry.put("mime"', 'entry.put("referer"', 'Item(long id, String title, String url']:
            self.assertIn(term, stored)
        self.assertIn('retryDownload(DownloadStore.Item item)', library)
        self.assertIn('manager.enqueue(request)', library)
        self.assertIn('Request.VISIBILITY_VISIBLE', library)

    def test_download_cancel_requires_confirmation(self):
        library = src('LibraryActivity.java')
        for term in ['"Retry download"', '"Cancel download"', '"Remove from list"',
                     'setTitle("Remove download?")', 'manager.remove(item.id)', 'DownloadStore.remove(this, item.id)']:
            self.assertIn(term, library)
        self.assertNotIn('setPauseDownload', library)

    def test_tabs_restore_and_close_all_confirmation(self):
        main = src('MainActivity.java')
        for term in ['KEY_TABS', 'KEY_ACTIVE_TAB', 'restoreSavedTabs()', 'saveTabSessions()',
                     'switchToTab(Math.max(0, Math.min(wantedTab', 'setTitle("Close all tabs?")',
                     'private void closeAllTabs()', 'saved.length(), MAX_TABS', 'onStop()']:
            self.assertIn(term, main)

    def test_tabs_store_urls_not_bitmaps(self):
        main = src('MainActivity.java')
        save = main[main.index('private void saveTabSessions()'):main.index('private void restoreSavedTabs()')]
        self.assertIn('uri.getUserInfo() == null', save)
        self.assertIn('url.length() <= 2048', save)
        self.assertNotIn('Bitmap', save)

    def test_video_remembers_local_position_and_has_lock(self):
        video, history = src('VideoPlayerActivity.java'), src('PlaybackHistory.java')
        for term in ['PlaybackHistory.find(', 'PlaybackHistory.save(', 'rememberPosition(false)',
                     'toggleScreenLock()', 'if (screenLocked) return true',
                     'R.drawable.ic_player_unlock', 'R.drawable.ic_player_lock']:
            self.assertIn(term, video)
        self.assertIn('duration - position > 10_000', history)
        self.assertIn('"content".equalsIgnoreCase(uri.getScheme())', history)

    def test_continue_watching_is_one_library_section(self):
        library = src('LibraryActivity.java')
        self.assertIn('PlaybackHistory.list(this)', library)
        self.assertIn('addSmallNote("Continue watching")', library)
        self.assertEqual(1, library.count('addSmallNote("Continue watching")'))

    def test_music_collection_storage_limits(self):
        store = src('MusicCollections.java')
        self.assertIn('static final int MAX_TRACKS = 120', store)
        self.assertIn('next.length() >= 10', store)
        self.assertIn('next.length() >= 30', store)
        self.assertIn('"content".equalsIgnoreCase', store)
        self.assertIn('ArrayList<Playlist> playlists', store)

    def test_music_service_updates_recent_tracks(self):
        service = src('MusicPlaybackService.java')
        self.assertIn('MusicCollections.remember(this, uris.get(index), names.get(index))', service)
        self.assertIn('final ArrayList<String> uris', service)
        self.assertIn('new ArrayList<>(service.uris)', service)

    def test_music_player_favourites_playlists_artwork(self):
        player = src('MusicPlayerActivity.java')
        for term in ['toggleFavorite()', 'promptSavePlaylist()', 'showPlaylists()',
                     'MusicCollections.toggleFavourite(', 'MusicCollections.savePlaylist(',
                     'MediaMetadataRetriever', 'MediaPreviewCache.bind(', 'artWorker.execute(',
                     'artist = retriever.extractMetadata', 'artWorker.shutdownNow()']:
            self.assertIn(term, player)
        self.assertIn('getEmbeddedPicture()', src('MediaPreviewCache.java'))

    def test_webview_permissions_not_granted(self):
        main = src('MainActivity.java')
        self.assertIn('settings.setGeolocationEnabled(false)', main)
        self.assertIn('onPermissionRequest(android.webkit.PermissionRequest request)', main)
        self.assertIn('request.deny()', main)
        self.assertIn('callback.invoke(origin, false, false)', main)
        self.assertIn('"sitesettings".equals(action)', main)
        html = (ASSETS / 'browser.html').read_text()
        js = (ASSETS / 'browser.js').read_text()
        self.assertIn('id="openSiteSettings"', html)
        self.assertIn("$('#openSiteSettings').addEventListener", js)

    def test_cleaner_review_list_and_android_trash(self):
        cleaner = src('StorageCleanerActivity.java')
        self.assertIn('fileList.addView(row, fileLp);', cleaner)
        self.assertIn('These files may not be recoverable.', cleaner)
        self.assertIn('MediaStore.createTrashRequest', cleaner)
        self.assertIn('selected.clear()', cleaner)

    def test_theme_and_vector_xml_valid(self):
        theme = ROOT / 'android/app/src/main/res/values/styles.xml'
        ET.parse(theme)
        manifest = (ROOT / 'android/app/src/main/AndroidManifest.xml').read_text()
        self.assertIn('android:theme="@style/ShortsTheme"', manifest)
        self.assertIn('android:alertDialogTheme', theme.read_text())
        for file in ['ic_player_lock.xml', 'ic_player_unlock.xml']:
            ET.parse(ROOT / 'android/app/src/main/res/drawable' / file)

    def test_signed_release_pin_and_no_node(self):
        wf = (ROOT / '.github/workflows/android.yml').read_text()
        self.assertIn('SHORTS_RELEASE_CERT_SHA256', wf)
        self.assertIn('apksigner" verify --verbose --print-certs', wf)
        self.assertIn('Release signer differs from the pinned certificate', wf)
        self.assertNotIn('npm install', wf)
        self.assertNotIn('setup-node', wf)

    def test_version_and_permissions(self):
        gradle = (ROOT / 'android/app/build.gradle').read_text()
        manifest = (ROOT / 'android/app/src/main/AndroidManifest.xml').read_text()
        self.assertIn('versionCode 66', gradle)
        self.assertIn('versionName "9.5.41"', gradle)
        self.assertIn('minSdk 24', gradle)
        self.assertNotIn('MANAGE_EXTERNAL_STORAGE', manifest)
        self.assertIn('android.permission.CAMERA', manifest)  # QR scanner only
        self.assertNotIn('android.permission.RECORD_AUDIO', manifest)
        self.assertIn('android.permission.ACCESS_FINE_LOCATION', manifest)  # Android <=12 hotspot

    def test_java_regex_escape_safety(self):
        for file in JAVA.glob('*.java'):
            with self.subTest(file=file.name):
                text = file.read_text()
                self.assertIsNone(re.search(r'(?<!\\)\\\.', text))


if __name__ == '__main__':
    unittest.main()
