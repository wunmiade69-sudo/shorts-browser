"""Regression tests for v9.5.11 compact search, navigation and stable test signing."""
import unittest
from pathlib import Path
import xml.etree.ElementTree as ET
ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT/'android/app/src/main/java/com/shorts/downloader'

class NavigationSigningTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.main = (SRC/'MainActivity.java').read_text()
        cls.library = (SRC/'LibraryActivity.java').read_text()
        cls.updates = (SRC/'UpdateActivity.java').read_text()
        cls.gradle = (ROOT/'android/app/build.gradle').read_text()
        cls.workflow = (ROOT/'.github/workflows/android.yml').read_text()

    def test_compact_library_search_from_header(self):
        self.assertIn('searchButton.setImageResource(R.drawable.ic_nav_search)', self.library)
        self.assertIn('searchButton.setOnClickListener(v -> toggleFileSearch())', self.library)
        self.assertIn('searchRow.setVisibility(View.GONE)', self.library)
        self.assertIn('fileSearch.requestFocus()', self.library)
        self.assertIn('closeFileSearch()', self.library)
        self.assertNotIn('fileSearch.setHint("Find a file by name")', self.library)

    def test_vector_search_icon(self):
        xml = ROOT/'android/app/src/main/res/drawable/ic_nav_search.xml'
        self.assertEqual('vector', ET.parse(xml).getroot().tag)

    def test_home_and_forward_visible_on_small_phone(self):
        self.assertIn('/ getResources().getDisplayMetrics().density < 420f', self.main)
        self.assertIn('navigationHost = navStrip', self.main)
        self.assertIn('R.drawable.ic_nav_home, "Browser home", false, this::goHome', self.main)
        self.assertIn('R.drawable.ic_nav_forward, "Forward"', self.main)
        self.assertIn('canGoForward()) webView.goForward()', self.main)

    def test_tabs_counter_updates_for_lifecycle(self):
        self.assertIn('private void updateTabCountBadge()', self.main)
        self.assertIn('tabCountBadge.setText(Integer.toString(count))', self.main)
        for method in ('private void closeTabAt(int index)', 'private void closeAllTabs()', 'private WebView createBlankBrowserTab()', 'private void restoreSavedTabs()'):
            body = self.main.split(method, 1)[1].split('\n    private ',1)[0]
            self.assertIn('updateTabCountBadge()', body, method)

    def test_individual_tab_has_close_button(self):
        self.assertIn('closeThis.setContentDescription("Close tab " + (i + 1))', self.main)
        self.assertIn('closeTabAt(which)', self.main)
        self.assertIn('if (index < activeTabIndex) nextIndex--', self.main)
        self.assertIn('if (webTabs.size() <= 1)', self.main)

    def test_versions_increment_without_node(self):
        self.assertIn('versionCode 36', self.gradle)
        self.assertIn('versionName "9.5.11"', self.gradle)
        self.assertNotIn('node ', self.workflow.lower())

    def test_test_key_is_separate_from_release_key(self):
        self.assertIn('signingConfigs.stableTest', self.gradle)
        self.assertIn('signingConfigs.production', self.gradle)
        self.assertIn('SHORTS_DEBUG_KEYSTORE_FILE', self.gradle)
        self.assertIn('SHORTS_KEYSTORE_FILE', self.gradle)
        self.assertIn('if [ "$configured" -eq 4 ]', self.workflow)
        self.assertIn('Prepare stable test APK signing', self.workflow)
        self.assertIn('rm -f "$RUNNER_TEMP/shorts-stable-test.p12"', self.workflow)
        self.assertNotIn('shorts-release.jks', self.gradle)

    def test_updater_explains_debug_release_incompatibility(self):
        self.assertIn('isTestBuild()', self.updates)
        self.assertIn('Open GitHub test builds', self.updates)
        self.assertIn('public signed-release APKs', (ROOT/'V9_5_4_NAVIGATION_UPDATE_FIXES.md').read_text())
        self.assertIn('Release APKs normally use a different signing key', self.updates)
        self.assertIn('main.postDelayed(this, 1800)', self.updates)
        self.assertIn('onPause()', self.updates)

    def test_release_publication_requires_persistent_key(self):
        for phrase in ('Build signed update APK','SHORTS_RELEASE_CERT_SHA256','Publish tagged signed update'):
            self.assertIn(phrase, self.workflow)

if __name__ == '__main__': unittest.main()
