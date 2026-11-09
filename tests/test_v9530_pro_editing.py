"""v9.5.33 professional photo composition and video timeline contracts."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "android/app/src/main/java/com/shorts/downloader"


class V9530ProEditingTests(unittest.TestCase):
    def read(self, name):
        return (JAVA / name).read_text()

    def test_release_is_incremented_and_cache_keys_match(self):
        gradle = (ROOT / "android/app/build.gradle").read_text()
        html = (ROOT / "android/app/src/main/assets/browser.html").read_text()
        self.assertIn("versionCode 71", gradle)
        self.assertIn('versionName "9.5.46"', gradle)
        self.assertIn("Version 9.5.46", html)
        self.assertIn("browser.css?v=9.5.46", html)
        self.assertIn("browser.js?v=9.5.46", html)

    def test_photo_editor_has_filter_presets_standard_crop_ratios_and_reset(self):
        photo = self.read("PhotoStudioActivity.java")
        for token in ('"Vivid"', '"Mono"', '"Warm"', '"Cool"', '"Fade"', '"Vintage"',
                      '"Square 1:1"', '"Portrait 4:5"', '"Story 9:16"', '"Landscape 16:9"',
                      'private void resetEdits()', 'ColorMatrixColorFilter', 'Hold to compare'):
            self.assertIn(token, photo)
        self.assertIn('cropAspect = 0f', photo)

    def test_video_editor_has_timeline_markers_preview_and_speed_control(self):
        video = self.read("VideoStudioActivity.java")
        engine = self.read("AdvancedVideoExportEngine.java")
        for token in ('TIMELINE SCRUBBER', 'setMarker(true)', 'setMarker(false)',
                      'private void previewRange()', 'Preview selected range', 'Preview speed',
                      'setPlaybackParams', 'androidx.media3.transformer.Transformer',
                      're-renders the selected clips'):
            self.assertIn(token, video)
        self.assertIn('setClippingConfiguration', engine)

    def test_range_preview_and_timeline_are_gated_until_video_is_readable(self):
        video = self.read("VideoStudioActivity.java")
        self.assertIn('rangePreviewButton.setEnabled(false)', video)
        self.assertIn('timelineSeek.setEnabled(false)', video)
        self.assertIn('markStartButton.setEnabled(false)', video)
        self.assertIn('markEndButton.setEnabled(false)', video)


if __name__ == "__main__":
    unittest.main()
