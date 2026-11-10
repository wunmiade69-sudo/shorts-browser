"""v9.5 screen contracts; offline checks cannot substitute for an APK compile."""
from pathlib import Path
from html.parser import HTMLParser
import re
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'android/app/src/main/assets'
JAVA = ROOT / 'android/app/src/main/java/com/shorts/downloader'
RES = ROOT / 'android/app/src/main/res'


class HtmlReader(HTMLParser):
    def __init__(self):
        super().__init__()
        self.ids = []
        self.links = []
        self.nav_items = 0

    def handle_starttag(self, tag, attrs):
        d = dict(attrs)
        if d.get('id'):
            self.ids.append(d['id'])
        if tag == 'a':
            self.links.append(d.get('href', ''))
        if tag == 'button' and 'bottom-item' in d.get('class', '').split():
            self.nav_items += 1


class VisualUpgradeTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.html = (ASSETS / 'browser.html').read_text()
        cls.css = (ASSETS / 'browser.css').read_text()
        cls.js = (ASSETS / 'browser.js').read_text()
        cls.main = (JAVA / 'MainActivity.java').read_text()
        cls.parser = HtmlReader()
        cls.parser.feed(cls.html)

    def test_release_version_and_cache_key_consistent(self):
        gradle = (ROOT / 'android/app/build.gradle').read_text()
        self.assertIn('versionCode 72', gradle)
        self.assertIn('versionName "9.5.47"', gradle)
        self.assertIn('Version 9.5.47', self.html)
        self.assertIn('browser.css?v=9.5.47', self.html)
        self.assertIn('browser.js?v=9.5.47', self.html)

    def test_design_palette(self):
        for token in ('--bg:#0f1115', '--surface:#171b22', '--brand:#d4a84f',
                      '--brand-2:#e7c774', '--teal:#4fa3a5', '--text:#f5f7fa'):
            self.assertIn(token, self.css)
        self.assertIn('[data-theme="light"]', self.css)
        self.assertIn('prefers-reduced-motion:reduce', self.css)

    def test_home_has_single_route_per_tool(self):
        for href in ('shorts://library?section=downloads', 'shorts://library?section=music',
                     'shorts://library?section=videos', 'shorts://cleaner',
                     'shorts://private', 'shorts://searchscreen'):
            self.assertIn(href, self.parser.links)
        self.assertEqual(self.parser.nav_items, 4)
        self.assertEqual(len(self.parser.ids), len(set(self.parser.ids)))

    def test_home_search_opens_dedicated_search_destination(self):
        self.assertIn('id="searchPanel"', self.html)
        self.assertIn('id="searchForm"', self.html)
        self.assertIn('id="searchQuery"', self.html)
        self.assertIn('id="recentSearches"', self.html)
        self.assertIn("shorts://search?q=", self.js)
        self.assertIn("shorts://screen?view=search", self.js)
        self.assertIn('"searchscreen".equals(action)', self.main)
        self.assertIn('window.ShortsBrowser.showSearchPanel(true,true)', self.main)
        self.assertIn('setSearchScreenVisible("search".equals(view))', self.main)

    def test_download_navigation_preserves_library_screen(self):
        self.assertIn('data-action="open-downloads"', self.html)
        self.assertIn('shorts://library?section=downloads', self.js)
        self.assertIn('new Intent(this, LibraryActivity.class)', self.main)
        self.assertIn('intent.putExtra("section", section)', self.main)
        self.assertNotIn('new Intent(this, DownloadActivity.class)', self.main)

    def test_guide_has_six_steps_and_can_be_reopened(self):
        for element in ('guideOverlay', 'guideTitle', 'guideDescription', 'guideNext',
                        'guideClose', 'guideSkip', 'helpButton'):
            self.assertEqual(self.html.count('id="' + element + '"'), 1)
        for title in ('Browse and search', 'Download files', 'Organize your library', 'Send and receive', 'Read the KJV Bible', 'Read the Quran', 'Keep church and study notes', 'Protect your private files'):
            self.assertIn(title, self.js)
        self.assertIn('localStorage.setItem(GUIDE_KEY', self.js)
        self.assertIn("$('#helpButton').addEventListener('click', openGuide)", self.js)
        self.assertIn('aria-modal="true"', self.html)

    def test_guide_is_optional_without_logins(self):
        self.assertIn('guideSkip', self.html)
        self.assertIn('hasCompletedGuide', self.js)
        self.assertNotIn('sign in to continue', self.html.lower())
        self.assertNotIn('create account', self.html.lower())

    def test_splash_drawable_is_branded_and_wired(self):
        splash = RES / 'drawable/splash_background.xml'
        root = ET.parse(splash).getroot()
        self.assertEqual('layer-list', root.tag)
        self.assertIn('@drawable/ic_launcher', splash.read_text())
        style = (RES / 'values/styles.xml').read_text()
        self.assertIn('@drawable/splash_background', style)
        icon = (RES / 'drawable/ic_launcher.xml').read_text()
        ET.fromstring(icon)
        self.assertIn('#0F1115', icon)
        self.assertIn('#D4A84F', icon)

    def test_original_media_and_cleaner_features_preserved(self):
        library = (JAVA / 'LibraryActivity.java').read_text()
        cleaner = (JAVA / 'StorageCleanerActivity.java').read_text()
        music = (JAVA / 'MusicPlayerActivity.java').read_text()
        for text in ('renderDownloads(', 'MusicPlaybackService', 'miniPlayer'):
            self.assertIn(text, library)
        self.assertIn('confirmSelection()', cleaner)
        self.assertIn('MediaStore.createTrashRequest', cleaner)
        self.assertIn('play.setBackground(shape(GOLD', music)

    def test_download_cards_have_real_status_and_progress(self):
        library = (JAVA / 'LibraryActivity.java').read_text()
        for term in ('addTrackedDownload(manager, item)',
                     'DownloadManager.STATUS_RUNNING', 'DownloadManager.STATUS_PAUSED',
                     'progressBarStyleHorizontal', 'row.bar.setIndeterminate(progress < 0',
                     'row.bar.setProgress(progress)', 'showDownloadActions(manager, item, model.state, model.detail)'):
            self.assertIn(term, library)

    def test_guide_keyboard_focus_and_touch_targets(self):
        self.assertIn("event.key === 'Escape'", self.js)
        self.assertIn("event.key === 'Tab'", self.js)
        self.assertIn("classList.add('guide-open')", self.js)
        self.assertIn('.help-trigger{min-height:44px}', self.css)
        self.assertIn('.guide-close{min-width:44px', self.css)

    def test_no_new_permissions_or_node_runtime(self):
        manifest = (ROOT / 'android/app/src/main/AndroidManifest.xml').read_text()
        self.assertNotIn('MANAGE_EXTERNAL_STORAGE', manifest)
        ET.fromstring(manifest)
        self.assertFalse((ROOT / 'package.json').exists())
        self.assertFalse((ROOT / 'node_modules').exists())
        workflow = (ROOT / '.github/workflows/android.yml').read_text().lower()
        self.assertNotIn('npm install', workflow)


if __name__ == '__main__':
    unittest.main()
