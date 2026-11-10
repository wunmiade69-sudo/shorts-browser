"""Regression tests for Android WebStorage raw-Map Java compilation compatibility."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
MAIN = (ROOT / "android/app/src/main/java/com/shorts/downloader/MainActivity.java").read_text()


class WebStorageRawMapCompileFixTests(unittest.TestCase):
    def test_origin_values_are_read_as_object_and_checked_before_cast(self):
        self.assertIn("Object rawItem = origins == null ? null : origins.get(origin);", MAIN)
        self.assertIn("rawItem instanceof WebStorage.Origin", MAIN)
        self.assertIn("Object rawDetail = origins.get(savedOrigin);", MAIN)
        self.assertIn("rawDetail instanceof WebStorage.Origin", MAIN)
        self.assertNotRegex(MAIN, r"WebStorage\.Origin\s+\w+\s*=\s*origins\.get\(")

    def test_origin_keys_are_checked_before_string_use(self):
        self.assertIn("for (Object rawCandidate : origins.keySet())", MAIN)
        self.assertIn("rawCandidate instanceof String", MAIN)
        self.assertNotRegex(MAIN, r"for\s*\(\s*String\s+\w+\s*:\s*origins\.keySet\(\)")

    def test_site_manager_still_uses_origin_scoped_delete_only(self):
        self.assertIn("WebStorage.getInstance().deleteOrigin(origin)", MAIN)
        self.assertIn("WebStorage.getInstance().deleteOrigin(savedOrigin)", MAIN)
        self.assertNotIn("WebStorage.getInstance().deleteAllData()", MAIN)


if __name__ == "__main__":
    unittest.main()
