"""Source and asset contracts for the v9.5.57 browser UI cleanup.

Covers hidden scroll tracks, compact settings typography/spacing, knob-style
switches without On/Off labels, official shortcut brand logos, and the removal
of web history from the home page. Native Android visuals still need an APK run.
"""
from pathlib import Path
import re
import struct
import unittest

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "android/app/src/main/assets"
SRC = ROOT / "android/app/src/main/java/com/shorts/downloader"
BRANDS = ASSETS / "brands"
BRAND_FILES = ("google", "youtube", "wikipedia", "drive", "facebook")


class BrowserUiCleanupTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.html = (ASSETS / "browser.html").read_text(encoding="utf-8")
        cls.css = (ASSETS / "browser.css").read_text(encoding="utf-8")
        cls.js = (ASSETS / "browser.js").read_text(encoding="utf-8")
        cls.main = (SRC / "MainActivity.java").read_text(encoding="utf-8")
        cls.private = (SRC / "PrivateBrowserActivity.java").read_text(encoding="utf-8")
        cls.polish = cls.css.split("/* Final UI polish:", 1)[1]

    def test_webviews_disable_native_vertical_and_horizontal_scrollbars(self):
        main_webview = self.main.split("private WebView createConfiguredWebView()", 1)[1].split(
            "// A visible tab gets important renderer priority", 1)[0]
        self.assertIn("view.setVerticalScrollBarEnabled(false);", main_webview)
        self.assertIn("view.setHorizontalScrollBarEnabled(false);", main_webview)
        self.assertIn("view.setScrollbarFadingEnabled(true);", main_webview)
        self.assertIn("view.setOverScrollMode(View.OVER_SCROLL_NEVER);", main_webview)

        private_webview = self.private.split("browser = new WebView(this);", 1)[1].split(
            "WebSettings settings", 1)[0]
        self.assertIn("browser.setVerticalScrollBarEnabled(false);", private_webview)
        self.assertIn("browser.setHorizontalScrollBarEnabled(false);", private_webview)
        self.assertIn("browser.setScrollbarFadingEnabled(true);", private_webview)
        self.assertIn("browser.setOverScrollMode(android.view.View.OVER_SCROLL_NEVER);", private_webview)

    def test_css_hides_scrollbars_and_side_overflow(self):
        self.assertIn("html,body{scrollbar-width:none;-ms-overflow-style:none;overflow-x:hidden}", self.polish)
        self.assertIn("html::-webkit-scrollbar,body::-webkit-scrollbar{width:0!important;height:0!important;display:none!important}", self.polish)
        self.assertIn("body{overflow-x:clip}", self.polish)

    def test_shortcuts_use_bundled_brand_logo_images(self):
        shortcuts = re.findall(r'<a class="shortcut"[^>]*>.*?</a>', self.html, re.S)
        self.assertEqual(5, len(shortcuts))
        for name in BRAND_FILES:
            self.assertIn(f'src="brands/{name}.png"', self.html)
        self.assertEqual(5, self.html.count('class="shortcut-logo"'))
        for placeholder in (">G</span>", ">▶</span>", ">W</span>", ">▰</span>", ">f</span>"):
            self.assertNotIn(placeholder, self.html)

    def test_brand_logos_are_official_192px_transparent_pngs_with_sources(self):
        sources = (BRANDS / "SOURCES.txt").read_text(encoding="utf-8")
        for name in BRAND_FILES:
            path = BRANDS / f"{name}.png"
            self.assertTrue(path.is_file(), path)
            data = path.read_bytes()
            self.assertEqual(b"\x89PNG\r\n\x1a\n", data[:8], name)
            width, height = struct.unpack(">II", data[16:24])
            self.assertEqual((192, 192), (width, height), name)
            self.assertEqual(6, data[25], f"{name} should be RGBA (color type 6)")
            self.assertIn(f"{name}.png", sources)
        self.assertIn("upload.wikimedia.org/wikipedia/commons", sources)

    def test_home_page_omits_recent_web_history(self):
        for token in ("recentSitesSection", "recentSites", "clearRecentSites", "Recently visited"):
            self.assertNotIn(token, self.html)
        for token in ("$('#recentSites')", "$('#clearRecentSites')", "recent-item"):
            self.assertNotIn(token, self.js)
        # Recents storage remains available only for search suggestions.
        self.assertIn("getRecents()", self.js)
        self.assertIn("function saveRecent", self.js)

    def test_settings_typography_is_compact_and_cards_have_room(self):
        for rule in (
                "#mePanel .settings-heading h1{font-size:23px",
                "#mePanel .settings-card h2{font-size:15px",
                "#mePanel .settings-card>p{font-size:12px",
                "#mePanel .settings-card{padding:16px;margin:0 0 14px",
                "#mePanel .setting-row{min-height:50px;font-size:12px}",
                "#mePanel .settings-link{min-height:50px;font-size:12px",
                "#mePanel .privacy-shield-copy h2{font-size:15px!important",
                "#mePanel .privacy-toggle-row>span{flex:1;min-width:0}",
                "#mePanel .privacy-toggle-row b{font-size:12px}"):
            self.assertIn(rule, self.polish)

    def test_setting_switches_show_knobs_instead_of_on_off_words(self):
        self.assertIsNone(re.search(r"content\s*:\s*['\"](?:On|Off)['\"]", self.css))
        self.assertIn(":checked::before{content:\"\";transform:translateX(20px)", self.css)
        self.assertIn("width:49px;height:29px", self.css)
        self.assertIn("appearance:none;-webkit-appearance:none;position:relative", self.css)
        self.assertIn("color:transparent", self.css)
        # Privacy toggle keeps its accessible checkbox styling.
        self.assertIn('class="privacy-toggle"', self.html)

    def test_release_identity_and_cache_busting_are_unchanged(self):
        gradle = (ROOT / "android/app/build.gradle").read_text(encoding="utf-8")
        self.assertIn("versionCode 82", gradle)
        self.assertIn('versionName "9.5.57"', gradle)
        self.assertIn("Version 9.5.57", self.html)
        self.assertIn("browser.css?v=9.5.57", self.html)
        self.assertIn("browser.js?v=9.5.57", self.html)


if __name__ == "__main__":
    unittest.main()
