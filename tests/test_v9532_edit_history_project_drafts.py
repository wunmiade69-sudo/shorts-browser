"""Source-level contracts for v9.5.33 editing history and video project drafts."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "android/app/src/main/java/com/shorts/downloader"


class V9532EditHistoryProjectDraftTests(unittest.TestCase):
    def read(self, name):
        return (JAVA / name).read_text(encoding="utf-8")

    def test_release_metadata_and_cache_keys_are_aligned(self):
        gradle = (ROOT / "android/app/build.gradle").read_text(encoding="utf-8")
        browser = (ROOT / "android/app/src/main/assets/browser.html").read_text(encoding="utf-8")
        reader = (ROOT / "android/app/src/main/assets/reading/index.html").read_text(encoding="utf-8")
        self.assertIn("versionCode 61", gradle)
        self.assertIn('versionName "9.5.36"', gradle)
        self.assertIn("Version 9.5.36", browser)
        self.assertIn("browser.css?v=9.5.36", browser)
        self.assertIn("browser.js?v=9.5.36", browser)
        self.assertIn("reading.css?v=9.5.36", reader)
        self.assertIn("reader.js?v=9.5.36", reader)

    def test_photo_undo_redo_is_state_based_and_bounded(self):
        photo = self.read("PhotoStudioActivity.java")
        for token in ("MAX_HISTORY_STATES = 30", "undoHistory", "redoHistory", "private void undoEdit()",
                      "private void redoEdit()", "captureState()", "applyState(target)",
                      '"Temperature"', '"White"', '"Black"', '"Gold"', '"Teal"',
                      "ColorMatrixColorFilter", "canvas.drawRect(inset, inset"):
            self.assertIn(token, photo)
        self.assertIn("temperature", photo)
        self.assertIn("frameColor", photo)
        self.assertIn("undoHistory.size() > MAX_HISTORY_STATES", photo)

    def test_video_project_draft_has_bounded_validation_and_round_trip_fields(self):
        video = self.read("VideoStudioActivity.java")
        for token in ("SAVE_PROJECT = 823", "PICK_PROJECT = 824", "MAX_PROJECT_BYTES = 1024L * 1024L",
                      '"shorts-browser-video-project"', '"sourceVideoUri"', '"soundtrackUri"',
                      '"muteOriginalAudio"', '"startMs"', '"endMs"', '"segments"',
                      "private void requestSaveProject()", "private void loadProject(",
                      "private void writeProject(", "projectVersion", "cuts.length() > 20"):
            self.assertIn(token, video)
        self.assertIn("Move earlier", video)
        self.assertIn("Move later", video)
        self.assertIn("Remove segment", video)

    def test_project_docs_explain_local_media_references_and_export_limits(self):
        readme = (ROOT / "README.md").read_text(encoding="utf-8").lower()
        self.assertIn("project draft", readme)
        self.assertIn("reference media", readme)
        self.assertIn("keyframe-aligned", readme)


if __name__ == "__main__":
    unittest.main()
