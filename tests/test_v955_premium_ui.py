"""UI contracts for v9.5.12: compact browser, native Settings isolation and player polish.

These are source-level checks; they cannot replace APK/device interaction testing.
"""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / 'android/app/src/main/java/com/shorts/downloader'
ASSETS = ROOT / 'android/app/src/main/assets'


class PremiumUiTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.main = (SRC / 'MainActivity.java').read_text()
        cls.video = (SRC / 'VideoPlayerActivity.java').read_text()
        cls.library = (SRC / 'LibraryActivity.java').read_text()
        cls.html = (ASSETS / 'browser.html').read_text()
        cls.css = (ASSETS / 'browser.css').read_text()
        cls.js = (ASSETS / 'browser.js').read_text()

    def test_screen_toggle_hides_both_native_chrome_rows(self):
        for required in ('"screen".equals(action)', 'settingsOpenInTabs.put(webView, "settings".equals(view))',
                         'setSearchScreenVisible("search".equals(view))',
                         'setBrowserChromeVisible(false)',
                         'browserBar.setVisibility(state)',
                         'navigationHost.setVisibility(state)'):
            self.assertIn(required, self.main)
        self.assertIn("'shorts://screen?view='", self.js)
        self.assertIn("document.body.classList.toggle('settings-view', settings)", self.js)
        self.assertIn('body.settings-view .brand-row{display:none}', self.css)

    def test_browser_returning_home_or_external_web_restores_chrome(self):
        self.assertIn('settingsOpenInTabs.remove(webView);', self.main)
        self.assertIn('settingsOpenInTabs.remove(source);', self.main)
        self.assertIn('settingsOpenInTabs.remove(closing);', self.main)
        self.assertIn('boolean appPage = isTrustedAppPage(webView.getUrl())', self.main)
        self.assertIn('setBrowserChromeVisible(!appPage)', self.main)
        self.assertIn('setSearchScreenVisible(false)', self.main)

    def test_toolbar_and_badge_use_smaller_dimensions(self):
        self.assertIn('new LinearLayout.LayoutParams(-1, dp(44))', self.main)
        self.assertIn('new LinearLayout.LayoutParams(dp(44), dp(44))', self.main)
        self.assertIn('new FrameLayout.LayoutParams(dp(16), dp(16)', self.main)
        self.assertIn('tabCountBadge.setTextSize(9)', self.main)

    def test_settings_and_home_have_distinct_title_layouts(self):
        self.assertIn('class="page-heading settings-heading"', self.html)
        self.assertIn('class="hero-search compact-search"', self.html)
        self.assertNotIn('class="hero-hint"', self.html)

    def test_library_does_not_embed_download_manager_as_a_category(self):
        self.assertNotIn('{"downloads", "Downloads"}', self.library)
        self.assertIn('"downloads".equals(section) ? View.GONE : View.VISIBLE', self.library)
        self.assertIn('renderDownloads();', self.library)

    def test_video_header_dock_and_lock_control(self):
        for required in ('controls.setBackground(outlined(', 'header.setBackground(outlined(',
                         'lockAction = controlButton("Lock"',
                         'lockButton.setVisibility(View.GONE)',
                         'lockButton.setVisibility(screenLocked ? View.VISIBLE : View.GONE)',
                         'subtitle.setOnClickListener', 'pip.setOnClickListener',
                         'progress.setOnSeekBarChangeListener', 'scheduleHide();'):
            self.assertIn(required, self.video)
        self.assertNotIn('else if (portraitControls) visible = true', self.video)

    def test_version_and_cache_strings(self):
        gradle = (ROOT / 'android/app/build.gradle').read_text()
        self.assertIn('versionCode 81', gradle)
        self.assertIn('versionName "9.5.56"', gradle)
        self.assertIn('Version 9.5.56', self.html)
        self.assertIn('browser.js?v=9.5.56', self.html)
        self.assertIn('browser.css?v=9.5.56', self.html)


if __name__ == '__main__':
    unittest.main()
