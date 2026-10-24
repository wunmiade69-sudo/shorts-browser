"""Regression contracts for v9.5.35 video startup and persistent history clearing."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "android/app/src/main/java/com/shorts/downloader"


class V9534VideoStartupAndHistoryTests(unittest.TestCase):
    def read(self, name):
        return (JAVA / name).read_text(encoding="utf-8")

    def test_clearing_history_clears_all_stores_and_open_webview_stacks(self):
        main = self.read("MainActivity.java")
        self.assertIn('private void clearBrowserHistory()', main)
        self.assertIn('putString(KEY_HISTORY, "[]")', main)
        self.assertIn('tab.clearHistory()', main)
        self.assertIn("shorts-browser-recent-sites-v1", main)
        self.assertIn('clearhistory\".equals(action)', main)
        self.assertIn('clearBrowserHistory();', main)
        self.assertIn('dialog.dismiss();', main)

    def test_restoring_open_tabs_does_not_record_them_as_new_visits(self):
        main = self.read("MainActivity.java")
        self.assertIn("suppressRestoredTabHistory.add(tab)", main)
        self.assertIn("!suppressRestoredTabHistory.remove(source)", main)
        self.assertIn("loadingTabs.remove(source)", main)
        self.assertIn("suppressRestoredTabHistory.remove(source)", main)

    def test_video_editor_startup_is_lightweight_and_hardware_accelerated(self):
        video = self.read("VideoStudioActivity.java")
        manifest = (ROOT / "android/app/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
        self.assertNotIn("StudioUi.animateIn(this, content.getChildAt(i)", video)
        self.assertIn("StudioUi.add(content, status, this, 8);", video)
        self.assertIn('android:name=".VideoStudioActivity" android:exported="false" android:hardwareAccelerated="true"', manifest)
        self.assertIn("new StudioVideoPreview(this)", video)

    def test_release_version_matches_metadata(self):
        gradle = (ROOT / "android/app/build.gradle").read_text(encoding="utf-8")
        html = (ROOT / "android/app/src/main/assets/browser.html").read_text(encoding="utf-8")
        self.assertIn("versionCode 61", gradle)
        self.assertIn('versionName "9.5.36"', gradle)
        self.assertIn("Version 9.5.36", html)


if __name__ == "__main__":
    unittest.main()
