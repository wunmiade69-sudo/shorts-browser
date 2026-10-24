"""v9.5.15 eight-game UI, offline scope and unique Sudoku boards; stdlib only."""
from pathlib import Path
from html.parser import HTMLParser
import json
import re
import unittest

ROOT=Path(__file__).resolve().parents[1]
ASSETS=ROOT/'android/app/src/main/assets/games'
PAGE=(ASSETS/'index.html').read_text()
RULES=(ASSETS/'rules.js').read_text()
GAME=(ASSETS/'games.js').read_text()
CSS=(ASSETS/'style.css').read_text()

class GameUxTests(unittest.TestCase):
    def test_eight_games_are_separate_tiles(self):
        found=re.findall(r'data-game="([a-z]+)"',PAGE)
        self.assertEqual(['snake','puzzle','ttt','memory','chess','checkers','connect','sudoku'],found)
        self.assertIn('Eight great games',PAGE)
    def test_all_games_share_accessible_help(self):
        self.assertIn('id="helpButton"',PAGE)
        self.assertIn('id="gameHelp"',PAGE)
        for name in ['initSnake','init2048','initTtt','initMemory','initChess','initCheckers','initConnect','initSudoku']:
            self.assertIn('function '+name, GAME)
        self.assertEqual(8,len(re.findall(r'\bsetHelp\(', GAME))-1)
    def test_swipe_controls_and_optional_arrows(self):
        self.assertIn('touchSwipe(board,steer)',GAME)
        self.assertIn('touchSwipe(board,move2048)',GAME)
        self.assertIn("get('snake.arrows',false)",GAME)
        self.assertIn("get('puzzle.arrows',false)",GAME)
        self.assertIn('touch-action:none',CSS)
    def test_ttt_modes_and_difficulty(self):
        for name in ['tttCpuMove','tttComputer','tttSetPrefs','ttt.friend.X','ttt.friend.O','ttt.prefs']:
            self.assertIn(name,RULES+GAME)
        self.assertIn("['easy','normal','hard']", GAME)
        self.assertIn("['X','O']",GAME)
    def test_connect_four_engine_and_local_mode(self):
        for name in ['c4Drop','c4Result','c4Cpu','connectComputer','connect.mode','connect.save']:
            self.assertIn(name,RULES+GAME)
        self.assertIn('connect-board',CSS)
    def test_sudoku_three_levels_pencil_notes_hints_and_save(self):
        for name in ['sudokuHint','sudokuInput','sudokuFinished','sudokuAllowed','sudoku.save','pencil-notes','sudokuDifficulty']:
            self.assertIn(name,RULES+GAME+CSS)
        self.assertIn('startSudokuClock',GAME)
    def test_sudoku_generated_puzzles_have_consistent_solutions(self):
        source=(ASSETS/'sudoku.js').read_text()
        bank=json.loads(source.split('=',1)[1].strip().rstrip(';'))
        self.assertEqual({'easy','medium','hard'},set(bank))
        for level,boards in bank.items():
            self.assertEqual(3,len(boards))
            for entry in boards:
                puzzle,solution=entry['puzzle'],entry['solution']
                self.assertEqual(81,len(puzzle));self.assertEqual(81,len(solution))
                self.assertTrue(all(p=='0' or p==solution[i] for i,p in enumerate(puzzle)))
                for r in range(9):self.assertEqual(set('123456789'),set(solution[r*9:(r+1)*9]))
                for c in range(9):self.assertEqual(set('123456789'),{solution[r*9+c] for r in range(9)})
                for br in (0,3,6):
                    for bc in (0,3,6):
                        self.assertEqual(set('123456789'),{solution[(br+r)*9+bc+c] for r in range(3) for c in range(3)})
        self.assertTrue(all(sum(ch!='0' for ch in x['puzzle'])==target for level,target in [('easy',39),('medium',32),('hard',27)] for x in bank[level]))
    def test_no_remote_download_or_tracking_in_games(self):
        self.assertIn("connect-src 'none'",PAGE)
        for source in [PAGE,RULES,GAME,(ASSETS/'sudoku.js').read_text()]:
            for forbidden in ['fetch(', 'XMLHttpRequest(', 'https://cdn.', 'sendBeacon(', 'adsbygoogle']:
                self.assertNotIn(forbidden,source)
    def test_android_labels_and_version(self):
        activity=(ROOT/'android/app/src/main/java/com/shorts/downloader/GamesActivity.java').read_text()
        browser=(ROOT/'android/app/src/main/assets/browser.html').read_text()
        gradle=(ROOT/'android/app/build.gradle').read_text()
        self.assertIn('8 games · no data needed',activity)
        self.assertIn('Eight games · No data',browser)
        self.assertIn('versionCode 53',gradle)
        self.assertIn('versionName "9.5.28"',gradle)

if __name__=='__main__':unittest.main()
