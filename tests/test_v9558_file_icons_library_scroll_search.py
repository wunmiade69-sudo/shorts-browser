"""Regression checks for file-type icons, library scrolling and restrained search UI."""
from pathlib import Path
import subprocess
import tempfile
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "android/app/src/main/java/com/shorts/downloader"
DRAWABLES = ROOT / "android/app/src/main/res/drawable"
ASSETS = ROOT / "android/app/src/main/assets"


class FileIconsAndLibraryTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.library = (SRC / "LibraryActivity.java").read_text(encoding="utf-8")
        cls.filetype = (SRC / "DownloadFileType.java").read_text(encoding="utf-8")

    def test_category_vector_drawables_are_valid_and_referenced(self):
        ns = {"a": "http://schemas.android.com/apk/res/android"}
        names = ("ic_file_generic", "ic_file_archive", "ic_file_image", "ic_file_app",
                 "ic_file_video", "ic_file_audio", "ic_file_document")
        for name in names:
            with self.subTest(icon=name):
                xml = ET.parse(DRAWABLES / f"{name}.xml").getroot()
                self.assertEqual("vector", xml.tag)
                self.assertEqual(xml.attrib[f"{{{ns['a']}}}viewportWidth"], "24")
                self.assertEqual(xml.attrib[f"{{{ns['a']}}}viewportHeight"], "24")
                self.assertGreaterEqual(len(xml.findall("path")), 1)
                self.assertIn(f"R.drawable.{name}", self.library)

    def test_file_type_icon_maps_each_category_to_an_exact_glyph(self):
        for snippet in (
                'private int fileTypeIcon(DownloadFileType.Kind kind)',
                'case "video": return R.drawable.ic_file_video;',
                'case "audio": return R.drawable.ic_file_audio;',
                'case "document": return R.drawable.ic_file_document;',
                'case "image": return R.drawable.ic_file_image;',
                'case "archive": return R.drawable.ic_file_archive;',
                'case "app": return R.drawable.ic_file_app;',
                'default: return R.drawable.ic_file_generic;'):
            self.assertIn(snippet, self.library)

    def test_generic_metadata_classification_runs_on_java_vm(self):
        with tempfile.TemporaryDirectory() as folder:
            subprocess.run(['javac', '-d', folder, str(SRC / 'DownloadFileType.java'),
                            str(ROOT / 'tests/java/DownloadFileTypeMetadataTest.java')],
                           check=True, capture_output=True, text=True)
            output = subprocess.run(['java', '-cp', folder, 'com.shorts.downloader.DownloadFileTypeMetadataTest'],
                                    check=True, capture_output=True, text=True).stdout
            self.assertIn('15 passed', output)

    def test_completed_downloads_detect_content_and_style_by_state(self):
        for snippet in (
                'classifySavedFile(item.fileUri(), item.mime, item.title)',
                'cardState.kindLabel.setText(fileKind.label);',
                'cardState.stateText.setTextColor(statusColor);',
                'cardState.action.setBackground(round(completed ? gold : card2, completed ? gold : line, 10));',
                'private void styleFileIcon(android.widget.ImageView view, int iconRes, String state)',
                'MediaPreviewCache.bind(this, cardState.art, item.fileUri(), previewKind, item.bytes, fallback);'):
            self.assertIn(snippet, self.library)
        add_managed = self.library.split('private void addManagedDownload(', 1)[1].split(
            'private void toggleManagedSelection(', 1)[0]
        self.assertIn('art.setImageResource(fileTypeIcon(initialKind));', add_managed)
        self.assertIn('TextView kindLabel = text(initialKind.label, 10, gold, true);', add_managed)

    def test_media_toolbar_offers_count_play_all_and_sort(self):
        toolbar = self.library.split('private void addMediaToolbar(', 1)[1].split(
            'private void addLoadMore(', 1)[0]
        for snippet in ('int limit, String search', 'sectionToolbar.addView(bar);',
                        'sectionToolbar.setVisibility(View.VISIBLE);',
                        'play.setContentDescription("Play all " + rows.size() + " tracks");',
                        'openMusicWithQueue(rows.get(0), rows);',
                        'sort.setContentDescription("Sort files, currently " + mediaSort);',
                        'showSortDialog();'):
            self.assertIn(snippet, toolbar)

    def test_media_pagination_and_scroll_preservation(self):
        self.assertIn('private static final int MEDIA_PAGE = 40;', self.library)
        render_media = self.library.split('private void renderMedia(', 1)[1].split(
            'private void addMediaToolbar(', 1)[0]
        self.assertIn('int limit = Math.min(rows.size(), mediaLimit);', render_media)
        self.assertIn('addMediaToolbar(kind, rows, limit, search);', render_media)
        self.assertIn('for (int i = 0; i < limit; i++)', render_media)
        self.assertIn('addLoadMore(shown, rows.size(), kind);', render_media)
        load_more = self.library.split('private void addLoadMore(', 1)[1].split(
            'private void addMusicShortcut(', 1)[0]
        self.assertIn('mediaLimit = Math.min(total, mediaLimit + MEDIA_PAGE);', load_more)
        self.assertIn('renderItemsOnly();', load_more)
        render_items = self.library.split('private void renderItemsOnly()', 1)[1].split(
            'private void renderAll()', 1)[0]
        self.assertIn('final int savedScrollY = contentScroll == null ? 0 : contentScroll.getScrollY();', render_items)
        self.assertIn('contentScroll.scrollTo(0, savedScrollY)', render_items)
        sort_dialog = self.library.split('private void showSortDialog()', 1)[1].split(
            'private void toggleMediaSelection(', 1)[0]
        self.assertIn('mediaLimit = MEDIA_PAGE;', sort_dialog)

    def test_download_filters_are_pinned_above_the_scrolling_list(self):
        self.assertIn('sectionToolbar.addView(filterRail);', self.library)
        self.assertIn('private LinearLayout sectionToolbar;', self.library)
        self.assertIn('private ScrollView contentScroll;', self.library)
        render_downloads = self.library.split('private void renderDownloads()', 1)[1].split(
            'private static final class DownloadCardState', 1)[0]
        self.assertLess(render_downloads.index('sectionToolbar.addView(filterRail);'),
                        render_downloads.index('content.addView(tools, toolsParams);'))

    def test_folder_rows_use_vector_file_actions_and_keep_folder_glyph(self):
        self.assertNotIn('iconFor(', self.library)
        self.assertIn('addAction("▣", name, "Folder", openSelected);', self.library)
        self.assertIn('addFileAction(fileTypeIcon(fileKind), name,', self.library)
        self.assertIn('private void addFileAction(int iconRes, String title, String subtitle, Runnable action)', self.library)
        self.assertIn('addSectionLink("Recently added videos", "See all", () -> openSection("videos"));', self.library)
        self.assertIn('addSectionLink("Recently added music", "See all", () -> openSection("music"));', self.library)


class SearchPolishTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.html = (ASSETS / "browser.html").read_text(encoding="utf-8")
        cls.css = (ASSETS / "browser.css").read_text(encoding="utf-8")
        cls.js = (ASSETS / "browser.js").read_text(encoding="utf-8")
        cls.search_html = cls.html.split('<section id="searchPanel"', 1)[1].split(
            '<section id="mePanel"', 1)[0]
        cls.search_css = cls.css.split('/* v9.5.47', 1)[1].split('/* v9.5.55', 1)[0]

    def test_search_markup_is_restrained_and_accessible(self):
        self.assertIn('<h1>Search</h1>', self.search_html)
        self.assertNotIn('class="eyebrow"', self.search_html)
        self.assertIn('<button class="search-submit" type="submit">Search</button>', self.search_html)
        self.assertIn('aria-controls="searchSuggestions"', self.search_html)
        self.assertIn('class="section-heading search-history-heading"', self.search_html)
        self.assertIn('id="clearSearches" class="text-button" type="button" hidden', self.search_html)
        self.assertIn('Search history is saved only on this device.', self.search_html)

    def test_search_css_uses_flat_surfaces_and_no_entrance_animation(self):
        self.assertNotIn('search-enter', self.css)
        self.assertNotIn('box-shadow:0 8px 24px rgba(0,0,0,.12)', self.css)
        submit_rule = next(line for line in self.search_css.splitlines()
                           if line.startswith('.search-submit{'))
        self.assertIn('background:var(--brand)', submit_rule)
        self.assertNotIn('gradient', submit_rule)
        self.assertIn('.search-form-icon{color:var(--muted)', self.search_css)
        self.assertIn('background:var(--surface);border:1px solid var(--border);border-radius:14px;box-shadow:none',
                      self.search_css)
        self.assertIn('border-bottom:1px solid rgba(48,54,68,.55)', self.search_css)
        self.assertIn('.search-history .empty-state{', self.search_css)
        # Existing system-inset contract in the v9.5.57 tail remains untouched.
        self.assertNotIn('env(safe-area-inset-bottom)', self.css[self.css.rfind('/* v9.5.57'):])

    def test_search_js_updates_icons_and_clear_button_visibility(self):
        self.assertIn('if (clear) clear.hidden = items.length === 0;', self.js)
        self.assertIn("icon.className = 'search-suggestion-icon';", self.js)
        self.assertIn('<use href="#icon-chevron"></use>', self.js)
        self.assertIn('<use href="#icon-search"></use>', self.js)
        self.assertIn("if (suggestions) { suggestions.replaceChildren(); suggestions.hidden = true; }", self.js)
        self.assertNotIn("icon.textContent = '⌕';", self.js)
        self.assertNotIn("arrow.textContent = '↗';", self.js)


if __name__ == '__main__':
    unittest.main()
