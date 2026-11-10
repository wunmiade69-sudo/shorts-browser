"""v9.5.28 contracts for the download/archive workflow and offline media tools."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ANDROID = ROOT / "android/app/src/main"


class V9528MediaStudioTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.gradle = (ROOT / "android/app/build.gradle").read_text()
        cls.manifest = (ANDROID / "AndroidManifest.xml").read_text()
        cls.html = (ANDROID / "assets/browser.html").read_text()
        cls.download_types = (ANDROID / "java/com/shorts/downloader/DownloadFileType.java").read_text()
        cls.download_open = (ANDROID / "java/com/shorts/downloader/DownloadOpenActivity.java").read_text()
        cls.library = (ANDROID / "java/com/shorts/downloader/LibraryActivity.java").read_text()
        cls.archive = (ANDROID / "java/com/shorts/downloader/ArchiveManagerActivity.java").read_text()
        cls.installer = (ANDROID / "java/com/shorts/downloader/ApkInstaller.java").read_text()
        cls.photo = (ANDROID / "java/com/shorts/downloader/PhotoStudioActivity.java").read_text()
        cls.video = (ANDROID / "java/com/shorts/downloader/VideoStudioActivity.java").read_text()
        cls.hub = (ANDROID / "java/com/shorts/downloader/MediaStudioActivity.java").read_text()
        cls.main = (ANDROID / "java/com/shorts/downloader/MainActivity.java").read_text()

    def test_release_version_incremented(self):
        self.assertIn('versionCode 82', self.gradle)
        self.assertIn('versionName "9.5.57"', self.gradle)
        self.assertIn('Version 9.5.57', self.html)
        self.assertIn('browser.css?v=9.5.57', self.html)
        self.assertIn('browser.js?v=9.5.57', self.html)

    def test_studio_activities_registered_and_linked(self):
        for name in ("ArchiveManagerActivity", "MediaStudioActivity", "PhotoStudioActivity", "VideoStudioActivity"):
            self.assertIn(f'.{name}', self.manifest)
        self.assertIn('shorts://studio', self.html)
        self.assertIn('"studio".equals(action)', self.main)

    def test_apk_download_is_recognized_before_generic_zip(self):
        self.assertIn('application/vnd.android.package-archive', self.download_types)
        self.assertIn('lowerName.endsWith(".apk")', self.download_types)
        self.assertIn('ApkInstaller.install(this, uri)', self.download_open)
        self.assertIn('ApkInstaller.install(this, saved)', self.library)
        self.assertIn('canRequestPackageInstalls()', self.installer)
        self.assertIn('ACTION_MANAGE_UNKNOWN_APP_SOURCES', self.installer)

    def test_zip_viewer_extracts_to_user_chosen_folder_with_limits(self):
        self.assertIn('ACTION_OPEN_DOCUMENT', self.archive)
        self.assertIn('ACTION_OPEN_DOCUMENT_TREE', self.archive)
        self.assertIn('MAX_ENTRIES = 1000', self.archive)
        self.assertIn('MAX_EXTRACTED_BYTES', self.archive)
        self.assertIn('safeEntryName', self.archive)
        self.assertIn('Extract APK', self.archive)
        self.assertIn('Install extracted APK', self.archive)

    def test_photo_studio_has_offline_edit_and_copy_save(self):
        for token in ('BitmapFactory.decodeStream', 'ColorMatrixColorFilter', 'Rotate', 'Saturation', 'ACTION_CREATE_DOCUMENT', 'Original file remains unchanged'):
            self.assertIn(token, self.photo)
        self.assertIn('Hold to compare', self.photo)
        self.assertIn('setOnTouchListener', self.photo)

    def test_video_studio_uses_media3_composition_and_export(self):
        engine = (ANDROID / "java/com/shorts/downloader/AdvancedVideoExportEngine.java").read_text()
        self.assertIn('androidx.media3.transformer.Transformer', self.video)
        self.assertIn('AdvancedVideoExportEngine.buildComposition', self.video)
        self.assertIn('MediaItem.ClippingConfiguration', engine)
        self.assertIn('setRemoveAudio', engine)
        self.assertIn('Mute the original audio', self.video)
        self.assertIn('Trim & export MP4', self.video)
        self.assertIn('MAX_CLIP_MS', self.video)
        self.assertIn('ACTION_CREATE_DOCUMENT', self.video)


if __name__ == '__main__':
    unittest.main()
