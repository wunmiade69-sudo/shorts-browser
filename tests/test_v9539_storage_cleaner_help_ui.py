"""v9.5.39 Storage Cleaner declutter and in-app help source contracts."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "android/app/src/main/java/com/shorts/downloader/StorageCleanerActivity.java"

class CleanerHelpUiTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.source = SRC.read_text()
        cls.gradle = (ROOT / "android/app/build.gradle").read_text()

    def test_modes_use_one_compact_selector_instead_of_a_chip_grid(self):
        self.assertIn('modePicker = text("", 13, TEXT, true)', self.source)
        self.assertIn('setItems(labels, (dialog, which) -> changeMode(choices[which]))', self.source)
        self.assertNotIn('GridLayout chips', self.source)
        self.assertIn('private final String[] choices', self.source)

    def test_explanations_live_on_in_app_help_page(self):
        self.assertIn('Storage Cleaner Help', self.source)
        self.assertIn('private void openHelp()', self.source)
        self.assertIn('private void closeHelp()', self.source)
        for heading in ('Junk review', 'ZIP duplicates', 'App cache', 'Trash & undo', 'Scan limits and privacy'):
            self.assertIn('addHelpSection("' + heading + '"', self.source)

    def test_help_hides_controls_and_restores_current_view(self):
        self.assertIn('storageOverviewView.setVisibility(View.GONE)', self.source)
        self.assertIn('modePicker.setVisibility(View.GONE)', self.source)
        self.assertIn('bottomDock.setVisibility(View.GONE)', self.source)
        self.assertIn('if (helpWasScanning)', self.source)
        self.assertIn('else if (helpWasResults)', self.source)

    def test_zip_scan_still_starts_automatically_and_version_is_bumped(self):
        self.assertIn('if ("ZIP copies".equals(mode)) startScan(folderUri);', self.source)
        self.assertIn('versionName "9.5.56"', self.gradle)
        self.assertIn('versionCode 81', self.gradle)

if __name__ == "__main__":
    unittest.main()
