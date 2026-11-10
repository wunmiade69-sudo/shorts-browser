"""Regression contracts for v9.5.53 data and battery saver controls."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
MAIN = (ROOT / "android/app/src/main/java/com/shorts/downloader/MainActivity.java").read_text()
PRIVATE = (ROOT / "android/app/src/main/java/com/shorts/downloader/PrivateBrowserActivity.java").read_text()
GRADLE = (ROOT / "android/app/build.gradle").read_text()
MANIFEST = (ROOT / "android/app/src/main/AndroidManifest.xml").read_text()
HTML = (ROOT / "android/app/src/main/assets/browser.html").read_text()


class DataBatterySaverTests(unittest.TestCase):
    def test_saver_controls_are_exposed_in_browser_menu(self):
        self.assertIn('"Data & battery saver"', MAIN)
        self.assertIn('case 13: showSaverSettingsDialog(); break;', MAIN)
        dialog = MAIN.split("private void showSaverSettingsDialog()", 1)[1].split("private void openLibrary", 1)[0]
        self.assertIn("dataSaver.setChecked(dataSaverEnabled())", dialog)
        self.assertIn("batterySaver.setChecked(batterySaverEnabled())", dialog)
        self.assertIn("backgroundNetwork.setChecked(backgroundNetworkRestrictionEnabled())", dialog)

    def test_controls_default_to_off(self):
        self.assertIn('getBoolean(KEY_DATA_SAVER, false)', MAIN)
        self.assertIn('getBoolean(KEY_BATTERY_SAVER, false)', MAIN)
        self.assertIn('getBoolean(KEY_BACKGROUND_NETWORK, false)', MAIN)

    def test_data_saver_blocks_network_images_but_keeps_inline_images(self):
        method = MAIN.split("private void applyDataSaverSettings(WebSettings settings)", 1)[1].split("private void setBackgroundNetworkBlocked", 1)[0]
        self.assertIn("settings.setLoadsImagesAutomatically(true)", method)
        self.assertIn("settings.setBlockNetworkImage(enabled)", method)
        self.assertIn("WebSettings.LOAD_CACHE_ELSE_NETWORK", method)
        self.assertNotIn("setLoadsImagesAutomatically(false)", method)

    def test_data_saver_is_applied_to_regular_and_private_webviews(self):
        self.assertIn("applyDataSaverSettings(settings)", MAIN)
        self.assertIn('getBoolean("data_saver_enabled", false)', PRIVATE)
        self.assertIn("settings.setBlockNetworkImage(dataSaver)", PRIVATE)
        self.assertIn("WebSettings.LOAD_CACHE_ELSE_NETWORK", PRIVATE)

    def test_battery_saver_pauses_site_media_without_global_timer_pause(self):
        pause = MAIN.split("@Override protected void onPause()", 1)[1].split("@Override protected void onResume()", 1)[0]
        switch = MAIN.split("private void switchToTab(int index)", 1)[1].split("private void updateTabLabel", 1)[0]
        self.assertIn("pauseWebsiteMedia(tab)", pause)
        self.assertIn("pauseWebsiteMedia(previous)", switch)
        self.assertIn("document.querySelectorAll('audio,video')", MAIN)
        self.assertNotIn("WebView.pauseTimers()", pause)
        self.assertIn('getBoolean("battery_saver_enabled", false)', PRIVATE)

    def test_background_network_block_is_opt_in_and_recovers_resources(self):
        pause = MAIN.split("@Override protected void onPause()", 1)[1].split("@Override protected void onResume()", 1)[0]
        resume = MAIN.split("@Override protected void onResume()", 1)[1].split("@Override public void onTrimMemory", 1)[0]
        switch = MAIN.split("private void switchToTab(int index)", 1)[1].split("private void updateTabLabel", 1)[0]
        self.assertIn("if (restrictNetwork)", pause)
        self.assertIn("setBackgroundNetworkBlocked(tab, true)", pause)
        self.assertIn("backgroundNetworkRestrictedTabs.add(tab)", pause)
        self.assertIn("setBackgroundNetworkBlocked(tab, false)", resume)
        self.assertIn("if (wasNetworkRestricted)", resume)
        self.assertIn("confirmNetworkReload(tab)", resume)
        self.assertIn("refreshAfterNetworkBlock", switch)
        self.assertIn("confirmNetworkReload(webView)", switch)
        self.assertIn('setPositiveButton("Reload page"', MAIN)

    def test_interrupted_main_frame_load_is_saved_before_network_block(self):
        pause = MAIN.split("@Override protected void onPause()", 1)[1].split("@Override protected void onResume()", 1)[0]
        self.assertIn("loadingTabs.contains(tab)", pause)
        self.assertIn("deferredTabUrls.put(tab, pendingUrl)", pause)
        self.assertIn("tab.stopLoading()", pause)
        self.assertIn("loadingTabs.remove(tab)", pause)

    def test_interrupted_navigation_is_preferred_when_saving_tabs(self):
        save = MAIN.split("private void saveTabSessions()", 1)[1].split("private void restoreSavedTabs()", 1)[0]
        self.assertLess(save.index("deferredTabUrls.get(tab)"), save.index("tab.getUrl()"))

    def test_user_is_warned_that_network_restricted_pages_reload(self):
        dialog = MAIN.split("private void showSaverSettingsDialog()", 1)[1].split("private void openLibrary", 1)[0]
        self.assertIn("Unsubmitted form entries may be lost", dialog)
        self.assertIn("Keep this option off while filling long forms or making purchases", dialog)

    def test_private_session_honors_network_and_battery_preferences(self):
        self.assertIn('getBoolean("pause_background_network", false)', PRIVATE)
        self.assertIn("setBlockNetworkLoads(true)", PRIVATE)
        self.assertIn("setBlockNetworkLoads(false)", PRIVATE)
        self.assertIn('setPositiveButton("Reload page"', PRIVATE)
        self.assertIn("do not silently reload", PRIVATE.lower())
        self.assertIn("WebStorage.getInstance().deleteAllData()", PRIVATE)

    def test_package_permissions_and_release_identity(self):
        self.assertIn('applicationId "com.shorts.downloader"', GRADLE)
        self.assertIn("versionCode 81", GRADLE)
        self.assertIn('versionName "9.5.56"', GRADLE)
        self.assertIn('android.permission.INTERNET', MANIFEST)
        self.assertNotIn("MANAGE_EXTERNAL_STORAGE", MANIFEST)
        self.assertIn("Version 9.5.56", HTML)
        self.assertIn("browser.css?v=9.5.56", HTML)
        self.assertIn("browser.js?v=9.5.56", HTML)


if __name__ == "__main__":
    unittest.main()
