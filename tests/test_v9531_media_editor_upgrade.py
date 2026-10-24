"""v9.5.33 pro-media editing feature contracts."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "android/app/src/main/java/com/shorts/downloader"


class V9531MediaEditorUpgradeTests(unittest.TestCase):
    def test_release_version_and_asset_cache_keys_are_consistent(self):
        gradle = (ROOT / "android/app/build.gradle").read_text()
        browser = (ROOT / "android/app/src/main/assets/browser.html").read_text()
        reader = (ROOT / "android/app/src/main/assets/reading/index.html").read_text()
        self.assertIn("versionCode 60", gradle)
        self.assertIn('versionName "9.5.35"', gradle)
        self.assertIn("Version 9.5.35", browser)
        self.assertIn("browser.css?v=9.5.35", browser)
        self.assertIn("browser.js?v=9.5.35", browser)
        self.assertIn("reading.css?v=9.5.35", reader)
        self.assertIn("reader.js?v=9.5.35", reader)

    def test_video_editor_supports_multi_cut_and_soundtrack_muxing(self):
        video = (JAVA / "VideoStudioActivity.java").read_text()
        for token in ("PICK_SOUNDTRACK", "addKeptSegment()", "undoKeptSegment()",
                      "trimSegmentsToFile(", "confirmCutOutRange()", "Cut out selected range", "MediaExtractor", "MediaMuxer",
                      '"audio/mp4a-latm"', "soundtrackBaseUs += soundtrackDurationUs",
                      "does not mix two tracks", "SEEK_TO_NEXT_SYNC"):
            self.assertIn(token, video)
        self.assertIn("You can keep up to 20 segments", video)
        self.assertIn("original audio is replaced, not mixed", video)

    def test_photo_editor_supports_vignette_text_styling_and_lossless_png(self):
        photo = (JAVA / "PhotoStudioActivity.java").read_text()
        for token in ('"Vignette"', 'private void askTextStyle()', 'drawStyledCaption(',
                      'Bitmap.CompressFormat.PNG', 'SAVE_PNG', 'Color.CYAN',
                      'private void resetEdits()', 'RadialGradient', 'captionPlate'):
            self.assertIn(token, photo)
        self.assertIn("editSliderDefaults.get(i)", photo)
        self.assertIn("Your original remains unchanged", photo)

    def test_video_soundtrack_picker_and_cut_actions_are_created_in_ui(self):
        video = (JAVA / "VideoStudioActivity.java").read_text()
        self.assertIn('"＋ Keep segment"', video)
        self.assertIn('"Choose soundtrack"', video)
        self.assertIn('"Remove soundtrack"', video)
        self.assertIn('StudioUi.compactHeader(this, "Video Studio"', video)
        self.assertIn('MediaToolsGuideActivity.class', video)
        self.assertIn("protected void onActivityResult(int request, int result, Intent data)", video)
        self.assertIn("request == PICK_SOUNDTRACK", video)
        self.assertIn("request == SAVE_VIDEO", video)


if __name__ == "__main__":
    unittest.main()
