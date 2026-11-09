"""v9.5.33 professional media studio interface and workflow contracts."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "android/app/src/main/java/com/shorts/downloader"

class V9529ProfessionalMediaUiTests(unittest.TestCase):
    def read(self, filename):
        return (JAVA / filename).read_text()

    def test_release_version_is_incremented(self):
        gradle = (ROOT / "android/app/build.gradle").read_text()
        html = (ROOT / "android/app/src/main/assets/browser.html").read_text()
        self.assertIn("versionCode 71", gradle)
        self.assertIn('versionName "9.5.46"', gradle)
        self.assertIn("Version 9.5.46", html)

    def test_shared_visual_system_uses_consistent_surfaces_and_hero(self):
        ui = self.read("StudioUi.java")
        self.assertIn("static LinearLayout hero", ui)
        self.assertIn("static TextView backLink", ui)
        self.assertIn("static TextView status", ui)
        self.assertIn("static EditText field", ui)
        self.assertIn("static LinearLayout section", ui)

    def test_media_hub_uses_vector_cards_and_moves_instructions_to_guide(self):
        hub = self.read("MediaStudioActivity.java")
        guide = self.read("MediaToolsGuideActivity.java")
        for token in ("R.drawable.ic_media_photo", "R.drawable.ic_media_video",
                      "R.drawable.ic_media_archive", "MediaToolsGuideActivity.class"):
            self.assertIn(token, hub)
        self.assertIn("Choose a topic", guide)
        self.assertIn("Only one tool panel is shown at a time", guide)

    def test_photo_editor_has_empty_state_and_waits_for_image_before_editing(self):
        photo = self.read("PhotoStudioActivity.java")
        self.assertIn("emptyPlaceholder.setVisibility(View.GONE)", photo)
        self.assertIn("for (View control : editingControls)", photo)
        self.assertIn("Save a copy", photo)
        self.assertIn("Light & colour", photo)
        self.assertIn("addDockTool(toolRow, \"adjust\"", photo)
        self.assertIn("toggleToolPanel", photo)

    def test_video_editor_gates_trim_controls_until_video_is_readable(self):
        video = self.read("VideoStudioActivity.java")
        self.assertIn("startSeconds.setEnabled(false)", video)
        self.assertIn("exportButton.setEnabled(false)", video)
        self.assertIn("setEditorBusy(boolean locked)", video)
        self.assertIn("Trim & export MP4", video)
        self.assertIn("androidx.media3.transformer.Transformer", video)
        self.assertIn("StudioVideoPreview", video)
        self.assertIn("Loading preview…", video)
        self.assertIn("Preview unavailable", video)

    def test_archive_has_named_action_references_and_safe_archive_limits(self):
        archive = self.read("ArchiveManagerActivity.java")
        self.assertIn("extractAllButton", archive)
        self.assertIn("extractApkButton", archive)
        self.assertIn("MAX_EXTRACTED_BYTES", archive)
        self.assertIn("safeEntryName", archive)
        self.assertIn("APK installation always requires your confirmation", archive)

if __name__ == "__main__":
    unittest.main()
