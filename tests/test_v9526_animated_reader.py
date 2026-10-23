"""Regression checks for v9.5.26 animated reader usability and release metadata."""
from html.parser import HTMLParser
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'android/app/src/main/assets'

class IdCollector(HTMLParser):
    def __init__(self):
        super().__init__()
        self.ids = []
    def handle_starttag(self, tag, attrs):
        value = dict(attrs).get('id')
        if value:
            self.ids.append(value)

class AnimatedReaderTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.html = (ASSETS / 'reading/index.html').read_text(encoding='utf-8')
        cls.js = (ASSETS / 'reading/reader.js').read_text(encoding='utf-8')
        cls.css = (ASSETS / 'reading/reading.css').read_text(encoding='utf-8')
        cls.browser_css = (ASSETS / 'browser.css').read_text(encoding='utf-8')
        cls.games_css = (ASSETS / 'games/style.css').read_text(encoding='utf-8')
        cls.gradle = (ROOT / 'android/app/build.gradle').read_text(encoding='utf-8')

    def test_reading_html_ids_are_unique_and_all_reader_selectors_exist(self):
        parser = IdCollector(); parser.feed(self.html)
        self.assertEqual(len(parser.ids), len(set(parser.ids)))
        referenced = set(re.findall(r"\$\('([^']+)'\)", self.js))
        self.assertFalse(referenced - set(parser.ids), sorted(referenced - set(parser.ids)))

    def test_resume_reading_persists_locally_and_can_be_cleared(self):
        self.assertIn('id="continueCard"', self.html)
        self.assertIn('id="continueReading"', self.html)
        self.assertIn("lastRead:'shorts-reading-v1-last-read'", self.js)
        self.assertIn('function saveLastRead()', self.js)
        self.assertIn('function syncContinueCard()', self.js)
        self.assertIn('function clearLastRead()', self.js)
        self.assertIn("openSavedReading(last.key)", self.js)

    def test_find_in_reading_and_tap_to_highlight_are_wired(self):
        self.assertIn('id="verseSearch"', self.html)
        self.assertIn('id="verseSearchCount"', self.html)
        self.assertIn("highlights:'shorts-reading-v1-verse-highlights'", self.js)
        self.assertIn('function applyVerseSearch()', self.js)
        self.assertIn('function toggleVerseHighlight(p)', self.js)
        self.assertIn('function restoreVerseHighlights()', self.js)
        self.assertIn("p.addEventListener('keydown'", self.js)

    def test_theme_toggle_persists_and_animation_respects_reduced_motion(self):
        self.assertIn('id="readingThemeToggle"', self.html)
        self.assertIn("theme:'shorts-reading-v1-theme'", self.js)
        self.assertIn('function applyReaderTheme(theme, persist=true)', self.js)
        self.assertIn('prefers-reduced-motion:reduce', self.css)
        self.assertIn('prefers-reduced-motion:reduce', self.browser_css)
        self.assertIn('prefers-reduced-motion:reduce', self.games_css)
        self.assertIn('@keyframes verse-enter', self.css)
        self.assertIn('@keyframes game-tile-rise', self.games_css)

    def test_version_is_bumped_and_node_is_not_added(self):
        self.assertIn('versionCode 51', self.gradle)
        self.assertIn('versionName "9.5.26"', self.gradle)
        self.assertNotIn('package.json', [p.name for p in ROOT.rglob('package.json')])

if __name__ == '__main__':
    unittest.main()
