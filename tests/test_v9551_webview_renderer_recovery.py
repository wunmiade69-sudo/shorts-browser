"""Regression contracts for v9.5.53 WebView renderer recovery."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT / "android/app/src/main/java/com/shorts/downloader/MainActivity.java"
GRADLE = ROOT / "android/app/build.gradle"
MANIFEST = ROOT / "android/app/src/main/AndroidManifest.xml"
HTML = ROOT / "android/app/src/main/assets/browser.html"
PRIVATE = ROOT / "android/app/src/main/java/com/shorts/downloader/PrivateBrowserActivity.java"


class RendererRecoveryTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.main = MAIN.read_text()
        cls.gradle = GRADLE.read_text()
        cls.manifest = MANIFEST.read_text()
        cls.html = HTML.read_text()
        cls.private = PRIVATE.read_text()

    def test_renderer_callback_is_consumed_and_recovered(self):
        self.assertIn("onRenderProcessGone(WebView source", self.main)
        callback = self.main.split("onRenderProcessGone(WebView source", 1)[1].split("}", 1)[0]
        self.assertIn("recoverRendererTab(source", callback)
        self.assertIn("return true", callback)

    def test_replacement_keeps_the_original_tab_slot(self):
        helper = self.main.split("private void recoverRendererTab(", 1)[1].split("private static boolean knownAppDomain", 1)[0]
        self.assertIn("int index = webTabs.indexOf(crashed)", helper)
        self.assertIn("webContainer.removeView(crashed)", helper)
        self.assertIn("webTabs.set(index, replacement)", helper)
        self.assertIn("webContainer.addView(replacement, index", helper)
        self.assertIn("tabLabels", self.main)

    def test_restore_url_is_bounded_and_http_only(self):
        helper = self.main.split("private void recoverRendererTab(", 1)[1].split("private static boolean knownAppDomain", 1)[0]
        self.assertIn("crashed.getUrl()", helper)
        self.assertIn("deferredTabUrls.get(crashed)", helper)
        self.assertIn("!isHttpPage(resumeUri)", helper)
        self.assertIn("resumeUrl.length() > 2048", helper)
        self.assertIn("resumeUri.getUserInfo() != null", helper)
        self.assertIn("resumeUrl = HOME_URL", helper)

    def test_inactive_tabs_remain_deferred_and_active_tab_recovers(self):
        helper = self.main.split("private void recoverRendererTab(", 1)[1].split("private static boolean knownAppDomain", 1)[0]
        self.assertIn("boolean wasActive", helper)
        self.assertIn("deferredTabUrls.put(replacement, resumeUrl)", helper)
        self.assertIn("if (wasActive)", helper)
        self.assertIn("loadDeferredTab(replacement)", helper)

    def test_dead_webview_references_are_removed(self):
        helper = self.main.split("private void recoverRendererTab(", 1)[1].split("private static boolean knownAppDomain", 1)[0]
        for item in ("tabPreviews.remove(crashed)", "settingsOpenInTabs.remove(crashed)",
                     "loadingTabs.remove(crashed)", "readerModeTabs.remove(crashed)",
                     "crashed.destroy()"):
            self.assertIn(item, helper)
        self.assertIn("saveTabSessions()", helper)
        self.assertIn("updateTabCountBadge()", helper)

    def test_private_renderer_exit_closes_and_cleans_the_private_session(self):
        self.assertIn("onRenderProcessGone(WebView view", self.private)
        callback = self.private.split("onRenderProcessGone(WebView view", 1)[1].split("});", 1)[0]
        self.assertIn("if (browser == view) browser = null", callback)
        self.assertIn("removeView(view)", callback)
        self.assertIn("view.destroy()", callback)
        self.assertIn("finish()", callback)
        self.assertIn("return true", callback)
        cleanup = self.private.split("@Override protected void onDestroy()", 1)[1]
        self.assertIn("CookieManager.getInstance().removeAllCookies(null)", cleanup)
        self.assertIn("WebStorage.getInstance().deleteAllData()", cleanup)

    def test_no_new_permissions_or_package_changes(self):
        self.assertIn('applicationId "com.shorts.downloader"', self.gradle)
        self.assertIn("versionCode 79", self.gradle)
        self.assertIn('versionName "9.5.54"', self.gradle)
        self.assertNotIn("MANAGE_EXTERNAL_STORAGE", self.manifest)
        self.assertNotIn("READ_CONTACTS", self.manifest)

    def test_browser_release_identity_and_cache_busting_match(self):
        self.assertIn("Version 9.5.54", self.html)
        self.assertIn("browser.css?v=9.5.54", self.html)
        self.assertIn("browser.js?v=9.5.54", self.html)


if __name__ == "__main__":
    unittest.main()
