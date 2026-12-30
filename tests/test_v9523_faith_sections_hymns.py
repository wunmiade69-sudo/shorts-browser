"""v9.5.23 faith-section and hymn-library regression checks."""
import json
import unittest
from pathlib import Path
from html.parser import HTMLParser
ROOT=Path(__file__).resolve().parents[1]
ASSETS=ROOT/'android/app/src/main/assets'
class Tabs(HTMLParser):
    def __init__(self): super().__init__(); self.tabs=[]; self.ids=set()
    def handle_starttag(self,tag,attrs):
        a=dict(attrs)
        if a.get('id'): self.ids.add(a['id'])
        if tag=='button' and a.get('data-tab'): self.tabs.append((a['data-tab'],a.get('data-faith')))
class FaithSectionTests(unittest.TestCase):
    def test_two_distinct_entry_cards_and_group_tabs(self):
        html=(ASSETS/'reading/index.html').read_text()
        parsed=Tabs();parsed.feed(html)
        self.assertTrue({'faithHome','openChristian','openMuslim','faithBar','faithBack','csHymns'}<=parsed.ids)
        self.assertIn(('bible','christian'),parsed.tabs)
        self.assertIn(('hymns-cs','christian'),parsed.tabs)
        self.assertIn(('notes','christian'),parsed.tabs)
        self.assertIn(('quran','muslim'),parsed.tabs)
        self.assertIn(('saved','both'),parsed.tabs)
    def test_english_hymns_expanded_and_valid(self):
        d=json.loads((ASSETS/'reading/hymns-en.json').read_text(encoding='utf-8'))
        self.assertGreaterEqual(len(d['hymns']),50)
        ids=[h['id'] for h in d['hymns']]
        self.assertEqual(len(ids),len(set(ids)))
        self.assertTrue(all(len(h['stanzas'])>=2 for h in d['hymns']))
    def test_c_and_s_source_is_linked_not_republished(self):
        html=(ASSETS/'reading/index.html').read_text()
        self.assertIn('https://cherubseraph.org/?page=hymns',html)
        self.assertIn('copyrighted',html.lower())
        # C&S Classics are public-domain hymns historically used in C&S worship
        cs=json.loads((ASSETS/'reading/hymns-cs.json').read_text(encoding='utf-8'))
        self.assertEqual(cs['title'],'C&S Classics')
        self.assertTrue(all('public-domain' in h['rights'].lower() for h in cs['hymns']))
    def test_default_entry_is_faith_landing(self):
        js=(ASSETS/'reading/reader.js').read_text()
        self.assertIn('else showFaithHome();',js)
        self.assertIn("openFaith(target==='quran'?'muslim':'christian',target)",js)
if __name__=='__main__': unittest.main()
