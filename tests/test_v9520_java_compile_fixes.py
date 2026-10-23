"""Regression checks for Java compiler fixes in the consolidated v9.5.23 source."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "android/app/src/main/java/com/shorts/downloader"


class JavaCompilationFixTests(unittest.TestCase):
    def test_webstorage_origin_keys_are_converted_safely(self):
        source = (JAVA / "MainActivity.java").read_text()
        self.assertIn("for (Object originKey : origins.keySet())", source)
        self.assertIn("String.valueOf(originKey)", source)
        self.assertNotIn("for (String origin : origins.keySet())", source)

    def test_backup_export_local_does_not_shadow_activity_result_parameter(self):
        source = (JAVA / "BibleActivity.java").read_text()
        self.assertIn("final String exportError=error;", source)
        self.assertNotIn("final String result=error;", source)

    def test_duplicate_bible_screen_is_removed(self):
        self.assertFalse((ROOT / "android/app/src/main/assets/bible/index.html").exists())


if __name__ == "__main__":
    unittest.main()
