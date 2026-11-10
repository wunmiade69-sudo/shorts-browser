from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "android/app/src/main/assets"


class V9557SystemInsetLayoutTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.browser_css = (ASSETS / "browser.css").read_text(encoding="utf-8")
        cls.reading_css = (ASSETS / "reading/reading.css").read_text(encoding="utf-8")
        cls.reader_html = (ASSETS / "reading/index.html").read_text(encoding="utf-8")
        cls.bible_java = (ROOT / "android/app/src/main/java/com/shorts/downloader/BibleActivity.java").read_text(encoding="utf-8")
        cls.gradle = (ROOT / "android/app/build.gradle").read_text(encoding="utf-8")

    def test_release_identity_is_incremented_for_installable_layout_fix(self):
        self.assertIn('versionCode 82', self.gradle)
        self.assertIn('versionName "9.5.57"', self.gradle)
        self.assertIn('reading.css?v=9.5.57', self.reader_html)
        self.assertIn('reader.js?v=9.5.57', self.reader_html)

    def test_bottom_navigation_does_not_add_a_second_android_safe_area(self):
        tail = self.browser_css[self.browser_css.rfind("/* v9.5.57") :]
        self.assertIn("body{padding-bottom:62px}", tail)
        self.assertIn("body.search-view{padding-bottom:0}", tail)
        self.assertIn(".bottom-nav{padding:3px 8px;min-height:0}", tail)
        self.assertIn(".bottom-item{min-height:43px;padding:3px 0;gap:2px}", tail)
        self.assertNotIn("env(safe-area-inset-bottom)", tail)

    def test_reader_header_and_footer_use_native_window_insets(self):
        tail = self.reading_css[self.reading_css.rfind("/* v9.5.57") :]
        self.assertIn("--native-safe-top:0px", tail)
        self.assertIn("--native-safe-bottom:0px", tail)
        self.assertIn("height:calc(72px + var(--native-safe-top))", tail)
        self.assertIn("padding:calc(8px + var(--native-safe-top)) 16px 8px", tail)
        self.assertIn("padding-bottom:calc(24px + var(--native-safe-bottom))", tail)

    def test_bible_activity_converts_android_insets_to_css_dp(self):
        self.assertIn("ViewCompat.setOnApplyWindowInsetsListener(reader", self.bible_java)
        self.assertIn("WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()", self.bible_java)
        self.assertIn("safe.top / density", self.bible_java)
        self.assertIn("safe.bottom / density", self.bible_java)
        self.assertIn("view.setPadding(0, 0, 0, 0)", self.bible_java)
        self.assertIn("--native-safe-top", self.bible_java)
        self.assertIn("--native-safe-bottom", self.bible_java)
        self.assertIn("applyReaderSafeAreaCss();", self.bible_java)

    def test_reader_handles_rotation_and_page_reload(self):
        self.assertIn("ViewCompat.requestApplyInsets(reader)", self.bible_java)
        self.assertIn("onPageFinished(WebView view, String url)", self.bible_java)


if __name__ == "__main__":
    unittest.main()
