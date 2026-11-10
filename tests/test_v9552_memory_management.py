from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
MAIN = (ROOT / "android/app/src/main/java/com/shorts/downloader/MainActivity.java").read_text()
PRIVATE = (ROOT / "android/app/src/main/java/com/shorts/downloader/PrivateBrowserActivity.java").read_text()
GRADLE = (ROOT / "android/app/build.gradle").read_text()
HTML = (ROOT / "android/app/src/main/assets/browser.html").read_text()

class MemoryPerformanceTests(unittest.TestCase):
    def test_renderer_priority_is_visibility_aware(self):
        self.assertIn("setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)", MAIN)
        self.assertIn("setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)", PRIVATE)
        self.assertIn("Build.VERSION.SDK_INT >= Build.VERSION_CODES.O", MAIN)

    def test_tab_switch_pauses_old_and_resumes_selected_webview(self):
        switch = MAIN.split("private void switchToTab(int index)", 1)[1].split("private void updateTabLabel", 1)[0]
        self.assertIn("previous.onPause()", switch)
        self.assertIn("webView.onResume()", switch)

    def test_activity_background_pauses_only_its_own_tabs(self):
        pause = MAIN.split("@Override protected void onPause()", 1)[1].split("@Override protected void onResume()", 1)[0]
        resume = MAIN.split("@Override protected void onResume()", 1)[1].split("@Override public void onTrimMemory", 1)[0]
        self.assertIn("tab.onPause()", pause)
        self.assertIn("tab.onResume()", resume)
        self.assertNotIn("        WebView.pauseTimers();", pause)
        self.assertNotIn("        WebView.resumeTimers();", resume)
        self.assertIn("browser.onPause()", PRIVATE)
        self.assertIn("browser.onResume()", PRIVATE)

    def test_memory_trim_releases_only_previews(self):
        trim = MAIN.split("@Override public void onTrimMemory(int level)", 1)[1].split("@Override public void onLowMemory()", 1)[0]
        low = MAIN.split("@Override public void onLowMemory()", 1)[1].split("@Override public void onBackPressed()", 1)[0]
        self.assertIn("tabPreviews.clear()", trim)
        self.assertIn("tabPreviews.clear()", low)
        self.assertNotIn("clearCache", trim + low)
        self.assertNotIn("webTabs.clear()", trim + low)

    def test_tab_previews_use_compact_rgb565_bitmaps(self):
        capture = MAIN.split("private Bitmap captureTabPreview(WebView tab)", 1)[1].split("private void closeCurrentTab", 1)[0]
        self.assertIn("Bitmap.Config.RGB_565", capture)
        self.assertIn("dp(176)", capture)
        self.assertIn("dp(128)", capture)

    def test_release_identity_is_incremented(self):
        self.assertIn("versionCode 80", GRADLE)
        self.assertIn('versionName "9.5.55"', GRADLE)
        self.assertIn("Version 9.5.55", HTML)

if __name__ == "__main__":
    unittest.main()
