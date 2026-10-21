"""v9.5.15 offline game integration audits; no Node.js/SDK needed."""
from pathlib import Path
import re
import unittest
import xml.etree.ElementTree as ET
from html.parser import HTMLParser

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'android/app/src/main/assets/games'
JAVA = ROOT / 'android/app/src/main/java/com/shorts/downloader'

class HtmlIds(HTMLParser):
    def __init__(self):
        super().__init__()
        self.ids=[]
    def handle_starttag(self, tag, attrs):
        self.ids += [v for k,v in attrs if k=='id']

class OfflineGamesTests(unittest.TestCase):
    def test_eight_games_and_distinct_controls(self):
        page=(ASSETS/'index.html').read_text()
        self.assertEqual(8,len(re.findall(r'data-game="(?:snake|puzzle|ttt|memory|chess|checkers|connect|sudoku)"',page)))
        parser=HtmlIds();parser.feed(page)
        self.assertEqual(len(parser.ids),len(set(parser.ids)))
        self.assertIn('id="backToGames"',page)
        self.assertIn('id="gameArea"',page)

    def test_offline_security_and_no_remote_services(self):
        page=(ASSETS/'index.html').read_text()
        activity=(JAVA/'GamesActivity.java').read_text()
        self.assertIn("connect-src 'none'",page)
        self.assertIn("script-src 'self'",page)
        self.assertIn('setAllowFileAccess(false)',activity)
        self.assertIn('setAllowContentAccess(false)',activity)
        self.assertIn('shouldInterceptRequest',activity)
        self.assertIn('"Offline games cannot access the internet"',activity)
        self.assertNotIn('addJavascriptInterface',activity)
        for f in (ASSETS/'rules.js', ASSETS/'games.js', ASSETS/'style.css'):
            self.assertGreater(f.stat().st_size,1000)
        for banned in ('fetch(', 'XMLHttpRequest(', 'navigator.sendBeacon(', 'https://cdn.', 'importScripts('):
            self.assertNotIn(banned,(ASSETS/'games.js').read_text())
            self.assertNotIn(banned,(ASSETS/'rules.js').read_text())

    def test_browser_entry_and_android_registration(self):
        main=(JAVA/'MainActivity.java').read_text()
        html=(ROOT/'android/app/src/main/assets/browser.html').read_text()
        manifest=ET.parse(ROOT/'android/app/src/main/AndroidManifest.xml').getroot()
        activities=manifest.find('application').findall('activity')
        self.assertIn('.GamesActivity',[a.get('{http://schemas.android.com/apk/res/android}name') for a in activities])
        self.assertIn('"games".equals(action)',main)
        self.assertIn('shorts://games',html)
        self.assertIn('Offline Games',html)

    def test_game_rules_and_persistence(self):
        rules=(ASSETS/'rules.js').read_text()
        games=(ASSETS/'games.js').read_text()
        for name in ('new2048','slide2048','tttCpu','chessMoves','chessApply','chessCheck',
                     'chessStatus','checkersMoves','checkersApply','memoryDeck'):
            self.assertIn(name,rules)
        for name in ('initSnake','init2048','initTtt','initMemory','initChess','initCheckers'):
            self.assertIn(name,games)
        self.assertIn('localStorage.setItem',games)
        self.assertIn('document.hidden',games)
        self.assertIn('clearInterval(clock)',games)

    def test_version(self):
        gradle=(ROOT/'android/app/build.gradle').read_text()
        self.assertIn('versionCode 41',gradle)
        self.assertIn('versionName "9.5.16"',gradle)
        self.assertIn('Version 9.5.16',(ROOT/'android/app/src/main/assets/browser.html').read_text())

if __name__=='__main__':unittest.main()
