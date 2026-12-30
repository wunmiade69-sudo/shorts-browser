"""Regression checks for the complete offline KJV and organised hymn library."""
from collections import Counter
from html.parser import HTMLParser
from pathlib import Path
import json
import re
import unittest

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'android' / 'app' / 'src' / 'main' / 'assets'
READING = ASSETS / 'reading'
KJV = ASSETS / 'scripture' / 'kjv'

SECTIONS = {
    'Law': 5, 'History': 12, 'Poetry & Wisdom': 5, 'Major Prophets': 5,
    'Minor Prophets': 12, 'Gospels': 4, 'Church History': 1,
    'Pauline Epistles': 13, 'General Epistles': 8, 'Prophecy': 1,
}
OLD_TESTAMENT_SECTIONS = {'Law', 'History', 'Poetry & Wisdom', 'Major Prophets', 'Minor Prophets'}


class LibraryHTMLParser(HTMLParser):
    def __init__(self):
        super().__init__()
        self.ids = []
        self.buttons = []

    def handle_starttag(self, tag, attrs):
        values = dict(attrs)
        if values.get('id'):
            self.ids.append(values['id'])
        if tag == 'button':
            self.buttons.append(values)


class CompleteKjvTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.books = json.loads((KJV / 'books.json').read_text(encoding='utf-8'))

    def test_all_66_kjv_book_files_are_bundled_and_match_index(self):
        self.assertEqual(len(self.books), 66)
        disk_files = {p.name for p in KJV.glob('*.json') if p.name != 'books.json'}
        self.assertEqual(disk_files, {b['file'] for b in self.books})
        total_chapters = 0
        total_verses = 0
        names = []
        for book in self.books:
            data = json.loads((KJV / book['file']).read_text(encoding='utf-8'))
            self.assertEqual(data['book'], book['name'])
            self.assertEqual(len(data['chapters']), book['chapters'], book['name'])
            names.append(book['name'])
            for chapter in data['chapters']:
                self.assertGreater(len(chapter['verses']), 0, book['name'])
                for verse in chapter['verses']:
                    self.assertTrue(verse['text'].strip(), (book['name'], chapter['chapter'], verse['verse']))
                total_chapters += 1
                total_verses += len(chapter['verses'])
        self.assertEqual(len(set(names)), 66)
        self.assertEqual(names[0], 'Genesis')
        self.assertEqual(names[-1], 'Revelation')
        self.assertEqual(total_chapters, 1189)
        self.assertEqual(total_verses, 31102)

    def test_canonical_sections_cover_all_books_with_expected_counts(self):
        counts = Counter(b['section'] for b in self.books)
        self.assertEqual(dict(counts), SECTIONS)
        self.assertEqual(sum(1 for b in self.books if b['testament'] == 'Old Testament'), 39)
        self.assertEqual(sum(1 for b in self.books if b['testament'] == 'New Testament'), 27)
        for book in self.books:
            expected = 'Old Testament' if book['section'] in OLD_TESTAMENT_SECTIONS else 'New Testament'
            self.assertEqual(book['testament'], expected, book['name'])

    def test_section_order_follows_canonical_protestant_bible(self):
        order = []
        for book in self.books:
            if not order or order[-1] != book['section']:
                order.append(book['section'])
        self.assertEqual(order, list(SECTIONS))


class HymnContentTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.english = json.loads((READING / 'hymns-en.json').read_text(encoding='utf-8'))
        cls.yoruba = json.loads((READING / 'hymns-yo.json').read_text(encoding='utf-8'))

    def test_english_hymns_keep_legacy_count_with_rich_metadata(self):
        self.assertEqual(self.english['title'], 'English Hymns')
        self.assertGreaterEqual(len(self.english['categories']), 7)
        self.assertGreaterEqual(len(self.english['hymns']), 50)
        self.assertEqual([h['id'] for h in self.english['hymns']], list(range(1, len(self.english['hymns']) + 1)))
        for hymn in self.english['hymns']:
            with self.subTest(hymn=hymn.get('title')):
                self.assertEqual(hymn['language'], 'English')
                self.assertIn(hymn['category'], self.english['categories'])
                self.assertTrue(hymn['title'].strip())
                self.assertTrue(hymn['author'].strip())
                self.assertTrue(hymn['tune'].strip())
                self.assertTrue(hymn['meter'].strip())
                self.assertIsInstance(hymn['topics'], list)
                self.assertGreaterEqual(len(hymn['topics']), 1)
                self.assertIsInstance(hymn['scripture'], list)
                self.assertIsInstance(hymn['refrain'], (str, type(None)))
                self.assertIsInstance(hymn['stanzas'], list)
                self.assertGreaterEqual(len(hymn['stanzas']), 3)
                for stanza in hymn['stanzas']:
                    self.assertTrue(stanza.strip())
                    self.assertFalse(re.match(r'^\d+[.)]?\s', stanza), stanza[:40])
                self.assertIn('public domain', hymn['rights'].lower().replace('-', ' '))
                self.assertIn(hymn['source']['name'], {
                    'Hymnary.org', 'The Open Hymnal Project', 'The Cyber Hymnal'})
                self.assertTrue(hymn['source']['url'].startswith('https://'))

    def test_english_hymns_include_full_stanzas_refrains_and_core_hymns(self):
        by_id = {h['id']: h for h in self.english['hymns']}
        self.assertEqual(len(by_id[1]['stanzas']), 6)
        self.assertEqual(by_id[1]['title'], 'Amazing Grace')
        for number in (8, 14, 21, 22):
            self.assertTrue(by_id[number]['refrain'], number)
        self.assertEqual(len(by_id[16]['stanzas']), 3)
        self.assertEqual(by_id[16]['title'], 'Lead, Kindly Light')
        self.assertEqual(by_id[21]['title'], 'To God Be the Glory')
        self.assertEqual(len(by_id[21]['stanzas']), 3)
        self.assertEqual(by_id[22]['title'], 'For the Beauty of the Earth')
        self.assertEqual(by_id[25]['title'], 'We Gather Together')
        self.assertEqual(by_id[26]['title'], 'Holy God, We Praise Thy Name')
        self.assertIn('public domain', by_id[26]['rights'].lower().replace('-', ' '))
        self.assertTrue(any('Hymnary.org' == h['source']['name'] for h in self.english['hymns']))

    def test_yoruba_hymns_are_preserved_and_grouped_by_theme(self):
        self.assertGreaterEqual(len(self.yoruba['hymns']), 16)
        self.assertEqual([h['id'] for h in self.yoruba['hymns']], list(range(1, len(self.yoruba['hymns']) + 1)))
        self.assertGreaterEqual(len(self.yoruba['categories']), 4)
        for hymn in self.yoruba['hymns']:
            with self.subTest(hymn=hymn.get('title')):
                self.assertEqual(hymn['language'], 'Yoruba')
                self.assertIn(hymn['category'], self.yoruba['categories'])
                self.assertIsNone(hymn['refrain'])
                self.assertGreaterEqual(len(hymn['stanzas']), 3)
                self.assertTrue(all(s.strip() for s in hymn['stanzas']))
                self.assertIn('Public-domain Yoruba translation', hymn['rights'])

    def test_c_and_s_lyrics_are_not_bundled_or_scraped(self):
        js = (READING / 'reader.js').read_text(encoding='utf-8')
        self.assertNotIn('cherubseraph.org/?page=hymns', js)
        self.assertNotIn('cshymns.sogapps.com', js)
        self.assertNotIn('fetch(\'https://cherubseraph', js)
        # English and Yoruba JSON files must not contain C&S copyrighted lyrics
        for path in (READING / 'hymns-en.json', READING / 'hymns-yo.json'):
            raw = path.read_text(encoding='utf-8')
            # Yoruba rights notes may mention "C&S hymnbook" in a disclaimer context
            if path.name == 'hymns-yo.json':
                self.assertNotIn('Cherubim & Seraphim', raw)
            else:
                self.assertNotIn('C&S', raw)
        # C&S Classics JSON is allowed (public-domain hymns historically used in C&S worship)
        cs_path = READING / 'hymns-cs.json'
        self.assertTrue(cs_path.exists())
        cs_data = json.loads(cs_path.read_text(encoding='utf-8'))
        self.assertEqual(cs_data['title'], 'C&S Classics')
        self.assertGreaterEqual(len(cs_data['hymns']), 11)
        for hymn in cs_data['hymns']:
            self.assertIn('public-domain', hymn['rights'].lower())
        html = (READING / 'index.html').read_text(encoding='utf-8')
        self.assertIn('https://cherubseraph.org/?page=hymns', html)
        self.assertIn('https://www.cshymns.sogapps.com/hymnBook', html)
        self.assertIn('Shorts Browser Hymn Pack', html)


class HymnReaderUiTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.html = (READING / 'index.html').read_text(encoding='utf-8')
        cls.js = (READING / 'reader.js').read_text(encoding='utf-8')
        cls.css = (READING / 'reading.css').read_text(encoding='utf-8')
        parser = LibraryHTMLParser()
        parser.feed(cls.html)
        cls.parser = parser

    def test_five_primary_tabs_and_legacy_routes_are_preserved(self):
        tabs = [b for b in self.parser.buttons if b.get('data-tab') and not b.get('data-hymn')]
        self.assertEqual([b.get('data-tab') for b in tabs],
                         ['bible', 'hymns-en', 'notes', 'saved', 'quran'])
        self.assertEqual([b.get('data-primary') for b in tabs],
                         ['bible', 'hymns', 'notes', 'saved', 'quran'])
        all_tabs = {b['data-tab'] for b in self.parser.buttons if b.get('data-tab')}
        for legacy in ('bible', 'hymns-cs', 'hymns-en', 'hymns-yo', 'quran', 'notes', 'saved'):
            self.assertIn(legacy, all_tabs)
        self.assertIn("document.querySelectorAll('.tabs button')", self.js)
        self.assertIn("if(b.dataset.primary==='hymns')", self.js)

    def test_hymn_sub_navigation_filters_and_meta_targets_exist(self):
        hymn_tabs = [b for b in self.parser.buttons if b.get('data-hymn')]
        self.assertEqual([b['data-hymn'] for b in hymn_tabs],
                         ['hymns-en', 'hymns-yo', 'hymns-cs'])
        for identifier in ('hymnTabs', 'hymnFilters', 'hymnMeta', 'readerTip',
                           'noteContextHelp', 'testamentFilters', 'items', 'library'):
            self.assertIn(identifier, self.parser.ids)
        for token in ('renderHymnFilters', 'setCollectionFilter', 'hymnCategoryList',
                      'categoryOf', 'renderHymnMeta', 'renderHymnStanzas', 'hymn-refrain',
                      'refrain-text', 'hymn-meta-pill', 'hymn-source', 'hymn-rights',
                      'shelf-list', 'shelf-group', 'shelf-head', 'shelf-count',
                      'bibleSectionInfo', 'dataset.category'):
            self.assertIn(token, self.js)

    def test_bible_reader_uses_canonical_shelves_and_grouped_search(self):
        for token in ("list.className='shelf-list'", 'x.section||', 'aria-label', 'No Bible books match'):
            self.assertIn(token, self.js)
        for token in ('.shelf-list', '.shelf-group', '.shelf-head', '.shelf-note',
                      '.shelf-count', '.card-kicker', '.bible-card'):
            self.assertIn(token, self.css)
        self.assertIn('Complete King James Version · 66 books · 1,189 chapters · 31,102 verses', self.js)

    def test_hymn_cards_refrain_and_reader_metadata_have_dark_and_light_styles(self):
        for token in ('.hymn-tabs', '.hymn-tabs button', '.hymn-filters', '.hymn-card',
                      '.hymn-card-top', '.hymn-number', '.hymn-category', '.hymn-card-meta',
                      '.hymn-meta', '.hymn-meta-grid', '.hymn-meta-pill', '.hymn-source',
                      '.hymn-rights', '.hymn-refrain', '.refrain-label', '.refrain-text',
                      '.faith-stats', 'white-space:pre-line'):
            self.assertIn(token, self.css)
        for token in ('html[data-theme="light"] .hymn-tabs',
                      'html[data-theme="light"] .shelf-group',
                      'html[data-theme="light"] .hymn-meta',
                      'html[data-theme="light"] .hymn-refrain',
                      'html[data-theme="light"] .refrain-text',
                      'prefers-reduced-motion'):
            self.assertIn(token, self.css)
        self.assertIn('min-height:48px', self.css)

    def test_stanza_highlighting_and_hymn_search_are_wired(self):
        for token in ("p.classList.toggle('verse-highlighted'", "dataset.verseIndex",
                      "x.refrain||''", "x.stanzas", "p.dataset.verseIndex",
                      "← English Hymns", "← Quran surahs"):
            self.assertIn(token, self.js)
        self.assertIn('Hymn details', self.html)
        self.assertIn('This hymn could not be opened', self.js)

    def test_release_identity_and_cache_busting_are_unchanged(self):
        self.assertIn('reading.css?v=9.5.57', self.html)
        self.assertIn('reader.js?v=9.5.57', self.html)
        gradle = (ROOT / 'android/app/build.gradle').read_text(encoding='utf-8')
        self.assertIn('versionCode 82', gradle)
        self.assertIn('versionName "9.5.57"', gradle)
        browser_html = (ASSETS / 'browser.html').read_text(encoding='utf-8')
        self.assertIn('Version 9.5.57', browser_html)

    def test_documentation_describes_complete_kjv_and_hymn_provenance(self):
        readme = (ROOT / 'README.md').read_text(encoding='utf-8')
        self.assertIn('complete 66-book King James Bible bundled offline', readme)
        self.assertIn('All 66 KJV book files', readme)
        provenance = (ROOT / 'THIRD_PARTY_SCRIPTURE.md').read_text(encoding='utf-8')
        self.assertIn('All 66 KJV book JSON files are committed', provenance)
        for source in ('Hymnary.org', 'The Open Hymnal Project', 'The Cyber Hymnal'):
            self.assertIn(source, provenance)
        # Copyrighted C&S hymnbook material must not be bundled; only public-domain C&S Classics are.
        self.assertIn('Copyrighted C&S material is not bundled', provenance)
        self.assertIn('does not scrape, bulk-copy or redistribute protected C&S lyrics', provenance)
        self.assertIn('Shorts Browser Hymn Pack', provenance)


if __name__ == '__main__':
    unittest.main()
