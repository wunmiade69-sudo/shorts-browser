"""Regression contracts for v9.5.56 origin-scoped site storage controls."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
MAIN = (ROOT / "android/app/src/main/java/com/shorts/downloader/MainActivity.java").read_text()
HTML = (ROOT / "android/app/src/main/assets/browser.html").read_text()
GRADLE = (ROOT / "android/app/build.gradle").read_text()
README = (ROOT / "README.md").read_text()
GUIDE = (ROOT / "TERMUX_V9555_RELEASE_GUIDE.md").read_text() if (ROOT / "TERMUX_V9555_RELEASE_GUIDE.md").exists() else ""


class SiteDataManagerTests(unittest.TestCase):
    def test_site_storage_is_read_per_origin_from_android_webstorage(self):
        self.assertIn("WebStorage.getInstance().getOrigins", MAIN)
        self.assertIn("origins.get(origin)", MAIN)
        self.assertIn("item.getUsage()", MAIN)
        self.assertIn("detail.getUsage()", MAIN)

    def test_webstorage_raw_map_values_are_type_checked_before_origin_cast(self):
        self.assertIn("Object rawItem = origins == null ? null : origins.get(origin);", MAIN)
        self.assertIn("rawItem instanceof WebStorage.Origin", MAIN)
        self.assertIn("Object rawDetail = origins.get(savedOrigin);", MAIN)
        self.assertIn("rawDetail instanceof WebStorage.Origin", MAIN)
        self.assertNotRegex(MAIN, r"WebStorage\.Origin\s+\w+\s*=\s*origins\.get\(")

    def test_webstorage_raw_map_keys_are_iterated_as_objects(self):
        self.assertIn("for (Object rawCandidate : origins.keySet())", MAIN)
        self.assertIn("rawCandidate instanceof String", MAIN)
        self.assertNotIn("for (String candidate : origins.keySet())", MAIN)

    def test_site_only_clear_uses_delete_origin_not_global_clear(self):
        self.assertIn("WebStorage.getInstance().deleteOrigin(origin)", MAIN)
        self.assertIn("WebStorage.getInstance().deleteOrigin(savedOrigin)", MAIN)
        site_only = MAIN.split("private void showSiteSettings()", 1)[1].split("private void showSiteStorageManager()", 1)[0]
        self.assertNotIn("removeAllCookies", site_only)
        self.assertNotIn("clearCache(true)", site_only)
        self.assertNotIn("deleteAllData()", site_only)

    def test_app_owned_reading_origin_is_excluded_from_site_cleanup(self):
        self.assertIn('APP_ASSET_ORIGIN.equals(candidate)', MAIN)
        self.assertIn('APP_ASSET_ORIGIN = "https://appassets.androidplatform.net"', MAIN)
        self.assertIn("appHome ? \"\" : siteOrigin(uri)", MAIN)

    def test_site_origin_is_normalized_to_scheme_host_and_non_default_port(self):
        method = MAIN.split("private String siteOrigin(Uri uri)", 1)[1].split("private String formatSiteBytes", 1)[0]
        self.assertIn("uri.getScheme()", method)
        self.assertIn("uri.getHost()", method)
        self.assertIn("uri.getPort()", method)
        self.assertIn('"https".equals(scheme) && port == 443', method)
        self.assertIn('"http".equals(scheme) && port == 80', method)

    def test_user_confirmation_and_scope_warning_precede_origin_clear(self):
        self.assertIn('"Clear storage for " + host', MAIN)
        self.assertIn("cookies, HTTP cache, downloaded files, bookmarks", MAIN)
        self.assertIn("setPositiveButton(\"Clear site storage\"", MAIN)
        self.assertIn("setPositiveButton(\"Clear\"", MAIN)

    def test_site_manager_filters_non_http_and_protected_app_asset_origins(self):
        self.assertIn("if (candidate == null || APP_ASSET_ORIGIN.equals(candidate)) continue;", MAIN)
        self.assertIn("if (isHttpPage(parsed) && parsed.getHost() != null) savedOrigins.add(candidate);", MAIN)

    def test_site_controls_have_visual_cards_and_motion(self):
        self.assertIn("sitePrivacyCard", MAIN)
        self.assertIn("siteActionButton", MAIN)
        self.assertIn("setTranslationY(dp(18))", MAIN)
        self.assertIn("setDuration(Math.max(1L, Math.round(durationMs * scale)))", MAIN)
        self.assertIn("ANIMATOR_DURATION_SCALE", MAIN)
        self.assertIn("R.drawable.ic_vault_shield", MAIN)
        self.assertIn("R.drawable.ic_file_document", MAIN)

    def test_permission_policy_remains_deny_by_default(self):
        self.assertIn("request.deny()", MAIN)
        self.assertIn("callback.invoke(origin, false, false)", MAIN)


class ReleaseIdentityTests(unittest.TestCase):
    def test_release_version_and_package_are_updated(self):
        self.assertIn('applicationId "com.shorts.downloader"', GRADLE)
        self.assertIn("versionCode 81", GRADLE)
        self.assertIn('versionName "9.5.56"', GRADLE)
        self.assertIn("Version 9.5.56", HTML)
        self.assertIn("current source release is **9.5.56**", README)

    def test_release_guide_includes_full_regression_and_non_destructive_git_push(self):
        self.assertIn("python -m unittest discover -s tests -q", GUIDE)
        self.assertIn("git push origin HEAD:main", GUIDE)
        self.assertIn("git push --force", GUIDE)
        self.assertIn("check_scripture_assets.py --complete-kjv", GUIDE)


if __name__ == "__main__":
    unittest.main()
