"""v9.5.25 regression checks for local game series, reading entry choice and plain-language transfer UI."""
from pathlib import Path
import unittest

ROOT=Path(__file__).resolve().parents[1]
ASSETS=ROOT/'android/app/src/main/assets'
JAVA=ROOT/'android/app/src/main/java/com/shorts/downloader'

class V9525UiPolishTests(unittest.TestCase):
    def test_ttt_settings_are_in_svg_gear_panel(self):
        html=(ASSETS/'games/index.html').read_text()
        css=(ASSETS/'games/style.css').read_text()
        js=(ASSETS/'games/games.js').read_text()
        self.assertIn('id="settingsButton"',html)
        self.assertIn('<svg viewBox="0 0 24 24"',html)
        self.assertIn('id="settingsOverlay"',html)
        self.assertIn('id="gameOptions" class="game-options"',html)
        self.assertNotIn('<div id="gameOptions" class="game-options"></div>\n      <div class="score-strip"',html)
        self.assertIn('.settings-panel .game-options',css)
        self.assertIn('function tttNewSeries(rounds)',js)
        self.assertIn('rounds:[3,5,7].includes(raw.rounds)?raw.rounds:5',js)
        self.assertIn("tttSeries.round%2===0?'O':'X'",js)
        self.assertIn('function startNextTttRound()',js)
        self.assertIn("chip('2 Players'",js)
        self.assertIn('player-name-setting',js)
        self.assertIn('id="settingsDone"',html)

    def test_ttt_stays_local_and_has_five_round_alternating_starters(self):
        html=(ASSETS/'games/index.html').read_text()
        js=(ASSETS/'games/games.js').read_text()
        self.assertIn('Two-player games use one screen.',html)
        self.assertIn('round:1,xWins:0,oWins:0,draws:0,starter:\'X\'',js)
        self.assertIn('A match has five rounds by default',js)
        self.assertIn('Round '+"'+(tttSeries.round+1)+' starts with ",js)
        self.assertIn('Final score:',js)

    def test_reading_library_opens_choice_screen_for_general_reading_link(self):
        main=(JAVA/'MainActivity.java').read_text()
        activity=(JAVA/'BibleActivity.java').read_text()
        self.assertIn('if ("reading".equals(action)) { startActivity(new Intent(this, BibleActivity.class)); return; }',main)
        self.assertIn('reader.loadUrl(HOME);',activity)
        self.assertIn('The Reading Library tile should open the choice screen first',activity)

    def test_transfer_text_is_short_and_more_detail_is_in_help(self):
        share=(JAVA/'SystemShareActivity.java').read_text()
        self.assertIn('showTransferHelp()',share)
        self.assertIn('Send & Receive help',share)
        self.assertIn('item(send, "Photos, videos or documents"',share)
        self.assertIn('does not protect file contents from others on the same network',share)
        self.assertNotIn('file contents are not encrypted in transit.',share)

    def test_version_increment_and_no_node_runtime_added(self):
        gradle=(ROOT/'android/app/build.gradle').read_text()
        html=(ASSETS/'browser.html').read_text()
        self.assertIn('versionCode 82',gradle)
        self.assertIn('versionName "9.5.57"',gradle)
        self.assertIn('Version 9.5.57',html)
        workflow=(ROOT/'.github/workflows/android.yml').read_text().lower()
        self.assertNotRegex(workflow,r'(?m)^\s*(?:node|npm|npx)\s')
        self.assertFalse((ROOT/'package.json').exists())

if __name__=='__main__': unittest.main()
