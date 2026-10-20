"""v9.4 reliability contracts. These are source guards; APK/device tests remain necessary."""
from pathlib import Path
import re
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'android/app/src/main/java/com/shorts/downloader'


def src(name):
    return (JAVA / name).read_text(encoding='utf-8')


class Reliability94Tests(unittest.TestCase):
    def test_history_removal_cannot_delete_downloaded_file(self):
        lib = src('LibraryActivity.java')
        action = lib.split('case "Remove from list":', 1)[1].split('case "Cancel download":', 1)[0]
        self.assertIn('DownloadStore.remove(this, item.id);', action)
        self.assertNotIn('manager.remove(', action)
        self.assertIn('downloaded file and any ongoing Android transfer will not be affected', action)

    def test_cancel_and_delete_have_distinct_confirmations(self):
        lib = src('LibraryActivity.java')
        cancel = lib.split('case "Cancel download":', 1)[1].split('case "Delete downloaded file":', 1)[0]
        delete = lib.split('case "Delete downloaded file":', 1)[1].split('private void retryDownload', 1)[0]
        self.assertIn('setTitle("Cancel download?")', cancel)
        self.assertIn('manager.remove(item.id)', cancel)
        self.assertIn('setTitle("Delete saved file?")', delete)
        self.assertIn('setMessage("This permanently deletes', delete)
        self.assertIn('manager.remove(item.id)', delete)
        self.assertIn('if (manager.remove(item.id) > 0)', delete)

    def test_download_status_explains_pause_and_link_failures(self):
        lib = src('LibraryActivity.java')
        for token in ('PAUSED_QUEUED_FOR_WIFI', 'PAUSED_WAITING_FOR_NETWORK',
                      'PAUSED_WAITING_TO_RETRY', 'reason == 401 || reason == 403',
                      'reason == 404 || reason == 410', 'reason == 429'):
            self.assertIn(token, lib)

    def test_cleaner_detects_changed_duplicate_before_removal(self):
        cleaner = src('StorageCleanerActivity.java')
        self.assertIn('String duplicateDigest;', cleaner)
        self.assertIn('item.duplicateDigest = digest;', cleaner)
        self.assertIn('!item.duplicateDigest.equals(contentDigest(item.uri))', cleaner)
        self.assertIn('actualSize != item.size', cleaner)
        self.assertIn('DocumentFile.fromSingleUri(this, item.uri)', cleaner)
        self.assertIn('item.mediaStore || !item.writable', cleaner)
        self.assertIn('changed or inaccessible files were kept', cleaner)

    def test_cleaner_requires_confirmation_and_leaves_one_copy(self):
        cleaner = src('StorageCleanerActivity.java')
        self.assertIn('private void confirmSelection()', cleaner)
        self.assertIn('setNegativeButton("Cancel", null)', cleaner)
        self.assertIn('setTitle("Keep one file")', cleaner)
        self.assertIn('MediaStore.createTrashRequest', cleaner)
        self.assertNotIn('MANAGE_EXTERNAL_STORAGE', cleaner)

    def test_browser_blocks_cross_site_cookies_by_default(self):
        main = src('MainActivity.java')
        self.assertIn('getBoolean(KEY_BLOCK_THIRD_PARTY, true)', main)
        self.assertIn('setAcceptThirdPartyCookies(view, !blockThirdPartyCookies())', main)
        self.assertIn('setAcceptThirdPartyCookies(tab, !block)', main)
        self.assertIn('setAllowUniversalAccessFromFileURLs(false)', main)
        self.assertIn('setAllowFileAccessFromFileURLs(false)', main)
        self.assertIn('setGeolocationEnabled(false)', main)

    def test_clear_history_clears_active_back_forward_lists(self):
        main = src('MainActivity.java')
        body = main.split('if ("clearhistory".equals(action))', 1)[1].split('if ("cleardata".equals(action))', 1)[0]
        self.assertIn('putString(KEY_HISTORY, "[]")', body)
        self.assertIn('tab.clearHistory()', body)

    def test_diagnostics_are_local_and_omit_browsing_data(self):
        main = src('MainActivity.java')
        block = main.split('private void showDiagnostics()', 1)[1].split('private String buildSearchUrl', 1)[0]
        for term in ('getCurrentWebViewPackage()', 'Build.VERSION.SDK_INT',
                     'newPlainText("Shorts Browser diagnostics", report)',
                     'Includes no browsing URLs or personal files.'):
            self.assertIn(term, block)
        for forbidden in ('getHistory(', 'KEY_HISTORY', 'DownloadStore.list(', 'getUrl()', 'getCurrentPosition()'):
            self.assertNotIn(forbidden, block)

    def test_cookie_toggle_and_diagnostics_have_one_ui_entry(self):
        html = (ROOT / 'android/app/src/main/assets/browser.html').read_text()
        js = (ROOT / 'android/app/src/main/assets/browser.js').read_text()
        for element_id in ('openDiagnostics', 'blockThirdPartyCookies'):
            self.assertEqual(1, html.count(f'id="{element_id}"'))
            self.assertIn(f"$('#{element_id}').addEventListener", js)
        self.assertIn('setNativeCookiePolicy', js)
        self.assertIn('shorts://cookiepolicy?block=', js)

    def test_release_signing_fails_closed(self):
        workflow = (ROOT / '.github/workflows/android.yml').read_text()
        for term in ('SHORTS_RELEASE_CERT_SHA256', '"$configured" -eq 5',
                     '"$configured" -eq 0', 'Release signing is partially configured.',
                     'Release tag does not match app versionName.',
                     'Release certificate SHA-256 pin missing.', 'contents: read'):
            self.assertIn(term, workflow)
        self.assertIn('SIGNED_RELEASE_READY', workflow)
        self.assertNotIn('setup-node', workflow)

    def test_scoped_android_permissions_preserved(self):
        manifest = (ROOT / 'android/app/src/main/AndroidManifest.xml').read_text()
        self.assertNotIn('MANAGE_EXTERNAL_STORAGE', manifest)
        self.assertIn('android:allowBackup="false"', manifest)
        ET.fromstring(manifest)
        self.assertIn('minSdk 24', (ROOT / 'android/app/build.gradle').read_text())

    def test_release_version_incremented(self):
        gradle = (ROOT / 'android/app/build.gradle').read_text()
        html = (ROOT / 'android/app/src/main/assets/browser.html').read_text()
        self.assertIn('versionCode 36', gradle)
        self.assertIn('versionName "9.5.11"', gradle)
        self.assertIn('Version 9.5.11', html)
        self.assertIn('browser.css?v=9.5.11', html)
        self.assertIn('browser.js?v=9.5.11', html)


if __name__ == '__main__':
    unittest.main()
