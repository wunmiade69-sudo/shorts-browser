"""Regression checks for the v9.5.46 video-editor reliability upgrade."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "android/app/src/main/java/com/shorts/downloader"


class VideoEditorUpgradeTests(unittest.TestCase):
    def test_video_export_is_cancellable_and_reports_progress(self):
        video = (JAVA / "VideoStudioActivity.java").read_text(encoding="utf-8")
        for required in (
            "showExportProgress()", "reportExportProgress(", "Cancelling safely…",
            "exportCancelled = true", "dismissExportProgress()",
            "Reading media tracks…", "Saving rendered MP4…", "setEditorBusy(true)",
        ):
            with self.subTest(required=required):
                self.assertIn(required, video)

    def test_failed_export_removes_partial_destination(self):
        video = (JAVA / "VideoStudioActivity.java").read_text(encoding="utf-8")
        self.assertIn("getContentResolver().delete(destination, null, null)", video)
        self.assertIn("No incomplete MP4 was kept", video)

    def test_completed_export_can_be_opened_or_shared(self):
        video = (JAVA / "VideoStudioActivity.java").read_text(encoding="utf-8")
        for required in (
            '"Open saved video"', '"Share video"', "openLastExport()",
            "shareLastExport()", "Intent.ACTION_VIEW", "Intent.ACTION_SEND",
            "ClipData.newUri", "FLAG_GRANT_READ_URI_PERMISSION",
        ):
            with self.subTest(required=required):
                self.assertIn(required, video)

    def test_numeric_range_parser_rejects_non_finite_values(self):
        video = (JAVA / "VideoStudioActivity.java").read_text(encoding="utf-8")
        self.assertIn("Double.isNaN(seconds)", video)
        self.assertIn("Double.isInfinite(seconds)", video)
        self.assertIn('if (busy) { toast("Wait for the current task to finish first."); return; }', video)

    def test_animation_exports_request_and_persist_document_grants(self):
        animation = (JAVA / "AnimationStudioActivity.java").read_text(encoding="utf-8")
        self.assertIn("FLAG_GRANT_PERSISTABLE_URI_PERMISSION", animation)
        self.assertIn("takePersistableUriPermission(uri, grants)", animation)
        self.assertIn("REQUEST_EXPORT_MP4", animation)

    def test_release_metadata_and_asset_cache_keys_match(self):
        gradle = (ROOT / "android/app/build.gradle").read_text(encoding="utf-8")
        browser = (ROOT / "android/app/src/main/assets/browser.html").read_text(encoding="utf-8")
        reader = (ROOT / "android/app/src/main/assets/reading/index.html").read_text(encoding="utf-8")
        self.assertIn("versionCode 71", gradle)
        self.assertIn('versionName "9.5.46"', gradle)
        self.assertIn("Version 9.5.46", browser)
        self.assertIn("browser.css?v=9.5.46", browser)
        self.assertIn("browser.js?v=9.5.46", browser)
        self.assertIn("reading.css?v=9.5.46", reader)
        self.assertIn("reader.js?v=9.5.46", reader)


if __name__ == "__main__":
    unittest.main()
