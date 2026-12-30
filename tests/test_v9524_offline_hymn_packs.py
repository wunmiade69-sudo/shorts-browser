"""Regression checks for v9.5.24 offline hymn pack import/export."""
import json
import re
import unittest
from html.parser import HTMLParser
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'android/app/src/main/assets'
JAVA = ROOT / 'android/app/src/main/java/com/shorts/downloader/BibleActivity.java'

class HtmlInfo(HTMLParser):
    def __init__(self):
        super().__init__(); self.ids=set(); self.labels=[]
    def handle_starttag(self, tag, attrs):
        attrs=dict(attrs)
        if attrs.get('id'): self.ids.add(attrs['id'])

class OfflineHymnPackTests(unittest.TestCase):
    def test_c_and_s_has_local_hymn_list_search_import_export(self):
        html=(ASSETS/'reading/index.html').read_text(encoding='utf-8')
        parser=HtmlInfo(); parser.feed(html)
        self.assertTrue({'csCount','importCsHymns','exportCsHymns','csSearch','csOfflineList'} <= parser.ids)
        self.assertIn('Import additional hymns', html)
        self.assertIn('Official C&amp;S sources', html)

    def test_english_and_yoruba_are_bundled_for_offline_use(self):
        en=json.loads((ASSETS/'reading/hymns-en.json').read_text(encoding='utf-8'))['hymns']
        yo=json.loads((ASSETS/'reading/hymns-yo.json').read_text(encoding='utf-8'))['hymns']
        cs=json.loads((ASSETS/'reading/hymns-cs.json').read_text(encoding='utf-8'))['hymns']
        self.assertGreaterEqual(len(en), 50)
        self.assertGreaterEqual(len(yo), 16)
        self.assertGreaterEqual(len(cs), 11)
        js=(ASSETS/'reading/reader.js').read_text(encoding='utf-8')
        self.assertIn('Available offline', js)
        self.assertIn('customYoruba', js)
        self.assertIn('customEnglish', js)
        self.assertIn('csClassicsHymns', js)

    def test_pack_import_is_bounded_validated_and_saved_locally(self):
        js=(ASSETS/'reading/reader.js').read_text(encoding='utf-8')
        for token in ('Shorts Browser Hymn Pack', 'payload.length>2097152', 'incoming.hymns.length>1500',
                      'normalizeImportedHymn', 'localHymnStorage', "write(key,merged)",
                      "incoming.collection==='cs'", "incoming.collection==='yoruba'"):
            self.assertIn(token, js)
        self.assertIn("/^[A-Za-z0-9_-]{1,80}$/", js)
        self.assertIn("item.stanzas.length>100", js)

    def test_hymn_bookmark_route_and_search_work_for_cs(self):
        js=(ASSETS/'reading/reader.js').read_text(encoding='utf-8')
        self.assertIn("if(current.kind==='hymns-cs')return 'c|'", js)
        self.assertIn("key.indexOf('c|')===0", js)
        self.assertIn("$('csSearch').addEventListener('input',renderCSHymns)", js)
        self.assertIn("collectionItems('hymns-cs')", js)

    def test_native_document_picker_routes_are_registered(self):
        java=JAVA.read_text(encoding='utf-8')
        for token in ('"hymns".equals(url.getHost())', 'startHymnExport(collection)', 'confirmHymnImport',
                      'Intent.ACTION_CREATE_DOCUMENT', 'Intent.ACTION_OPEN_DOCUMENT',
                      'EXPORT_HYMNS', 'IMPORT_HYMNS', 'window.ReaderOfflineHymns'):
            self.assertIn(token, java)
        self.assertIn('Hymn pack exceeds 2 MB', java)

    def test_json_pack_guide_exists(self):
        doc=(ROOT/'V9_5_24_OFFLINE_HYMNS.md').read_text(encoding='utf-8')
        self.assertIn('Shorts Browser Hymn Pack', doc)
        self.assertIn('"collection": "cs"', doc)
        self.assertIn('placeholders', doc)

    def test_download_all_hymns_exports_every_collection(self):
        # Users can download the whole bundled library (English + Yoruba + C&S Classics) as one pack.
        html=(ASSETS/'reading/index.html').read_text(encoding='utf-8')
        self.assertIn('Download all hymns', html)
        self.assertIn('id="downloadAllHymns"', html)
        self.assertIn('id="downloadAllHymnsCs"', html)
        js=(ASSETS/'reading/reader.js').read_text(encoding='utf-8')
        for token in ('exportAllPacks', "collection:'all'", "shorts://hymns/export?collection=all",
                      "incoming.collection==='all'", 'incoming.collections'):
            self.assertIn(token, js)
        java=JAVA.read_text(encoding='utf-8')
        for token in ('"all".equals(collection)', 'exportAllPacks', 'shorts-all-hymns-offline.json',
                      'pack.has("collections")'):
            self.assertIn(token, java)

if __name__ == '__main__': unittest.main()
