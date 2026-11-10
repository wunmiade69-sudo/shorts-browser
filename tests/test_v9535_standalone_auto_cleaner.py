"""Regression checks for the standalone Storage Cleaner and automatic ZIP duplicate scan."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'android/app/src/main/java/com/shorts/downloader'
HTML = ROOT / 'android/app/src/main/assets/browser.html'

class StandaloneAutoCleanerTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.cleaner = (JAVA / 'StorageCleanerActivity.java').read_text()
        cls.library = (JAVA / 'LibraryActivity.java').read_text()
        cls.main = (JAVA / 'MainActivity.java').read_text()
        cls.home = HTML.read_text()
        cls.gradle = (ROOT / 'android/app/build.gradle').read_text()

    def test_storage_cleaner_opens_as_its_own_activity(self):
        self.assertIn('href="shorts://cleaner"', self.home)
        self.assertIn('"cleaner".equals(action)', self.main)
        self.assertNotIn('{"cleaner", "Cleaner"}', self.library)
        self.assertNotIn('case "cleaner": renderCleaner(); break;', self.library)

    def test_zip_duplicate_scan_starts_without_file_selection(self):
        self.assertIn('private String mode = "ZIP copies";', self.cleaner)
        self.assertIn('if ("ZIP copies".equals(mode)) startScan(folderUri);', self.cleaner)
        self.assertIn('matches = findDuplicates(entries);', self.cleaner)
        self.assertNotIn('"Choose ZIP folder"', self.cleaner)
        self.assertIn('"Include another folder (optional)"', self.cleaner)
        self.assertIn('private void addZipFolderShortcut()', self.cleaner)

    def test_scan_covers_thousands_and_entire_app_download_history(self):
        self.assertIn('MAX_ITEMS = 3000', self.cleaner)
        self.assertIn('MAX_FOLDER_DEPTH = 10', self.cleaner)
        self.assertIn('setFilterByStatus(DownloadManager.STATUS_SUCCESSFUL)', self.cleaner)
        self.assertIn('while (cursor.moveToNext() && zips.size() < MAX_ITEMS)', self.cleaner)
        self.assertIn('enumerateTree(chosenFolder, selectedMode)', self.cleaner)

    def test_delete_keeps_confirmation_and_rechecks_content(self):
        self.assertIn('confirmSelection()', self.cleaner)
        self.assertIn('item.duplicateDigest.equals(contentDigest(item.uri))', self.cleaner)
        self.assertIn('Leave one file unchecked', self.cleaner)
        self.assertNotIn('MANAGE_EXTERNAL_STORAGE', self.cleaner)

    def test_version_bumped(self):
        self.assertIn('versionCode 80', self.gradle)
        self.assertIn('versionName "9.5.55"', self.gradle)

if __name__ == '__main__':
    unittest.main()
