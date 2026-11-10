from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT / "android/app/src/main/java/com/shorts/downloader/MainActivity.java"
GRADLE = ROOT / "android/app/build.gradle"
HTML = ROOT / "android/app/src/main/assets/browser.html"

class ReaderModeReleaseTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.java = MAIN.read_text(encoding="utf-8")
        cls.gradle = GRADLE.read_text(encoding="utf-8")
        cls.html = HTML.read_text(encoding="utf-8")

    def test_reader_mode_is_user_triggered_from_browser_menu(self):
        self.assertIn('"Reader mode"', self.java)
        self.assertIn('case 12: toggleReaderMode(); break;', self.java)
        self.assertIn('private void toggleReaderMode()', self.java)

    def test_reader_overlay_uses_safe_text_nodes_and_shadow_dom(self):
        self.assertIn("attachShadow({mode: 'open'})", self.java)
        self.assertIn('element.textContent = block.text', self.java)
        self.assertNotIn('innerHTML = block.text', self.java)

    def test_reader_mode_is_local_and_has_back_close_path(self):
        self.assertIn('Reader mode closed.', self.java)
        self.assertIn("__shorts_reader_host", self.java)
        self.assertIn('readerModeTabs.contains(webView)', self.java)
        self.assertIn('readerModeTabs.remove(source)', self.java)
        self.assertNotIn('fetch(', self.java[self.java.find('READER_MODE_SCRIPT'):self.java.find('private WebViewAssetLoader')])

    def test_release_identity_and_app_package_are_unchanged(self):
        self.assertIn('versionCode 79', self.gradle)
        self.assertIn('versionName "9.5.54"', self.gradle)
        self.assertIn('applicationId "com.shorts.downloader"', self.gradle)
        self.assertIn('Version 9.5.54', self.html)

if __name__ == "__main__":
    unittest.main()
