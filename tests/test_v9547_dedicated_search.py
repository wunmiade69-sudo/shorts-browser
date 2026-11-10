"""Dedicated search destination and home/browser separation for v9.5.50."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'android/app/src/main/assets'
JAVA = ROOT / 'android/app/src/main/java/com/shorts/downloader'


class DedicatedSearchTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.html = (ASSETS / 'browser.html').read_text(encoding='utf-8')
        cls.css = (ASSETS / 'browser.css').read_text(encoding='utf-8')
        cls.js = (ASSETS / 'browser.js').read_text(encoding='utf-8')
        cls.main = (JAVA / 'MainActivity.java').read_text(encoding='utf-8')

    def test_home_has_no_always_visible_search_toolbar(self):
        self.assertIn('shorts://searchscreen', self.html)
        self.assertIn('browserBar.setVisibility(View.GONE)', self.main)
        self.assertIn('setBrowserChromeVisible(!appPage)', self.main)
        self.assertIn('setBrowserChromeVisible(false);', self.main)

    def test_search_has_its_own_page_and_back_to_home(self):
        for item in ('id="searchPanel"', 'id="searchBack"', 'id="searchForm"',
                     'id="searchQuery"', 'id="recentSearches"', 'id="clearSearches"'):
            self.assertIn(item, self.html)
        self.assertIn('function showSearchPanel(', self.js)
        self.assertIn('function backToHome()', self.js)
        self.assertIn("$('#searchBack').addEventListener('click', backToHome)", self.js)

    def test_recent_searches_are_persisted_locally_and_limited(self):
        self.assertIn('shorts-browser-search-history-v1', self.js)
        self.assertIn('localStorage.setItem(SEARCH_HISTORY_KEY', self.js)
        self.assertIn('.slice(0, 12)', self.js)
        self.assertIn('localStorage.removeItem(SEARCH_HISTORY_KEY)', self.js)

    def test_search_uses_existing_native_search_engine(self):
        self.assertIn("location.href = 'shorts://search?q='", self.js)
        self.assertIn('buildSearchUrl(query, engine)', self.main)
        self.assertIn('query.matches("(?i)^https?://.*")', self.main)
        self.assertIn('knownAppDomain(destination)', self.main)
        self.assertIn('selectedSearchEngine()', self.main)

    def test_android_back_returns_from_search_to_home(self):
        self.assertIn('OnBackInvokedDispatcher.PRIORITY_DEFAULT', self.main)
        self.assertIn('boolean needsAppBack = searchScreenVisible', self.main)
        self.assertIn('if (webView != null && webView.canGoBack()) { webView.goBack(); return; }', self.main)
        self.assertIn('if (searchScreenVisible) {', self.main)
        self.assertIn('private void handleBackNavigation()', self.main)
        self.assertIn('window.ShortsBrowser.backToHome()', self.main)

    def test_search_page_hides_bottom_navigation_and_uses_responsive_width(self):
        self.assertIn('body.search-view .bottom-nav{display:none!important}', self.css)
        self.assertIn('max-width:1040px', self.css)
        self.assertIn('body.search-view .brand-row', self.css)

    def test_release_version_bumped_without_changing_application_id(self):
        gradle = (ROOT / 'android/app/build.gradle').read_text()
        self.assertIn('applicationId "com.shorts.downloader"', gradle)
        self.assertIn('versionCode 79', gradle)
        self.assertIn('versionName "9.5.54"', gradle)
        self.assertIn('browser.css?v=9.5.54', self.html)
        self.assertIn('browser.js?v=9.5.54', self.html)


if __name__ == '__main__':
    unittest.main()
