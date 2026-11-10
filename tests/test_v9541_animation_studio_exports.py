"""v9.5.50 Animation Studio engine, exports and packaging source contracts."""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "android/app/src/main/java/com/shorts/downloader"

class AnimationStudioEngineTests(unittest.TestCase):
    def test_engine_activity_is_registered_and_reachable_from_media_studio(self):
        manifest = (ROOT / "android/app/src/main/AndroidManifest.xml").read_text()
        hub = (JAVA / "MediaStudioActivity.java").read_text()
        activity = (JAVA / "AnimationStudioActivity.java").read_text()
        self.assertIn('.AnimationStudioActivity', manifest)
        self.assertIn('"Animation Studio"', hub)
        self.assertIn('new Intent(this, AnimationStudioActivity.class)', hub)
        self.assertIn('"Simple Mode"', activity)
        self.assertIn('"Advanced Mode"', activity)

    def test_project_store_is_local_versioned_and_guarded(self):
        source = (JAVA / "AnimationProjectStore.java").read_text()
        self.assertIn('"animation-projects"', source)
        self.assertIn('SCHEMA_VERSION', source)
        self.assertIn('getFD().sync()', source)
        self.assertIn('.bak', source)
        self.assertIn('MAX_PROJECT_BYTES', source)
        self.assertIn('target.getName() + ".bak"', source)
        self.assertIn('target.getName() + ".tmp"', source)

    def test_engine_supports_drawing_keyframes_hierarchy_and_canvas_renderer(self):
        model = (JAVA / "AnimationProject.java").read_text()
        evaluator = (JAVA / "AnimationEvaluator.java").read_text()
        renderer = (JAVA / "AnimationRenderer.java").read_text()
        for token in ('drawingFrames', 'keyframes', 'parentId', 'AudioClip', 'SCHEMA_VERSION'):
            self.assertIn(token, model)
        for token in ('valueAt', 'EASE_IN_OUT', 'BOUNCE', 'drawingFrameIndex', 'resolve'):
            self.assertIn(token, evaluator)
        for token in ('Canvas', 'LruCache', 'drawDrawing', 'drawImage', 'drawShape'):
            self.assertIn(token, renderer)

    def test_mp4_gif_and_audio_export_pipeline_is_wired(self):
        manager = (JAVA / "AnimationExportManager.java").read_text()
        gif_writer = (JAVA / "AnimationGifWriter.java").read_text()
        activity = (JAVA / "AnimationStudioActivity.java").read_text()
        for token in ("exportMp4", "exportGif", "renderVideoTrack", "decodeAudioToPcm", "normalizePcm", "mixAudio", "encodeAac", "muxTracks", "checkCancelled"):
            self.assertIn(token, manager)
        for token in ("GIF89a", "encodeLzw", "addFrame", "Netscape"):
            self.assertIn(token, gif_writer)
        self.assertIn("chooseExportFormat", activity)
        self.assertIn("REQUEST_EXPORT_MP4", activity)
        self.assertIn("updateExportProgress", activity)
        self.assertIn("if (Build.VERSION.SDK_INT >= 28) sampleSize = source.getSampleSize();", manager)
        self.assertIn("Build.VERSION.SDK_INT >= 26", manager)
        self.assertIn("initialSampleBufferSize", manager)
        self.assertIn("source.readSampleData(buffer, 0)", manager)

    def test_editable_project_package_embeds_assets_and_import_is_guarded(self):
        store = (JAVA / "AnimationProjectStore.java").read_text()
        for token in ("exportPackage", "importPackage", "MAX_PACKAGE_BYTES", "MAX_SINGLE_ASSET_BYTES", "archiveAssetName", "resolvePackageAsset", "getCanonicalFile", "ZipInputStream", "ZipOutputStream"):
            self.assertIn(token, store)
        activity = (JAVA / "AnimationStudioActivity.java").read_text()
        self.assertIn("chooseImportPackage", activity)
        self.assertIn("importProjectPackage", activity)
        self.assertIn("addAudioTimeline", activity)
        video_studio = (JAVA / "VideoStudioActivity.java").read_text()
        self.assertIn("animation_export_uri", video_studio)
        self.assertIn("loadVideo(launchVideo)", video_studio)

    def test_gif_writer_generates_valid_incremental_gif_structure(self):
        with tempfile.TemporaryDirectory() as folder:
            compile_result = subprocess.run([
                'javac', '-d', folder,
                str(JAVA / 'AnimationGifWriter.java'),
                str(ROOT / 'tests/java/AnimationGifWriterTest.java')],
                text=True, capture_output=True, timeout=20)
            self.assertEqual(compile_result.returncode, 0, compile_result.stdout + compile_result.stderr)
            runtime = subprocess.run([
                'java', '-cp', folder, 'com.shorts.downloader.AnimationGifWriterTest'],
                text=True, capture_output=True, timeout=10)
            self.assertEqual(runtime.returncode, 0, runtime.stdout + runtime.stderr)
            self.assertIn('all checks passed', runtime.stdout)

    def test_pure_java_evaluator_behaviour(self):
        with tempfile.TemporaryDirectory() as folder:
            compile_result = subprocess.run([
                'javac', '-d', folder,
                str(JAVA / 'AnimationProject.java'),
                str(JAVA / 'AnimationEvaluator.java'),
                str(ROOT / 'tests/java/AnimationEvaluatorTest.java')],
                text=True, capture_output=True, timeout=20)
            self.assertEqual(compile_result.returncode, 0, compile_result.stdout + compile_result.stderr)
            runtime = subprocess.run([
                'java', '-cp', folder, 'com.shorts.downloader.AnimationEvaluatorTest'],
                text=True, capture_output=True, timeout=10)
            self.assertEqual(runtime.returncode, 0, runtime.stdout + runtime.stderr)
            self.assertIn('all checks passed', runtime.stdout)

    def test_release_version_incremented_and_cache_busted(self):
        build = (ROOT / 'android/app/build.gradle').read_text()
        html = (ROOT / 'android/app/src/main/assets/browser.html').read_text()
        self.assertIn('versionCode 80', build)
        self.assertIn('versionName "9.5.55"', build)
        self.assertIn('Version 9.5.55', html)
        self.assertIn('browser.css?v=9.5.55', html)
        self.assertIn('browser.js?v=9.5.55', html)

if __name__ == '__main__':
    unittest.main()
