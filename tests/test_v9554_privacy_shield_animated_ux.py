"""Regression contracts for v9.5.56 privacy shield and animated browser UX."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "android/app/src/main/java/com/shorts/downloader"
MAIN = (JAVA / "MainActivity.java").read_text()
PRIVATE = (JAVA / "PrivateBrowserActivity.java").read_text()
PRIVACY = (JAVA / "PrivacyProtection.java").read_text()
HTML = (ROOT / "android/app/src/main/assets/browser.html").read_text()
CSS = (ROOT / "android/app/src/main/assets/browser.css").read_text()
JS = (ROOT / "android/app/src/main/assets/browser.js").read_text()
GRADLE = (ROOT / "android/app/build.gradle").read_text()
MANIFEST = (ROOT / "android/app/src/main/AndroidManifest.xml").read_text()


class PrivacyShieldTests(unittest.TestCase):
    def test_tracker_filter_is_local_and_uses_a_conservative_compiled_domain_set(self):
        self.assertIn('"google-analytics.com"', PRIVACY)
        self.assertIn('"doubleclick.net"', PRIVACY)
        self.assertIn('"static.hotjar.com"', PRIVACY)
        self.assertIn("Collections.unmodifiableSet", PRIVACY)
        self.assertNotIn("https://", PRIVACY)
        self.assertNotIn("HttpURLConnection", PRIVACY)

    def test_only_known_third_party_subresources_are_blocked(self):
        method = PRIVACY.split("public static boolean shouldBlockTracker", 1)[1].split("public static boolean isTrackerHost", 1)[0]
        self.assertIn("!enabled || mainFrame", method)
        self.assertIn("!isTrackerHost(host)", method)
        self.assertIn("!sameSite(host, firstParty)", method)
        self.assertIn("firstParty.isEmpty()", method)

    def test_block_response_is_empty_no_content(self):
        response = PRIVACY.split("public static WebResourceResponse blockedResponse()", 1)[1]
        self.assertIn('"text/plain"', response)
        self.assertIn("204", response)
        self.assertIn("new ByteArrayInputStream(new byte[0])", response)

    def test_regular_and_private_webviews_use_local_tracker_filter(self):
        self.assertIn("PrivacyProtection.shouldBlockTracker", MAIN)
        self.assertIn("PrivacyProtection.blockedResponse()", MAIN)
        self.assertIn("topLevelHosts.put(source", MAIN)
        self.assertIn("PrivacyProtection.shouldBlockTracker", PRIVATE)
        self.assertIn('getBoolean("tracker_blocking_enabled", true)', PRIVATE)

    def test_main_frame_requests_are_not_filtered(self):
        self.assertIn("request.isForMainFrame()", MAIN)
        self.assertIn("request.isForMainFrame()", PRIVATE)
        self.assertIn("mainFrame", PRIVACY)

    def test_ssl_errors_are_cancelled_in_both_browser_modes(self):
        self.assertIn("onReceivedSslError(WebView source", MAIN)
        self.assertIn("onReceivedSslError(WebView view", PRIVATE)
        self.assertIn("handler.cancel()", MAIN)
        self.assertIn("handler.cancel()", PRIVATE)

    def test_existing_android_safe_browsing_remains_enabled(self):
        self.assertIn("settings.setSafeBrowsingEnabled(true)", MAIN)
        self.assertIn("settings.setSafeBrowsingEnabled(true)", PRIVATE)

    def test_tracker_policy_is_user_controllable_and_persists(self):
        self.assertIn('KEY_TRACKER_SHIELD, true', MAIN)
        self.assertIn('"trackerpolicy".equals(action)', MAIN)
        self.assertIn('putBoolean(KEY_TRACKER_SHIELD, enabled)', MAIN)
        self.assertIn("setNativeTrackerPolicy", MAIN)
        self.assertIn("trackerToggle.checked = true", JS)
        self.assertIn("shorts://trackerpolicy?block=", JS)

    def test_tracked_webview_origins_are_removed_when_tabs_close_or_crash(self):
        self.assertIn("topLevelHosts.remove(crashed)", MAIN)
        self.assertIn("topLevelHosts.remove(closing)", MAIN)

    def test_private_browser_keeps_its_own_tracker_and_cookie_controls(self):
        self.assertIn('CookieManager.getInstance().setAcceptThirdPartyCookies(browser, false)', PRIVATE)
        self.assertIn("privateTopLevelHost", PRIVATE)
        self.assertIn("tracker_blocking_enabled", PRIVATE)


class AnimatedPrivacyUiTests(unittest.TestCase):
    def test_privacy_shield_dashboard_uses_visual_asset_and_live_state(self):
        for token in ("privacy-shield-visual", "privacy-shield-icon", "privacy-shield-orbit",
                      "trackerBlockedCount", "trackerShieldStatus", "aria-live=\"polite\""):
            self.assertIn(token, HTML)
        self.assertIn("#icon-shield", HTML)

    def test_toggle_is_accessible_and_not_a_default_plain_checkbox(self):
        self.assertIn('class="privacy-toggle"', HTML)
        self.assertIn('aria-label="Block known third-party trackers"', HTML)
        self.assertIn("appearance:none", CSS)
        self.assertIn(".privacy-toggle:checked::before", CSS)

    def test_motion_includes_shield_orbits_status_and_card_entry(self):
        for token in ("privacy-orbit", "shield-float", "privacy-dot", "settings-card-in"):
            self.assertIn(token, CSS)
        self.assertIn("@media(prefers-reduced-motion:no-preference)", CSS)
        self.assertIn("@media(prefers-reduced-motion:reduce)", CSS)

    def test_visual_status_handles_paused_state(self):
        self.assertIn("shield-paused", JS)
        self.assertIn("Tracker blocking is paused", JS)
        self.assertIn("Protection is active", JS)


class ReleaseIdentityTests(unittest.TestCase):
    def test_package_identity_and_release_version_advance_without_new_permissions(self):
        self.assertIn('applicationId "com.shorts.downloader"', GRADLE)
        self.assertIn("versionCode 81", GRADLE)
        self.assertIn('versionName "9.5.56"', GRADLE)
        self.assertIn('android.permission.INTERNET', MANIFEST)
        self.assertNotIn('android.permission.MANAGE_EXTERNAL_STORAGE', MANIFEST)
        self.assertIn("Version 9.5.56", HTML)
        self.assertIn("browser.css?v=9.5.56", HTML)
        self.assertIn("browser.js?v=9.5.56", HTML)
        reading = (ROOT / "android/app/src/main/assets/reading/index.html").read_text()
        self.assertIn("reading.css?v=9.5.56", reading)
        self.assertIn("reader.js?v=9.5.56", reading)


if __name__ == "__main__":
    unittest.main()
