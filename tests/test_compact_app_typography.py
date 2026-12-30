"""Compact UI defaults without shrinking reader content or touch targets."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'android/app/src/main/assets'
SRC = ROOT / 'android/app/src/main/java/com/shorts/downloader'


class CompactAppTypographyTests(unittest.TestCase):
    def test_browser_has_one_final_compact_scale_and_prevents_text_inflation(self):
        css = (ASSETS / 'browser.css').read_text()
        self.assertIn('/* Compact app typography', css)
        tail = css.split('/* Compact app typography', 1)[1]
        for token in ('--ui-page-title:20px', '--ui-section-title:14px',
                      'text-size-adjust:100%', '#mePanel .settings-heading h1',
                      '#filterSettings', '.search-heading-copy h1',
                      'font-size:var(--ui-page-title)', 'font-size:var(--ui-section-title)'):
            self.assertIn(token, tail)
        self.assertNotIn('user-scalable=no', (ASSETS / 'browser.html').read_text())
        self.assertIn('html.largeText', tail)
        self.assertIn('min-height:48px', tail)

    def test_reading_and_games_changes_only_target_navigation_not_content(self):
        # Check the compact typography section only, before the editorial redesign
        reading_full = (ASSETS / 'reading/reading.css').read_text()
        compact_section = reading_full.split('/* Compact catalogue typography', 1)[1]
        # The editorial redesign is a separate intentional layer appended after
        if '/* Editorial redesign' in compact_section:
            compact_section = compact_section.split('/* Editorial redesign', 1)[0]
        games = (ASSETS / 'games/style.css').read_text().split('/* Compact catalogue typography', 1)[1]
        self.assertIn('.hero h1', compact_section)
        self.assertNotIn('.verse{', compact_section)
        self.assertNotIn('--script:', compact_section)
        self.assertIn('.home-screen .hero h1', games)
        self.assertNotIn('.game-screen', games)

    def test_native_studio_uses_compact_text_without_disabling_system_scaling(self):
        ui = (SRC / 'StudioUi.java').read_text()
        for token in ('text(activity, title, 20, TEXT, true)',
                      'text(activity, value, 22, TEXT, true)',
                      'text(activity, value, 13, MUTED, false)',
                      'text(activity, title, 22, TEXT, true)',
                      'b.setTextSize(13)', 'text(activity, title, 15, TEXT, true)'):
            self.assertIn(token, ui)
        self.assertNotIn('fontScale =', ui)
        self.assertIn('b.setMinHeight(dp(activity, 48))', ui)

    def test_media_guide_matches_visible_tools(self):
        guide = (SRC / 'MediaToolsGuideActivity.java').read_text()
        self.assertIn('tool grid', guide)
        self.assertIn('Set start and Set end', guide)
        self.assertNotIn('it does not mix the tracks', guide)

    def test_utility_headings_use_same_compact_scale(self):
        cases = {
            'VaultActivity.java': 'label(title, 20, text, true)',
            'BackupActivity.java': 'label("‹    Backup & restore", 20, Color.WHITE)',
            'UpdateActivity.java': 'text("App updates", 20, WHITE, true)',
            'NearbyTransferActivity.java': 'label(hero,"Share with another phone",22,WHITE,true,0)',
            'MediaStudioActivity.java': 'StudioUi.text(this, "Media Studio", 20, StudioUi.TEXT, true)',
            'AnimationStudioActivity.java': 'StudioUi.text(this, "Make things move.", 22, StudioUi.TEXT, true)',
            'MainActivity.java': 'sheetText("Browser menu", 18,'
        }
        for filename, token in cases.items():
            with self.subTest(filename=filename):
                self.assertIn(token, (SRC / filename).read_text())


if __name__ == '__main__':
    unittest.main()
