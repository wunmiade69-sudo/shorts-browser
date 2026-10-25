"""Regression contracts for the v9.5.33 media editor and preview rendering fix."""
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "android/app/src/main/java/com/shorts/downloader"
RES = ROOT / "android/app/src/main/res/drawable"


class EditorLayoutPreviewFixTests(unittest.TestCase):
    def read(self, filename):
        return (SRC / filename).read_text(encoding="utf-8")

    def test_texture_preview_uses_surface_texture_and_real_playback_errors(self):
        preview = self.read("StudioVideoPreview.java")
        video = self.read("VideoStudioActivity.java")
        self.assertIn("extends TextureView", preview)
        self.assertIn("setSurfaceTextureListener(this)", preview)
        self.assertIn("next.setSurface(surface)", preview)
        self.assertIn("next.prepareAsync()", preview)
        self.assertIn("applyFitTransform()", preview)
        self.assertIn("setOnFirstFrameRenderedListener", preview)
        self.assertIn("previewFrameWatchdog", video)
        self.assertIn("No picture appeared", video)
        self.assertIn("Preview unavailable", video)
        self.assertNotIn("new VideoView(this)", video)

    def test_editor_screens_start_compact_and_tools_are_exposed_one_panel_at_a_time(self):
        photo = self.read("PhotoStudioActivity.java")
        video = self.read("VideoStudioActivity.java")
        media = self.read("MediaStudioActivity.java")
        guide = self.read("MediaToolsGuideActivity.java")
        self.assertIn("compactHeader(this, \"Photo Studio\"", photo)
        self.assertIn("compactHeader(this, \"Video Studio\"", video)
        self.assertIn("toggleToolPanel", photo)
        self.assertIn("toggleToolPanel", video)
        self.assertIn("MediaToolsGuideActivity.class", media)
        self.assertIn("Choose a topic to see the steps", guide)
        self.assertIn("setVisibility(expanded ? View.VISIBLE : View.GONE)", guide)

    def test_vector_drawables_are_valid_android_vector_xml(self):
        required = ["ic_media_photo.xml", "ic_media_video.xml", "ic_media_archive.xml",
                    "ic_tool_transform.xml", "ic_tool_crop.xml", "ic_tool_looks.xml",
                    "ic_tool_adjust.xml", "ic_tool_frame.xml", "ic_tool_text.xml",
                    "ic_tool_effects.xml", "ic_tool_cut.xml", "ic_tool_audio.xml",
                    "ic_tool_project.xml", "ic_tool_speed.xml"]
        for name in required:
            path = RES / name
            self.assertTrue(path.exists(), name)
            root = ET.parse(path).getroot()
            self.assertTrue(root.tag.endswith("vector"), name)
            self.assertTrue(any(child.tag.endswith("path") for child in root), name)

    def test_help_activity_and_release_metadata_are_registered(self):
        manifest = (ROOT / "android/app/src/main/AndroidManifest.xml").read_text()
        gradle = (ROOT / "android/app/build.gradle").read_text()
        browser = (ROOT / "android/app/src/main/assets/browser.html").read_text()
        self.assertIn('.MediaToolsGuideActivity', manifest)
        self.assertIn('versionCode 68', gradle)
        self.assertIn('versionName "9.5.43"', gradle)
        self.assertIn("Version 9.5.43", browser)
        self.assertFalse((ROOT / "package.json").exists())


if __name__ == "__main__":
    unittest.main()
