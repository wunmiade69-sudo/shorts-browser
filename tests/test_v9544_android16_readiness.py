"""Android 16 target/API and edge-to-edge regression checks for v9.5.50."""
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "android/app/src/main/java/com/shorts/downloader"


class Android16ReadinessTests(unittest.TestCase):
    def test_release_targets_android_16_with_supported_toolchain(self):
        app = (ROOT / "android/app/build.gradle").read_text()
        root = (ROOT / "android/build.gradle").read_text()
        workflow = (ROOT / ".github/workflows/android.yml").read_text()
        sdk = (ROOT / "scripts/install_android_sdk.sh").read_text()
        self.assertIn("compileSdk 36", app)
        self.assertIn("targetSdk 36", app)
        self.assertIn('versionCode 82', app)
        self.assertIn('versionName "9.5.57"', app)
        self.assertIn("version '8.13.2'", root)
        self.assertIn("gradle-version: '8.13'", workflow)
        self.assertIn("platforms;android-36", sdk)
        self.assertIn("build-tools;35.0.0", sdk)
        self.assertIn("build-tools/35.0.0/apksigner", workflow)

    def test_gradle_refuses_to_package_an_incomplete_offline_kjv(self):
        app = (ROOT / "android/app/build.gradle").read_text()
        readme = (ROOT / "README.md").read_text()
        self.assertIn("validateCompleteKjvBundle", app)
        self.assertIn("tasks.named('preBuild').configure", app)
        self.assertIn("books.size() != 66", app)
        self.assertIn("Run 'python scripts/prepare_kjv.py'", app)
        self.assertIn("python scripts/check_scripture_assets.py --complete-kjv", readme)

    def test_all_native_activities_share_edge_to_edge_compatibility(self):
        helper = (JAVA / "EdgeToEdgeActivity.java").read_text()
        self.assertIn("extends Activity", helper)
        self.assertIn("Build.VERSION.SDK_INT < 35", helper)
        self.assertIn("WindowInsetsCompat.Type.systemBars()", helper)
        self.assertIn("WindowInsetsCompat.Type.displayCutout()", helper)
        self.assertIn("WindowInsetsCompat.Type.ime()", helper)
        self.assertIn("ViewCompat.setOnApplyWindowInsetsListener", helper)
        self.assertIn("ViewCompat.requestApplyInsets", helper)
        self.assertIn("getChildAt(0)", helper)
        capture_helper = (JAVA / "EdgeToEdgeCaptureActivity.java").read_text()
        qr_activity = (JAVA / "ShortsQrCaptureActivity.java").read_text()
        self.assertIn("extends CaptureActivity", capture_helper)
        self.assertIn("EdgeToEdgeActivity.applyEdgeToEdge(this)", capture_helper)
        self.assertIn("extends EdgeToEdgeCaptureActivity", qr_activity)
        activities = []
        for path in JAVA.glob("*.java"):
            if path.name in ("EdgeToEdgeActivity.java", "EdgeToEdgeCaptureActivity.java"):
                continue
            text = path.read_text()
            if re.search(r"class\s+\w+\s+extends\s+Activity\b", text):
                activities.append(path.name)
            if re.search(r"class\s+\w+\s+extends\s+CaptureActivity\b", text):
                activities.append(path.name)
        self.assertEqual([], activities, "Activities bypass common edge-to-edge insets: " + ", ".join(activities))
        self.assertGreaterEqual(len(list(JAVA.glob("*.java"))), 40)

    def test_long_downloads_pause_and_resume_on_android_foreground_service_timeout(self):
        service = (JAVA / "ManagedDownloadService.java").read_text()
        self.assertIn("@Override public void onTimeout(int startId, int fgsType)", service)
        self.assertIn('"paused"', service)
        self.assertIn("Tap Resume.", service)
        self.assertIn("queue.shutdownNow()", service)
        self.assertIn("stopSelf();", service)
        self.assertIn("if (intent == null) { stopIfIdle();", service)
        self.assertIn("if (record == null) { stopIfIdle();", service)

    def test_runtime_asset_cache_keys_match_release(self):
        browser = (ROOT / "android/app/src/main/assets/browser.html").read_text()
        reader = (ROOT / "android/app/src/main/assets/reading/index.html").read_text()
        self.assertIn("Version 9.5.57", browser)
        self.assertIn("browser.js?v=9.5.57", browser)
        self.assertIn("browser.css?v=9.5.57", browser)
        self.assertIn("reading.css?v=9.5.57", reader)
        self.assertIn("reader.js?v=9.5.57", reader)


if __name__ == "__main__":
    unittest.main()
