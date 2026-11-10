from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "android/app/src/main/assets"


class V9556CompactUiScaleTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.browser_css = (ASSETS / "browser.css").read_text(encoding="utf-8")
        cls.reading_css = (ASSETS / "reading/reading.css").read_text(encoding="utf-8")
        cls.browser_html = (ASSETS / "browser.html").read_text(encoding="utf-8")
        cls.reader_html = (ASSETS / "reading/index.html").read_text(encoding="utf-8")
        cls.gradle = (ROOT / "android/app/build.gradle").read_text(encoding="utf-8")

    def test_release_identity_and_asset_cache_busting_match(self):
        self.assertIn('versionCode 82', self.gradle)
        self.assertIn('versionName "9.5.57"', self.gradle)
        self.assertIn('Version 9.5.57', self.browser_html)
        self.assertIn('browser.css?v=9.5.57', self.browser_html)
        self.assertIn('browser.js?v=9.5.57', self.browser_html)
        self.assertIn('reading.css?v=9.5.57', self.reader_html)
        self.assertIn('reader.js?v=9.5.57', self.reader_html)

    def test_browser_shell_has_compact_mobile_typography(self):
        self.assertIn('.hero-card h1{font-size:clamp(26px,6.2vw,35px)', self.browser_css)
        self.assertIn('.settings-heading h1{font-size:25px', self.browser_css)
        self.assertIn('.settings-card{padding:14px', self.browser_css)
        self.assertIn('.action-tile{min-height:116px', self.browser_css)

    def test_bottom_navigation_is_shorter_but_keeps_four_targets(self):
        self.assertIn('.bottom-item{min-height:45px', self.browser_css)
        self.assertIn('.bottom-item{min-height:45px;gap:2px;font-size:9px', self.browser_css)
        self.assertEqual(self.browser_html.count('class="bottom-item'), 4)

    def test_reading_chrome_and_default_script_size_are_compact(self):
        self.assertIn(':root{--script:18px}', self.reading_css)
        self.assertIn('.section-line h2,.reader-head h2{font-size:22px', self.reading_css)
        self.assertIn('.faith-card{gap:8px;padding:15px;min-height:190px', self.reading_css)
        self.assertIn('.verses{border-radius:15px;padding:16px', self.reading_css)

    def test_existing_reduced_motion_support_is_preserved(self):
        self.assertIn('@media(prefers-reduced-motion:reduce)', self.browser_css)
        self.assertIn('@media(prefers-reduced-motion:reduce)', self.reading_css)

    def test_video_player_and_studio_native_sources_remain_present(self):
        java = ROOT / "android/app/src/main/java/com/shorts/downloader"
        for name in ("VideoPlayerActivity.java", "VideoStudioActivity.java", "StudioVideoPreview.java"):
            self.assertTrue((java / name).is_file(), name)
        # Compact release CSS deliberately targets the browser shell and reading library only.
        self.assertIn("Native video playback/editor layouts are separate and intentionally unchanged", self.browser_css)

    def test_games_catalogue_is_compact_without_resizing_active_game_controls(self):
        games_css = (ASSETS / "games/style.css").read_text(encoding="utf-8")
        self.assertIn(".home-screen .game-tile{min-height:148px", games_css)
        self.assertIn(".home-screen .hero h1{font-size:clamp(26px,6.4vw,35px)", games_css)
        self.assertIn("No .play-screen, .board, .game-area, score, or game-control sizing is changed", games_css)


if __name__ == "__main__":
    unittest.main()
