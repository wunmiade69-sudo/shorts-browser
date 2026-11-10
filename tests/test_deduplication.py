"""Guard against repeated navigation, duplicate search results, and unused UI controls."""
from pathlib import Path
from html.parser import HTMLParser
import re
import unittest

ROOT = Path(__file__).resolve().parents[1]
WEB = ROOT / 'android/app/src/main/assets'
JAVA = ROOT / 'android/app/src/main/java/com/shorts/downloader'

class UIAudit(HTMLParser):
    def __init__(self):
        super().__init__()
        self.ids=[]
        self.sections=[]
        self.links=[]
        self.symbols=[]
        self.uses=[]
    def handle_starttag(self, tag, attrs):
        a=dict(attrs)
        if a.get('id'): self.ids.append(a['id'])
        if tag=='symbol': self.symbols.append(a.get('id'))
        if tag=='use': self.uses.append(a.get('href'))
        if tag=='a' and a.get('href','').startswith('shorts://library?section='):
            self.links.append(a['href'])

class DeduplicationTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.html=(WEB/'browser.html').read_text()
        cls.js=(WEB/'browser.js').read_text()
        cls.css=(WEB/'browser.css').read_text()
        cls.lib=(JAVA/'LibraryActivity.java').read_text()
        cls.main=(JAVA/'MainActivity.java').read_text()
        cls.audit=UIAudit()
        cls.audit.feed(cls.html)

    def test_library_search_replaces_old_cards_before_rendering(self):
        method=self.lib.split('private void renderItemsOnly()',1)[1].split('private void renderAll()',1)[0]
        self.assertIn('content.removeAllViews();',method)
        self.assertLess(method.index('content.removeAllViews();'), method.index('renderFolder(currentFolder)'))
        self.assertLess(method.index('content.removeAllViews();'), method.index('renderMedia('))

    def test_one_search_bar_and_one_theme_switch(self):
        # The address editor remains part of website browsing; the home search is its own destination.
        self.assertIn('addressInput = new EditText(this);',self.main)
        self.assertIn('id="searchForm"',self.html)
        self.assertIn('id="searchQuery"',self.html)
        self.assertEqual(self.html.count('id="searchForm"'),1)
        self.assertNotIn('id="searchEngine"',self.html)
        self.assertNotIn("$('#searchEngine')",self.js)
        self.assertEqual(self.html.count('id="settingsSearchEngine"'),1)
        self.assertEqual(self.html.count('id="themeSettingsButton"'),1)
        self.assertNotIn('id="themeButton"',self.html)
        self.assertIn('setThemeIcon(next)',self.js)

    def test_category_navigation_not_repeated_in_library_all_screen(self):
        render_all=self.lib.split('private void renderAll()',1)[1].split('private void renderChooseFolder()',1)[0]
        for name in ('Videos','Music','PDFs and books','Downloads'):
            self.assertNotIn(f'addAction("▶", "{name}"',render_all)
        self.assertNotIn('addAction("♫", "Music"',render_all)
        self.assertNotIn('addAction("▤", "PDFs and books"',render_all)
        self.assertNotIn('addAction("↓", "Downloads"',render_all)
        self.assertIn('String[][] items = {{"all", "All"}',self.lib)
        self.assertEqual(len(self.audit.links),3)
        self.assertEqual(len(set(self.audit.links)),3)

    def test_open_file_has_one_persistent_entry(self):
        self.assertEqual(self.lib.count('else pickAnyFile();'),1)
        self.assertIn('openFileButton.setText("downloads".equals(section) ? "Library" : "Open file")',self.lib)
        self.assertNotIn('addSecondary("Open any file"',self.lib)
        self.assertNotIn('addSecondary("Open a file"',self.lib)
        self.assertNotIn('addSecondary("Choose one file instead"',self.lib)
        self.assertNotIn('Open file manager',self.html)
        self.assertNotIn('Files and reading',self.html)
        self.assertEqual(self.html.count('data-action="open-library"'),1)

    def test_downloads_always_show_in_app_tracker(self):
        self.assertIn('case "downloads": renderDownloads(); break;', self.lib)
        self.assertNotIn('KEY_DOWNLOADS_TREE', self.lib)
        self.assertNotIn('restoreFolder()', self.lib)
        self.assertNotIn('renderChooseFolder()', self.lib)
        self.assertIn('DownloadStore.list(this)', self.lib)
        self.assertIn('searchRow.setVisibility(View.GONE)', self.lib)
        self.assertIn('searchButton.setVisibility(searchAvailable() ? View.VISIBLE : View.GONE)', self.lib)

    def test_one_browser_options_menu(self):
        self.assertIn('private void showBrowserMenu()',self.main)
        self.assertNotIn('onCreateOptionsMenu',self.main)
        self.assertNotIn('onOptionsItemSelected',self.main)
        self.assertNotIn('showSearchEngineDialog()',self.main)
        body=self.main.split('private void showBrowserMenu()',1)[1].split('private void openLibrary(',1)[0]
        self.assertNotIn('"Open tabs"',body)
        self.assertNotIn('"New tab"',body)
        self.assertNotIn('"Clear website data"',body)
        self.assertIn('"Forward"',body)

    def test_svg_symbols_are_used_by_html_or_dynamic_js(self):
        symbols=set(self.audit.symbols)
        used={href[1:] for href in self.audit.uses if href and href.startswith('#')}
        used.update(re.findall(r"['\"]#(icon-[a-z-]+)['\"]",self.js))
        self.assertEqual(symbols,used)
        self.assertEqual(len(symbols),len(self.audit.symbols))
        self.assertEqual(len(self.audit.ids),len(set(self.audit.ids)))

    def test_no_dangerous_old_migration_script_or_preview_asset(self):
        self.assertFalse((ROOT/'scripts/convert_to_browser_only.sh').exists())
        self.assertFalse((ROOT/'ICON_PREVIEW.png').exists())

if __name__=='__main__':
    unittest.main()
