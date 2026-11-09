import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT / 'android/app/src/main/java/com/shorts/downloader/MainActivity.java'


class BuildHotfixTests(unittest.TestCase):
    def test_download_category_tabs_have_no_undeclared_currenttype_reference(self):
        source = MAIN.read_text(encoding='utf-8')
        self.assertNotIn('currentType[0]', source,
                         'Undefined currentType variable breaks Gradle Java compilation')
        self.assertIn('for (String category : new String[]{"All", "Videos", "Music", "Files"})', source)

    def test_switching_download_categories_clears_hidden_selections(self):
        source = MAIN.read_text(encoding='utf-8')
        selector = source[source.index('private void showDownloadSelectionSheet('):
                          source.index('private ', source.index('private void showDownloadSelectionSheet(') + 35)]
        self.assertRegex(selector, re.compile(
            r'for \(CheckBox row : filteredRows\) row\.setChecked\(false\);'
        ))


if __name__ == '__main__':
    unittest.main()
