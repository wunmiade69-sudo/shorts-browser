"""Test opt-in storage cleanup contracts without an Android SDK or Node.js."""
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'android/app/src/main/java/com/shorts/downloader'


class StorageCleanerTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.activity = (JAVA/'StorageCleanerActivity.java').read_text()
        cls.library = (JAVA/'LibraryActivity.java').read_text()
        cls.home = (ROOT/'android/app/src/main/assets/browser.html').read_text()
        cls.main = (JAVA/'MainActivity.java').read_text()
        cls.rules = (JAVA/'CleanerFingerprint.java').read_text()
        cls.manifest = (ROOT/'android/app/src/main/AndroidManifest.xml').read_text()

    def test_cleaner_is_its_own_page_outside_library(self):
        self.assertNotIn('{"cleaner", "Cleaner"}', self.library)
        self.assertNotIn('case "cleaner": renderCleaner(); break;', self.library)
        self.assertIn('href="shorts://cleaner"', self.home)
        self.assertIn('if ("cleaner".equals(action)) { startActivity(new Intent(this, StorageCleanerActivity.class)); return; }', self.main)
        self.assertEqual(self.manifest.count('android:name=".StorageCleanerActivity"'), 1)
        ET.fromstring(self.manifest)

    def test_has_requested_modes_but_one_screen(self):
        for label in ('Video copies', 'Music copies', 'File copies', 'ZIP copies', 'Junk review', 'App cache', 'Manual', 'Trash & undo'):
            self.assertIn('"'+label+'"', self.activity)
        self.assertIn('ScrollView scroll', self.activity)
        self.assertIn('modePicker = text', self.activity)
        self.assertIn('setItems(labels', self.activity)
        self.assertIn('openHelp()', self.activity)
        self.assertIn('Storage Cleaner Help', self.activity)

    def test_duplicate_matching_checks_bytes_and_size(self):
        self.assertIn('Map<Long, ArrayList<Entry>> sameSize', self.activity)
        self.assertIn('CleanerFingerprint.sha256(input)', self.activity)
        self.assertIn('MessageDigest.getInstance("SHA-256")', self.rules)
        self.assertNotIn('getName().equals', self.activity)
        self.assertIn('if (group.size() < 2) continue;', self.activity)

    def test_review_and_no_auto_deletion(self):
        self.assertIn('selected.clear();', self.activity)
        self.assertIn('item.setOnCheckedChangeListener', self.activity)
        self.assertIn('confirmSelection()', self.activity)
        self.assertIn('Leave one file unchecked', self.activity)
        self.assertIn('new AlertDialog.Builder(this).setTitle("Review "', self.activity)
        self.assertIn('MediaStore.createTrashRequest', self.activity)
        self.assertIn('startIntentSenderForResult', self.activity)
        self.assertIn('DocumentsContract.deleteDocument', self.activity)
        self.assertNotIn('createDeleteRequest', self.activity)

    def test_uses_scoped_access_not_root_or_all_storage(self):
        self.assertIn('Intent.ACTION_OPEN_DOCUMENT_TREE', self.activity)
        self.assertIn('takePersistableUriPermission', self.activity)
        self.assertIn('READ_MEDIA_VIDEO', self.activity)
        self.assertIn('READ_MEDIA_AUDIO', self.activity)
        self.assertIn('DocumentFile.fromTreeUri', self.activity)
        self.assertIn('MAX_ITEMS = 3000', self.activity)
        self.assertIn('MAX_FOLDER_DEPTH = 10', self.activity)
        self.assertNotIn('MANAGE_EXTERNAL_STORAGE', self.activity)
        self.assertNotIn('java.io.File(', self.activity)

    def test_no_unattended_junk_removal_or_download_deletion(self):
        self.assertIn('CleanerFingerprint.isPotentialJunkName(lower)', self.activity)
        self.assertIn('isPotentialJunk(String name, long size)', self.rules)
        self.assertIn('Trash & undo', self.activity)
        self.assertIn('CleanerTrashStore.archive(this', self.activity)
        self.assertIn('getCacheDir()', self.activity)
        self.assertIn('isInsideAppCache(file)', self.activity)
        self.assertIn('Junk review', self.activity)
        self.assertNotIn('DownloadManager.remove', self.activity)
        self.assertNotIn('deleteRecursively', self.activity)


    def test_trash_undo_cache_scan_limits_and_bulk_metadata_are_wired(self):
        trash = (JAVA/'CleanerTrashStore.java').read_text()
        for fragment in ('static Record archive(', 'static String restore(', 'static boolean removePermanently(',
                         'static int empty(', 'Os.rename(', 'getAvailableBytes()', 'getNoBackupFilesDir()', 'MAX_RECORDS = 3000'):
            self.assertIn(fragment, trash)
        for fragment in ('activeScanTask.cancel(true)', 'liveScanCount',
                         'buildChildDocumentsUriUsingTree', 'MAX_ITEMS = 3000',
                         'MAX_FOLDER_DEPTH = 10', 'Folders deeper than'):
            self.assertIn(fragment, self.activity)
        self.assertIn('These files may not be recoverable.', self.activity)
        self.assertIn('isInsideAppCache(file)', self.activity)
        self.assertIn('sizeKnown', self.activity)

    def test_pure_java_cleaner_content_checks(self):
        if shutil.which('javac') is None or shutil.which('java') is None:
            self.skipTest('JDK unavailable (CI has Java 17)')
        with tempfile.TemporaryDirectory() as folder:
            cmd=['javac','-d',folder,str(JAVA/'CleanerFingerprint.java'),
                 str(ROOT/'tests/java/CleanerFingerprintTest.java')]
            compiler=subprocess.run(cmd, capture_output=True, text=True, timeout=30)
            self.assertEqual(compiler.returncode,0,compiler.stderr)
            result=subprocess.run(['java','-cp',folder,'com.shorts.downloader.CleanerFingerprintTest'],
                                  capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode,0,result.stdout+result.stderr)
            self.assertIn('15 checks', result.stdout)

    def test_release_version_and_no_nodejs(self):
        gradle=(ROOT/'android/app/build.gradle').read_text()
        self.assertIn('versionName "9.5.57"', gradle)
        self.assertIn('versionCode 82', gradle)
        self.assertNotIn('nodejs', self.activity.lower())

if __name__ == '__main__':
    unittest.main()
