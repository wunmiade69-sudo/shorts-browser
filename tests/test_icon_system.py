"""Regression checks for consistent offline SVG/native-vector navigation visuals."""
from pathlib import Path
import re
import unittest
import xml.etree.ElementTree as ET
from html.parser import HTMLParser

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'android/app/src/main/assets'
DRAWABLES = ROOT / 'android/app/src/main/res/drawable'
MAIN = ROOT / 'android/app/src/main/java/com/shorts/downloader/MainActivity.java'


class SymbolCollector(HTMLParser):
    def __init__(self):
        super().__init__()
        self.symbols = set()
        self.references = []
    def handle_starttag(self, tag, attributes):
        attrs = dict(attributes)
        if tag == 'symbol':
            self.symbols.add(attrs.get('id'))
        if tag == 'use':
            self.references.append(attrs.get('href'))


class IconSystemTests(unittest.TestCase):
    def test_svg_sprite_has_no_unresolved_references(self):
        parser = SymbolCollector()
        parser.feed((ASSETS / 'browser.html').read_text())
        self.assertGreaterEqual(len(parser.symbols), 10)
        self.assertTrue(parser.references)
        for reference in parser.references:
            with self.subTest(reference=reference):
                self.assertTrue(reference and reference.startswith('#icon-'))
                self.assertIn(reference[1:], parser.symbols)

    def test_android_navigation_vectors_are_valid_drawables(self):
        ns = {'a': 'http://schemas.android.com/apk/res/android'}
        for key in ('back', 'home', 'download', 'tabs', 'menu', 'forward', 'refresh'):
            path = DRAWABLES / f'ic_nav_{key}.xml'
            with self.subTest(icon=key):
                xml = ET.parse(path).getroot()
                self.assertEqual('vector', xml.tag)
                self.assertGreaterEqual(len(xml.findall('path')), 1)
                self.assertEqual('24', xml.attrib[f"{{{ns['a']}}}viewportWidth"])
                self.assertEqual('24', xml.attrib[f"{{{ns['a']}}}viewportHeight"])
                for shape in xml.findall('path'):
                    self.assertTrue(shape.attrib.get(f"{{{ns['a']}}}pathData"))

    def test_browser_toolbar_has_touch_targets_and_menu_navigation(self):
        src = MAIN.read_text()
        self.assertIn('new LinearLayout.LayoutParams(dp(44), dp(44))', src)
        self.assertIn('setContentDescription(description)', src)
        self.assertIn('RippleDrawable', src)
        for icon in ('ic_nav_back', 'ic_nav_download', 'ic_nav_tabs', 'ic_nav_menu'):
            self.assertIn('R.drawable.' + icon, src)
        self.assertIn('case 1: if (webView != null && webView.canGoForward())', src)
        self.assertIn('case 2: if (webView != null) webView.reload()', src)

    def test_drawer_is_selection_only_with_unchanged_download_manager(self):
        src = MAIN.read_text()
        self.assertIn('showDownloadSelectionSheet(current, scannedUrl, found)', src)
        self.assertIn('selectAll.setOnCheckedChangeListener', src)
        self.assertIn('download.setEnabled(count > 0)', src)
        self.assertIn('pageUrl.equals(source.getUrl())', src)
        self.assertIn('enqueueBrowserDownload(entries.get(i).url', src)
        self.assertIn('DownloadStore.add(this, id, name, url, userAgent, mimeType, referer)', src)
        self.assertNotIn('yt-dlp', src.lower())

    def test_theme_icon_uses_svg_and_updates_accessibility(self):
        html = (ASSETS / 'browser.html').read_text()
        js = (ASSETS / 'browser.js').read_text()
        self.assertIn('id="themeSettingsButton"', html)
        self.assertNotIn('id="themeButton"', html)
        self.assertEqual(1, html.count('id="themeSettingsButton"'))
        self.assertIn('setThemeIcon(theme)', js)
        self.assertIn('setThemeIcon(next)', js)
        self.assertIn('aria-label', js)

if __name__ == '__main__':
    unittest.main()
