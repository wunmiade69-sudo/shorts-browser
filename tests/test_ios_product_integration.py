from pathlib import Path
import plistlib
import unittest

ROOT = Path(__file__).resolve().parents[1]
IOS = ROOT / "ios" / "ShortsBrowseriOS"
ANDROID_ASSETS = ROOT / "android" / "app" / "src" / "main" / "assets"
IOS_ASSETS = IOS / "BrowserAssets"


class IOSProductIntegrationTests(unittest.TestCase):
    def test_ios_target_is_inside_existing_repository(self):
        self.assertTrue((IOS / "project.yml").is_file())
        self.assertTrue((ROOT / "android" / "app" / "build.gradle").is_file())
        self.assertTrue((ROOT / ".github" / "workflows" / "android.yml").is_file())

    def test_android_and_ios_use_same_product_bundle_identity(self):
        info = plistlib.loads((IOS / "Sources" / "Info.plist").read_bytes())
        project = (IOS / "project.yml").read_text()
        gradle = (ROOT / "android" / "app" / "build.gradle").read_text()
        self.assertEqual(info["CFBundleDisplayName"], "Shorts Browser")
        self.assertEqual(info["CFBundleExecutable"], "$(EXECUTABLE_NAME)")
        self.assertIn("PRODUCT_NAME: ShortsBrowser", project)
        self.assertIn("EXECUTABLE_NAME: ShortsBrowser", project)
        self.assertIn("PRODUCT_BUNDLE_IDENTIFIER: com.shorts.downloader", project)
        self.assertIn('applicationId "com.shorts.downloader"', gradle)

    def test_ios_bundle_version_tracks_current_android_release(self):
        info = plistlib.loads((IOS / "Sources" / "Info.plist").read_bytes())
        gradle = (ROOT / "android" / "app" / "build.gradle").read_text()
        self.assertEqual(info["CFBundleShortVersionString"], "9.5.57")
        self.assertEqual(info["CFBundleVersion"], "82")
        self.assertIn('versionName "9.5.57"', gradle)
        self.assertIn("versionCode 82", gradle)

    def test_android_owned_browser_assets_are_synced_to_ios(self):
        for name in ("browser.html", "browser.css", "browser.js", "reading", "games"):
            self.assertTrue((ANDROID_ASSETS / name).exists(), f"Android asset missing: {name}")
            self.assertTrue((IOS_ASSETS / name).exists(), f"iOS mirror missing: {name}")

    def test_sync_script_is_present_and_supports_check_mode(self):
        script = ROOT / "scripts" / "sync_ios_browser_assets.sh"
        self.assertTrue(script.is_file())
        self.assertIn('--check', script.read_text())

    def test_ios_browser_uses_shared_browser_assets(self):
        source = (IOS / "Sources" / "Browser" / "BrowserWebView.swift").read_text()
        self.assertIn('appendingPathComponent("BrowserAssets"', source)
        self.assertIn('assetServer.start(rootURL: root)', source)
        model = (IOS / "Sources" / "Browser" / "BrowserExperienceModel.swift").read_text()
        self.assertIn('localAssetBaseURL', model)
        server = (IOS / "Sources" / "Browser" / "LocalBrowserAssetServer.swift").read_text()
        self.assertIn('127.0.0.1', server)
        self.assertIn('NWListener', server)
        self.assertIn('Cache-Control: no-cache', server)
        self.assertIn('!decoded.split(separator: "/").contains("..")', server)

    def test_ios_uses_loopback_only_http_origin_for_shared_fetch_and_storage(self):
        server = (IOS / "Sources" / "Browser" / "LocalBrowserAssetServer.swift").read_text()
        model = (IOS / "Sources" / "Browser" / "BrowserExperienceModel.swift").read_text()
        webview = (IOS / "Sources" / "Browser" / "BrowserWebView.swift").read_text()
        info = plistlib.loads((IOS / "Sources" / "Info.plist").read_bytes())
        self.assertIn('127.0.0.1', server)
        self.assertIn('requiredLocalEndpoint', server)
        self.assertIn('acceptLocalOnly = true', server)
        self.assertIn('!decoded.split(separator: "/").contains("..")', server)
        self.assertIn('NWListener', server)
        self.assertIn('http://127.0.0.1:', server)
        self.assertIn('isBundledAssetURL', model)
        self.assertIn('assetServer.start(rootURL: root)', webview)
        ats = info.get('NSAppTransportSecurity', {})
        self.assertTrue(ats.get('NSAllowsLocalNetworking'))
        self.assertTrue(ats.get('NSAllowsArbitraryLoadsInWebContent'))
        self.assertFalse(ats.get('NSAllowsArbitraryLoads'))
        self.assertFalse((IOS / "Sources" / "Browser" / "LocalBrowserAssetSchemeHandler.swift").exists())

    def test_ios_browser_stops_local_asset_server_when_webview_is_removed(self):
        source = (IOS / "Sources" / "Browser" / "BrowserWebView.swift").read_text()
        self.assertIn('coordinator.assetServer?.stop()', source)

    def test_ios_routes_shared_native_commands(self):
        source = (IOS / "Sources" / "Browser" / "BrowserExperienceModel.swift").read_text()
        for command in ("searchscreen", "search", "open", "home", "reading", "games", "library"):
            self.assertIn(f'"{command}"', source)

    def test_learning_permissions_are_not_requested_at_app_launch(self):
        location = (IOS / "Sources" / "Learning" / "LocationBridge.swift").read_text()
        webview = (IOS / "Sources" / "Learning" / "LearningWebView.swift").read_text()
        self.assertIn("requestWhenInUseAuthorization()", location)
        self.assertIn("didReceive message", location)
        self.assertIn("requestMediaCapturePermissionFor", webview)
        self.assertIn("permitsMediaCapture", webview)

    def test_learning_mode_stops_location_updates_when_closed(self):
        location = (IOS / "Sources" / "Learning" / "LocationBridge.swift").read_text()
        webview = (IOS / "Sources" / "Learning" / "LearningWebView.swift").read_text()
        self.assertIn("func stopAll()", location)
        self.assertIn("requests.removeAll()", location)
        self.assertIn("manager.stopUpdatingLocation()", location)
        self.assertIn("coordinator.locationBridge.stopAll()", webview)

    def test_learning_iframes_cannot_downgrade_to_http_or_custom_schemes(self):
        webview = (IOS / "Sources" / "Learning" / "LearningWebView.swift").read_text()
        self.assertIn('subframeScheme == "https" || subframeScheme == "about"', webview)
        self.assertIn("decisionHandler(.cancel)", webview)

    def test_camera_microphone_and_location_usage_descriptions_exist(self):
        info = plistlib.loads((IOS / "Sources" / "Info.plist").read_bytes())
        for key in ("NSCameraUsageDescription", "NSMicrophoneUsageDescription", "NSLocationWhenInUseUsageDescription"):
            self.assertTrue(info.get(key))

    def test_ios_unit_test_host_matches_host_application_product_name(self):
        project = (IOS / "project.yml").read_text()
        self.assertIn("PRODUCT_NAME: ShortsBrowser", project)
        self.assertIn(
            'TEST_HOST: "$(BUILT_PRODUCTS_DIR)/ShortsBrowser.app/ShortsBrowser"',
            project,
        )
        self.assertIn('BUNDLE_LOADER: "$(TEST_HOST)"', project)
        self.assertNotIn(
            "$(BUILT_PRODUCTS_DIR)/ShortsBrowseriOS.app/ShortsBrowseriOS",
            project,
        )

    def test_ios_ci_verifies_the_built_app_executable_before_testing(self):
        workflow = (ROOT / ".github" / "workflows" / "ios.yml").read_text()
        verifier = IOS / "Scripts" / "verify_app_bundle.py"
        self.assertTrue(verifier.is_file())
        verifier_text = verifier.read_text()
        self.assertIn('info.get("CFBundleExecutable")', verifier_text)
        self.assertIn('os.access(executable_path, os.X_OK)', verifier_text)
        self.assertIn("Verify built app bundle executable and metadata", workflow)
        self.assertIn("verify_app_bundle.py", workflow)
        self.assertIn("Debug-iphonesimulator/ShortsBrowser.app", workflow)
        self.assertIn("ShortsBrowserDerivedData", workflow)
        self.assertNotIn("ShortsBrowserTestDerivedData", workflow)

    def test_ios_ci_is_separate_and_uses_macos(self):
        workflow = (ROOT / ".github" / "workflows" / "ios.yml").read_text()
        self.assertIn("runs-on: macos-15", workflow)
        self.assertIn("xcodegen generate", workflow)
        self.assertIn("-showBuildSettings", workflow)
        self.assertIn("TEST_HOST = .*/ShortsBrowser\\.app/ShortsBrowser$", workflow)
        self.assertIn("BUNDLE_LOADER = .*/ShortsBrowser\\.app/ShortsBrowser$", workflow)
        self.assertIn("xcodebuild test", workflow)
        self.assertTrue((ROOT / ".github" / "workflows" / "android.yml").is_file())

    def test_ios_workflow_uploads_simulator_app_and_test_results(self):
        workflow = (ROOT / ".github" / "workflows" / "ios.yml").read_text()
        self.assertIn("-resultBundlePath \"$RUNNER_TEMP/ShortsBrowserTests.xcresult\"", workflow)
        self.assertIn("Package iOS Simulator app for download", workflow)
        self.assertIn("ditto -c -k --sequesterRsrc --keepParent", workflow)
        self.assertIn("actions/upload-artifact@v4", workflow)
        self.assertIn("name: shorts-browser-ios-simulator", workflow)
        self.assertIn("ShortsBrowser-iOS-Simulator.zip", workflow)
        self.assertIn("name: shorts-browser-ios-test-results", workflow)
        self.assertIn("ShortsBrowserTests.xcresult", workflow)
        self.assertIn("retention-days: 14", workflow)
        self.assertIn("not on a physical iPhone", workflow)

    def test_ios_workflow_uploads_simulator_app_and_test_results(self):
        workflow = (ROOT / ".github" / "workflows" / "ios.yml").read_text()
        self.assertIn('-resultBundlePath "$RUNNER_TEMP/ShortsBrowserTests.xcresult"', workflow)
        self.assertIn("Package iOS Simulator app for download", workflow)
        self.assertIn("ditto -c -k --sequesterRsrc --keepParent", workflow)
        self.assertIn("actions/upload-artifact@v4", workflow)
        self.assertIn("name: shorts-browser-ios-simulator", workflow)
        self.assertIn("ShortsBrowser-iOS-Simulator.zip", workflow)
        self.assertIn("name: shorts-browser-ios-test-results", workflow)
        self.assertIn("ShortsBrowserTests.xcresult", workflow)
        self.assertIn("retention-days: 14", workflow)
        self.assertIn("not on a physical iPhone", workflow)

    def test_known_android_only_features_are_documented_as_not_yet_ported(self):
        doc = (IOS / "INSTALL_IN_EXISTING_REPO.md").read_text()
        for feature in ("Private Vault", "nearby file transfer", "Media Studio"):
            self.assertIn(feature, doc)

    def test_lamp_candidate_is_explicitly_unconfirmed(self):
        doc = (IOS / "INSTALL_IN_EXISTING_REPO.md").read_text()
        self.assertIn("candidate only", doc)
        config = (IOS / "Sources" / "Learning" / "LAMPPortalConfiguration.swift").read_text()
        self.assertIn("lamp.wususoft.net", config)


if __name__ == "__main__":
    unittest.main()
